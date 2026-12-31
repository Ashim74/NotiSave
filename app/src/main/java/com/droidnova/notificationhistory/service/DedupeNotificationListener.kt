package com.droidnova.notificationhistory.service

import android.app.Notification
import android.app.PendingIntent
import com.droidnova.notificationhistory.data.model.TimeOfDayRange
import android.content.ComponentName
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.droidnova.notificationhistory.R
import com.droidnova.notificationhistory.core.permission.NotificationAccessChecker
import com.droidnova.notificationhistory.data.datastore.UserPreferences
import com.droidnova.notificationhistory.data.db.AppDatabase
import com.droidnova.notificationhistory.data.db.NotificationDao
import com.droidnova.notificationhistory.data.db.NotificationEntity
import com.droidnova.notificationhistory.data.db.SavedMessageRow
import com.droidnova.notificationhistory.data.mapper.fetchAppName
import com.droidnova.notificationhistory.data_shared.SettingState
import android.content.Context
import com.droidnova.notificationhistory.utils.AppLanguage
import com.droidnova.notificationhistory.utils.CrashReporter
import com.droidnova.notificationhistory.widget.WidgetUpdater
import java.util.Collections
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

class NotificationListener : NotificationListenerService() {

    // Alerts it raises (deleted message, keyword) follow the app's language.
    override fun attachBaseContext(newBase: Context) = super.attachBaseContext(AppLanguage.wrap(newBase))

    private val cache = DedupeCache(ttlMs = 2000L)
    private val activeContent = ActiveContentTracker()
    private val shownThreads = ShownThreads()
    private val loneSurvivors = LoneSurvivors()
    private val soloMessages = SoloMessages()
    private val soloCancels = SoloCancels()
    private val persistMutex = Mutex()
    private val crashHandler = CoroutineExceptionHandler { _, throwable ->
        CrashReporter.record(throwable)
    }
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO + crashHandler)
    private val retentionGate = RetentionGate(RETENTION_CLEANUP_INTERVAL_MS)

    // Completed once the preference caches hold real values; capture coroutines
    // await it so notifications arriving during startup are never dropped.
    private val prefsPrimed = CompletableDeferred<Unit>()

    private lateinit var prefs: UserPreferences

    // Posted on the main looper so it outlives this service instance: if the binding is still
    // dead when it fires (and the user still expects capture), tell them instead of failing silently.
    private val mainHandler = Handler(Looper.getMainLooper())
    private val disconnectAlert = Runnable {
        val context = applicationContext
        if (!isConnected &&
            trackingEnabledSnapshot &&
            NotificationAccessChecker.hasNotificationAccessPermission(context)
        ) {
            ListenerAlerts.showDisconnected(context)
        }
    }

    @Volatile private var allowedCache: Set<String> = emptySet()
    @Volatile private var trackingEnabled: Boolean = false
    @Volatile private var historyRetentionDays: Int = SettingState.DEFAULT_HISTORY_RETENTION_DAYS
    @Volatile private var titleFilters: Map<String, Set<String>> = emptyMap()

    // Keyword alerts are free.
    @Volatile private var keywordRules: List<KeywordRule> = emptyList()
    @Volatile private var keywordQuietHours: TimeOfDayRange? = null

    // WhatsApp auto reply (free for now, like replying from the app).
    @Volatile private var autoReply = AutoReplySettings()
    private val autoReplyGate = AutoReplyGate()

    // Premium features; each only acts while isPremium is true.
    @Volatile private var isPremium: Boolean = false
    @Volatile private var blockWords: Map<String, Set<String>> = emptyMap()
    @Volatile private var saveMediaEnabled: Boolean = true

    /** "key|receivedAt" slots whose media is being copied right now (rapid re-posts race). */
    private val mediaInFlight: MutableSet<String> = ConcurrentHashMap.newKeySet()

    /** Posts in a row whose media found no saved message yet, per slot (see captureMedia). */
    private val mediaMisses = ConcurrentHashMap<String, Int>()

    /**
     * Slots already handled: media attached, or no saved row to attach it to after several
     * posts (a message the dedupe skipped). Re-posts repeat every attachment of the thread, so
     * without this each new message would copy every earlier photo again. Bounded; oldest drop.
     */
    private val mediaSettled: MutableSet<String> = Collections.newSetFromMap(
        Collections.synchronizedMap(object : LinkedHashMap<String, Boolean>() {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Boolean>?) =
                size > MEDIA_SETTLED_CAPACITY
        })
    )

    override fun onCreate() {
        super.onCreate()
        prefs = UserPreferences(applicationContext)

        serviceScope.launch {
            try {
                allowedCache = prefs.allowedApps.first()
                val state = prefs.settingFlow.first()
                trackingEnabled = state.userToggleTracking
                historyRetentionDays = state.historyRetentionDays.coerceAtLeast(0)
                titleFilters = prefs.allTitleFilters.first()
                isPremium = prefs.isPremium.first()
                saveMediaEnabled = prefs.saveMediaEnabled.first()
                blockWords = prefs.allBlockWords.first()
                // Older builds captured their own keyword alerts in a loop; drop those rows.
                AppDatabase.getInstance(applicationContext).notificationDao()
                    .deleteAllForPackage(applicationContext.packageName)
            } catch (t: Throwable) {
                CrashReporter.record(t)
            } finally {
                prefsPrimed.complete(Unit)
            }
        }

        serviceScope.launch {
            prefs.allowedApps.collect {
                allowedCache = it
                CrashReporter.setCustomKey("allowed_app_count", it.size)
            }
        }

        serviceScope.launch {
            prefs.settingFlow.collect { state ->
                trackingEnabled = state.userToggleTracking
                trackingEnabledSnapshot = state.userToggleTracking
                historyRetentionDays = state.historyRetentionDays.coerceAtLeast(0)
                CrashReporter.setCustomKey("tracking_enabled", state.userToggleTracking)
            }
        }

        serviceScope.launch {
            prefs.allTitleFilters.collect { titleFilters = it }
        }
        serviceScope.launch { prefs.isPremium.collect { isPremium = it } }
        serviceScope.launch { prefs.allBlockWords.collect { blockWords = it } }
        serviceScope.launch { prefs.keywordRules.collect { keywordRules = it } }
        serviceScope.launch { prefs.keywordQuietHours.collect { keywordQuietHours = it } }
        serviceScope.launch { prefs.saveMediaEnabled.collect { saveMediaEnabled = it } }
        serviceScope.launch { prefs.autoReply.collect { autoReply = it } }
    }

    override fun onListenerConnected() {
        super.onListenerConnected()
        isConnected = true
        ListenerReconnector.notifyConnected(applicationContext)
        ListenerWatchdog.schedule(applicationContext)
        mainHandler.removeCallbacks(disconnectAlert)
        ListenerAlerts.cancel(applicationContext)
        CrashReporter.setCustomKey("listener_connected", true)
        persistConnectedState(true)
        rebuildReplyTargets()
    }

    /** Reply targets live in memory only; after a restart, rebuild them from what is shown. */
    private fun rebuildReplyTargets() {
        val shown = runCatching { activeNotifications.orEmpty() }
            .onFailure(CrashReporter::record)
            .getOrDefault(emptyArray())
        ReplyTargetStore.clear()
        shown.forEach { sbn ->
            if (sbn.packageName != applicationContext.packageName) rememberReplyTarget(sbn)
        }
    }

    /** Keeps the conversation's newest "Reply" action so the app can answer from its chat screen. */
    private fun rememberReplyTarget(sbn: StatusBarNotification) {
        runCatching {
            val notification = sbn.notification ?: return
            if (!ReplyTargetStore.hasReplyAction(notification)) return
            val conversation = NotificationConversationDetector.detect(
                packageName = sbn.packageName,
                notification = notification,
                appLabel = fetchAppName(packageManager, sbn.packageName)
            ) ?: return
            ReplyTargetStore.targetFor(sbn, conversation.displayName)
                ?.let { ReplyTargetStore.put(conversation.key, it) }
        }.onFailure(CrashReporter::record)
    }

    override fun onListenerDisconnected() {
        super.onListenerDisconnected()
        isConnected = false
        CrashReporter.setCustomKey("listener_connected", false)
        persistConnectedState(false)
        // Gentle recovery attempt. If this fails, the watchdog escalates in the background, but
        // only when the user turned it on; otherwise the next app open does.
        runCatching {
            requestRebind(ComponentName(this, NotificationListener::class.java))
        }.onFailure(CrashReporter::record)
        ListenerWatchdog.checkSoon(applicationContext, WATCHDOG_CHECK_DELAY_MS)
        mainHandler.removeCallbacks(disconnectAlert)
        mainHandler.postDelayed(disconnectAlert, DISCONNECT_ALERT_DELAY_MS)
    }

    private fun persistConnectedState(connected: Boolean) {
        serviceScope.launch {
            runCatching { prefs.setListenerConnected(connected) }
                .onFailure(CrashReporter::record)
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        isConnected = false
        ReplyTargetStore.clear()
        serviceScope.cancel()
    }

    /** Runs one system callback; another app's odd notification must never close this one. */
    private inline fun guarded(callback: () -> Unit) {
        try {
            callback()
        } catch (e: Exception) {
            CrashReporter.record(e)
        }
    }

    override fun onNotificationPosted(sbn: StatusBarNotification) = guarded { handlePosted(sbn) }

    private fun handlePosted(sbn: StatusBarNotification) {
        val packageName = sbn.packageName ?: return
        // Our own alerts must never be captured or matched (see shouldCaptureNotification).
        if (packageName == applicationContext.packageName) return

        // Debug-only probe for deleted messages beyond WhatsApp (no-op stub in release).
        NotificationProbe.posted(sbn)

        // Before any filter or dedupe: even a duplicate re-post carries a fresh reply intent.
        rememberReplyTarget(sbn)

        // Preserve M1: permission, user tracking, and explicit package selection are all
        // required. This fast path only drops on cached state after priming; before that,
        // the IO coroutine below re-evaluates once real values are loaded.
        if (prefsPrimed.isCompleted && !shouldCaptureNotification(
                hasNotificationAccess = isConnected,
                trackingEnabled = trackingEnabled,
                allowedPackages = allowedCache,
                packageName = packageName,
                ownPackage = applicationContext.packageName
            )
        ) return

        val content = NotificationContentExtractor.extract(sbn.notification)
        if (shouldSkip(sbn.notification, content)) return

        if (packageName in SoloMessages.PACKAGES && isGroupSummary(sbn.notification)) {
            noteSummarySaysDeleted(packageName, sbn.notification)
        }

        // The system key is stable for updates; the fallback is not package-only.
        val notificationKey = sbn.key ?: "$packageName:${sbn.id}:${sbn.tag.orEmpty()}"
        val postTime = sbn.postTime
        val notification = sbn.notification
        val messages = NotificationContentExtractor.extractMessages(notification)
        // Swapped here, in posting order: the jobs below may run out of order, and WhatsApp
        // re-posts a thread without a deleted message and cancels it a moment later.
        val previouslyShown = shownThreads.swap(notificationKey, messages)
        if (DeletionLog.enabled && packageName in SoloMessages.PACKAGES && messages.isNotEmpty() &&
            messages != previouslyShown
        ) {
            DeletionLog.log(applicationContext) {
                "Thread posted: [${messages.joinToString { DeletionLog.quote(it.text) }}]" +
                    (previouslyShown?.let { " (was ${it.size})" } ?: " (new)")
            }
        }
        loneSurvivors.onPosted(notificationKey, previouslyShown, messages, SystemClock.elapsedRealtime())
        if (packageName in SoloMessages.PACKAGES) {
            // Replied from the notification: WhatsApp then cancels the thread and its summary
            // together, just like a deletion, so its message is no longer a candidate.
            val replied = NotificationContentExtractor.hasOwnMessage(notification)
            if (replied) {
                DeletionLog.log(applicationContext) { "Thread shows the user's reply → not a deletion candidate" }
            }
            soloMessages.onPosted(notificationKey, if (replied) emptyList() else messages, SystemClock.elapsedRealtime())
        }

        serviceScope.launch {
            prefsPrimed.await()

            // Recheck immediately before persistence in case settings changed after the callback.
            if (!shouldCaptureNotification(
                    hasNotificationAccess = isConnected,
                    trackingEnabled = trackingEnabled,
                    allowedPackages = allowedCache,
                    packageName = packageName,
                    ownPackage = applicationContext.packageName
                )
            ) return@launch

            if (!matchesTitleFilter(content.title, titleFilters[packageName].orEmpty())) {
                return@launch
            }
            if (isPremium &&
                containsBlockedWord(content.title, content.message, blockWords[packageName].orEmpty())
            ) return@launch

            // Before the dedupe below: a photo's link often arrives only in a later re-post
            // whose text is unchanged, which the dedupe would drop. Its own job, so the copy
            // starts at once (the link stops working on the app's next update).
            if (isPremium && saveMediaEnabled) {
                val media = NotificationContentExtractor.extractMedia(notification)
                if (media.isNotEmpty()) captureMedia(notificationKey, media)
            }

            // The combined text merges identical lines, so a second "📷 Photo" (or "ok") would
            // look like an unchanged re-post and be dropped. For chat threads, each message's
            // own time is part of what counts as a change; a true re-post keeps the same times.
            val dedupeIdentity = if (messages.isEmpty()) {
                content.normalizedForDedupe()
            } else {
                content.normalizedForDedupe() + "\u0001" +
                    messages.joinToString("\u0002") { "${it.timestamp}|${it.fingerprint()}" }
            }
            if (!cache.allowAndReserve(notificationKey, dedupeIdentity)) {
                return@launch
            }

            val contentFingerprint = content.contentFingerprint()
            val verdict = activeContent.onPosted(
                notificationKey,
                if (messages.isEmpty()) contentFingerprint else sha256(dedupeIdentity)
            )
            if (verdict == ActiveContentTracker.Verdict.Unchanged) return@launch

            // A summary repeats what its children already say; save the children only.
            // Apps often post the summary a moment before its children, so let them land.
            if (isGroupSummary(notification)) {
                // A chat summary ("5 messages from 2 chats") lists lines of its chats with no
                // times. WhatsApp sometimes updates only the summary and re-posts the chat
                // later; that chat notification brings each message with its time, so a
                // summary would only add a block of repeated lines.
                if (notification.category == Notification.CATEGORY_MESSAGE) return@launch
                delay(SUMMARY_SETTLE_MS)
                if (hasActiveGroupChildren(sbn)) return@launch
            }

            val conversation = NotificationConversationDetector.detect(
                packageName = packageName,
                notification = notification,
                appLabel = fetchAppName(packageManager, packageName)
            )
            val row = NotificationEntity(
                packageName = packageName,
                title = content.title,
                message = content.message,
                receivedAt = postTime,
                notificationKey = notificationKey,
                contentFingerprint = contentFingerprint,
                conversationTitle = content.conversationTitle,
                conversationKey = conversation?.key,
                conversationName = conversation?.displayName
            )

            try {
                val dao = AppDatabase.getInstance(applicationContext).notificationDao()
                val outcome = CaptureOutcome()
                // Apps fire several posts per message within milliseconds; checking and
                // inserting under one lock stops parallel posts from each saving a copy.
                persistMutex.withLock {
                    when {
                        messages.isNotEmpty() -> {
                            // Only an update of a thread that stayed on screen can lose a
                            // message; after a restart (Unknown) nothing is known to compare.
                            if (verdict == ActiveContentTracker.Verdict.Changed) {
                                recoverVanished(dao, row, messages, previouslyShown, outcome)
                            }
                            saveNewMessages(dao, row, messages, outcome)
                        }
                        isDeletedPlaceholder(row.message) -> {
                            // Only a fresh change of this very notification counts: after a
                            // restart (Unknown) the newest row may not be the one that went.
                            if (verdict == ActiveContentTracker.Verdict.Changed) {
                                recoverDeleted(dao, row, messageTime = null, receivedAt = null)
                                    ?.let(outcome.recovered::add)
                            }
                        }
                        else -> saveNotification(dao, row, verdict, outcome)
                    }
                }
                raiseAlerts(outcome, sourceIntent = notification.contentIntent)
                if (messages.isNotEmpty()) maybeAutoReply(dao, notification, outcome)
                // Debounced, and a no-op when no widget is on the home screen.
                if (outcome.saved.isNotEmpty() || outcome.recovered.isNotEmpty()) {
                    WidgetUpdater.request(applicationContext)
                }
                enforceRetentionIfDue(dao)
            } catch (t: Throwable) {
                // A failing disk/DB (full, locked, mid-migration) must never crash the
                // listener process; losing one notification beats losing the listener.
                CrashReporter.record(t)
            }
        }
    }

    /**
     * Chat apps re-post the whole unread thread on every new message ("hi", then "hi / how are
     * you", ...). Saving the combined text would repeat older messages, so each message becomes
     * its own row and only messages not saved before are inserted.
     */
    private suspend fun saveNewMessages(
        dao: NotificationDao,
        row: NotificationEntity,
        messages: List<ExtractedMessage>,
        outcome: CaptureOutcome
    ) {
        val latestSaved = row.notificationKey?.let {
            dao.latestReceivedAtForKey(it, since = row.receivedAt - KEY_DEDUPE_WINDOW_MS)
        }
        val sameTimeSeen = HashMap<Long, Int>()
        messages.forEach { message ->
            // Message times come from the sender's clock; never place a message in the future.
            val receivedAt = message.timestamp
                .takeIf { it > 0 && it <= row.receivedAt }
                ?: row.receivedAt
            // The message's own time identifies it in the thread on every re-post; receivedAt
            // does not when the sender's clock runs ahead (it is then this post's time).
            val messageTime = message.timestamp.takeIf { it > 0 }
            val key = row.notificationKey
            // Its place among this post's messages sent in the same second (saved rows share
            // that time, so it tells a second message from a re-post of the first).
            val ordinal = messageTime?.let { sameTimeSeen.merge(it, 1, Int::plus)!! - 1 } ?: 0
            // A deleted message keeps its place (and time) in the re-posted thread with its text
            // swapped for "This message was deleted": flag the saved original, save nothing.
            if (isDeletedPlaceholder(message.text)) {
                recoverDeleted(dao, row, messageTime = messageTime, receivedAt = receivedAt)
                    ?.let(outcome.recovered::add)
                return@forEach
            }
            if (key != null && messageTime != null) {
                val savedAtTime = dao.getMessagesAt(key, messageTime)
                if (savedAtTime.size > ordinal) {
                    // Already saved; new text at the same time means the sender edited it.
                    applyEdit(dao, savedAtTime, ordinal, message, row)
                    return@forEach
                }
                // Deleted for good, yet still unread in the chat app's notification.
                if (dao.wasMessageDeleted(key, messageTime)) return@forEach
                // Older than the newest saved row of this thread: captured earlier (rows saved
                // before message times were stored have none). The same time is decided above.
                if (latestSaved != null && receivedAt < latestSaved) return@forEach
            } else if (latestSaved != null && receivedAt <= latestSaved) {
                // Anything at or before the newest saved row of this thread was already captured.
                return@forEach
            }
            if (isOwnReplyEcho(dao, row.conversationKey, message.text, receivedAt)) return@forEach
            val fingerprint = message.fingerprint()
            val duplicate = if (key != null && messageTime != null) {
                dao.hasSameMessageContentBetween(
                    packageName = row.packageName,
                    contentFingerprint = fingerprint,
                    from = receivedAt - CONTENT_DEDUPE_WINDOW_MS,
                    to = receivedAt + CONTENT_DEDUPE_WINDOW_MS,
                    notificationKey = key,
                    messageTime = messageTime
                )
            } else {
                dao.hasSameContentBetween(
                    packageName = row.packageName,
                    contentFingerprint = fingerprint,
                    from = receivedAt - CONTENT_DEDUPE_WINDOW_MS,
                    to = receivedAt + CONTENT_DEDUPE_WINDOW_MS
                )
            }
            if (duplicate) return@forEach
            val saved = row.copy(
                message = message.displayText(row.title),
                receivedAt = receivedAt,
                contentFingerprint = fingerprint,
                messageTime = messageTime
            )
            outcome.saved += saved.copy(id = dao.insertApp(saved))
        }
    }

    /**
     * WhatsApp shows an edited message by re-posting the thread with that message's time
     * unchanged and its text replaced; there is no "edited" flag. The row then shows the new
     * text and keeps the first one in originalMessage.
     */
    private suspend fun applyEdit(
        dao: NotificationDao,
        savedAtTime: List<SavedMessageRow>,
        ordinal: Int,
        message: ExtractedMessage,
        row: NotificationEntity
    ) {
        val fingerprint = message.fingerprint()
        // Same text as a saved row at this time: a plain re-post, nothing changed.
        if (savedAtTime.any { it.contentFingerprint == fingerprint }) return
        val target = savedAtTime[ordinal]
        // A recovered deleted message keeps the text it was deleted with.
        if (target.deletedAt != null) return
        dao.markEdited(
            id = target.id,
            message = message.displayText(row.title),
            contentFingerprint = fingerprint,
            editedAt = row.receivedAt
        )
    }

    /**
     * Newer WhatsApp drops a message deleted for everyone from the re-posted thread instead of
     * showing "This message was deleted"; flag the saved originals that vanished.
     */
    private suspend fun recoverVanished(
        dao: NotificationDao,
        row: NotificationEntity,
        messages: List<ExtractedMessage>,
        previouslyShown: List<ExtractedMessage>?,
        outcome: CaptureOutcome
    ) {
        val key = row.notificationKey ?: return
        // From the oldest message either post showed: deleting the oldest one leaves it only
        // in the previous post.
        val oldest = (messages + previouslyShown.orEmpty()).minOf { it.timestamp }
        if (oldest <= 0) return
        val standing = dao.standingMessagesFrom(key, oldest)
        if (standing.isEmpty()) return
        val vanished = findVanishedMessageIds(
            saved = standing.mapNotNull { saved ->
                saved.messageTime?.let { SavedThreadMessage(saved.id, it, saved.contentFingerprint) }
            },
            posted = messages,
            previouslyShown = previouslyShown
        ).toSet()
        // Logged when the thread lost a message or something was flagged: a drop with nothing
        // flagged is a possible miss, worth seeing too.
        if (vanished.isNotEmpty() || (previouslyShown != null && messages.size < previouslyShown.size)) {
            DeletionLog.log(applicationContext) {
                val gone = standing.filter { it.id in vanished }.joinToString { DeletionLog.quote(it.message) }
                "Thread ${DeletionLog.quote(row.title)} re-posted: " +
                    "${previouslyShown?.size ?: "?"} → ${messages.size} messages; " +
                    "shown ${messages.map { "${it.text.take(12)}@${it.timestamp}" }}; " +
                    "saved ${standing.map { "${it.message.take(12)}@${it.messageTime}" }}; " +
                    if (vanished.isEmpty()) "nothing flagged (scrolled out or unknown)" else "vanished → DELETED: $gone"
            }
        }
        if (vanished.isEmpty()) return
        val now = System.currentTimeMillis()
        standing.filter { it.id in vanished }.forEach { target ->
            if (isDeletedPlaceholder(target.message)) return@forEach
            if (dao.markDeleted(target.id, now) > 0) outcome.recovered += target
        }
    }

    /**
     * Flags the saved message a sender deleted and returns it. With a [receivedAt] (chat
     * threads) only that exact message qualifies, found by its [messageTime] (older rows by
     * [receivedAt]); without one, the notification's newest saved row does.
     */
    private suspend fun recoverDeleted(
        dao: NotificationDao,
        row: NotificationEntity,
        messageTime: Long?,
        receivedAt: Long?
    ): NotificationEntity? {
        val key = row.notificationKey ?: return null
        val now = System.currentTimeMillis()
        val target = if (receivedAt != null) {
            // -1 never matches a real time, so rows are then found by receivedAt only.
            dao.findStandingMessage(key, messageTime = messageTime ?: -1L, receivedAt = receivedAt)
        } else {
            dao.recentStandingForKey(key, since = now - KEY_DEDUPE_WINDOW_MS, limit = 1).firstOrNull()
        }
        if (target == null) {
            DeletionLog.log(applicationContext) {
                "\"This message was deleted\" in ${DeletionLog.quote(row.title)}: no saved original found"
            }
            return null
        }
        if (isDeletedPlaceholder(target.message)) return null
        val marked = dao.markDeleted(target.id, now) > 0
        DeletionLog.log(applicationContext) {
            "\"This message was deleted\" in ${DeletionLog.quote(row.title)} → " +
                (if (marked) "DELETED: " else "already flagged: ") + DeletionLog.quote(target.message)
        }
        return if (marked) target else null
    }

    /**
     * Copies each new photo / voice note of a chat post and attaches it to its saved message
     * (same thread key and message time). The row may not exist yet when this runs, since the
     * text is saved by the same post's main job, so attaching retries for a few seconds.
     *
     * Matching uses the message's own time, never receivedAt: when the sender's clock runs
     * ahead, receivedAt is the post time, which a newer message of the same post shares.
     */
    private fun captureMedia(notificationKey: String, media: List<ExtractedMedia>) {
        media.forEach { item ->
            val messageTime = item.timestamp.takeIf { it > 0 } ?: return@forEach
            val slot = "$notificationKey|$messageTime"
            if (slot in mediaSettled || !mediaInFlight.add(slot)) return@forEach
            serviceScope.launch {
                try {
                    val dao = AppDatabase.getInstance(applicationContext).notificationDao()
                    if (dao.hasMediaFor(notificationKey, messageTime)) {
                        mediaSettled += slot
                        return@launch
                    }
                    // Null when access already lapsed; the next re-post brings a fresh link.
                    val name = SavedMedia.copy(applicationContext, item) ?: return@launch
                    var attached = false
                    for (attempt in 0 until MEDIA_ATTACH_ATTEMPTS) {
                        if (attempt > 0) delay(MEDIA_ATTACH_RETRY_MS)
                        attached = persistMutex.withLock {
                            val id = dao.findMessageMissingMedia(notificationKey, messageTime)
                            id != null && dao.attachMedia(id, name, item.kind.storedValue) > 0
                        }
                        if (attached) break
                    }
                    if (attached) {
                        mediaSettled += slot
                        mediaMisses.remove(slot)
                    } else {
                        SavedMedia.delete(applicationContext, name)
                        // Its row may still come with a later post; each brings a fresh link.
                        // Give up after a few posts: a message the dedupe never saves must not
                        // be copied again on every update of the thread.
                        val misses = (mediaMisses[slot] ?: 0) + 1
                        if (misses >= MEDIA_MAX_MISSED_POSTS) {
                            mediaSettled += slot
                            mediaMisses.remove(slot)
                        } else {
                            mediaMisses[slot] = misses
                        }
                    }
                } catch (t: Throwable) {
                    CrashReporter.record(t)
                } finally {
                    mediaInFlight -= slot
                }
            }
        }
    }

    /**
     * Keyword alerts for what this post saved. [sourceIntent] is the posting
     * notification's tap action, reused by a keyword alert's "Open" button.
     */

    private fun raiseAlerts(outcome: CaptureOutcome, sourceIntent: PendingIntent? = null) {
        val context = applicationContext
        // Deleted messages and photos never raise an alert: the user opens the app to see them.

        // Free: one keyword, no quiet hours and no Mute button (Premium).
        val rules = activeKeywordRules(keywordRules, isPremium)
        if (rules.isNotEmpty()) {
            val now = System.currentTimeMillis()
            val quiet = keywordQuietHours?.takeIf { isPremium }?.let { range ->
                val time = java.time.LocalTime.now()
                (time.hour * 60 + time.minute) in range
            } ?: false
            outcome.saved.forEach { saved ->
                val match = matchKeywordRule(
                    rules, saved.packageName, saved.title, saved.message, saved.conversationName, now
                ) ?: return@forEach
                SmartAlerts.showKeyword(
                    context,
                    match = match,
                    appName = fetchAppName(packageManager, saved.packageName),
                    sender = saved.title,
                    message = saved.message,
                    notificationId = saved.id,
                    packageName = saved.packageName,
                    chatKey = saved.conversationKey ?: saved.notificationKey ?: saved.title,
                    sourceIntent = sourceIntent,
                    quiet = quiet,
                    canMute = isPremium
                )
            }
        }
    }

    /** Answers a new one-to-one WhatsApp message when the user turned auto reply on (see [AutoReply]). */
    private fun maybeAutoReply(dao: NotificationDao, notification: Notification, outcome: CaptureOutcome) {
        val newest = outcome.saved.maxByOrNull { it.receivedAt } ?: return
        val chat = newest.conversationKey ?: return
        val now = System.currentTimeMillis()
        if (!AutoReply.shouldAnswer(
                settings = autoReply.forPlan(isPremium),
                packageName = newest.packageName,
                conversationKey = chat,
                isGroup = NotificationConversationDetector.isGroup(notification),
                messageAt = newest.receivedAt,
                lastOwnMessageAt = NotificationContentExtractor.lastOwnMessageAt(notification),
                lastAutoReplyAt = AutoReplyLog.lastSentAt(applicationContext, chat),
                now = now
            )
        ) return
        if (!autoReply.isActiveNow(applicationContext)) return
        if (!autoReplyGate.tryTake(chat, now)) return
        serviceScope.launch {
            var sent = false
            try {
                // Also covers replies sent before a restart, which the gate no longer knows.
                if (dao.hasOwnReplySince(chat, now - AutoReply.COOLDOWN_MS)) return@launch
                delay(AutoReply.DELAY_MS)
                // Turned off, no longer chosen, answered from the app, or the phone unlocked, while waiting.
                val settings = autoReply.forPlan(isPremium)
                if (!settings.enabled || !settings.allows(chat) || !settings.isActiveNow(applicationContext)) return@launch
                if (dao.hasOwnReplySince(chat, now)) return@launch
                val text = settings.message.ifBlank { getString(R.string.auto_reply_default) }
                sent = ReplySender.send(applicationContext, chat, text)
                if (sent) AutoReplyLog.sent(applicationContext, chat, System.currentTimeMillis())
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                CrashReporter.record(t)
            } finally {
                if (!sent) autoReplyGate.release(chat)
            }
        }
    }

    /** What one post changed: rows saved (keyword alerts) and originals recovered (deleted). */
    private class CaptureOutcome {
        val saved = mutableListOf<NotificationEntity>()
        val recovered = mutableListOf<NotificationEntity>()
    }

    private suspend fun saveNotification(
        dao: NotificationDao,
        row: NotificationEntity,
        verdict: ActiveContentTracker.Verdict,
        outcome: CaptureOutcome
    ) {
        val key = row.notificationKey ?: return
        val fingerprint = row.contentFingerprint ?: return
        val now = System.currentTimeMillis()
        // After a listener restart the tracker is empty: a re-post of a still-shown
        // notification then matches the newest row saved under its key.
        if (verdict == ActiveContentTracker.Verdict.Unknown &&
            dao.latestFingerprintForKey(key, since = now - KEY_DEDUPE_WINDOW_MS) == fingerprint
        ) return
        if (dao.hasSameContentBetween(
                packageName = row.packageName,
                contentFingerprint = fingerprint,
                from = now - CONTENT_DEDUPE_WINDOW_MS,
                to = Long.MAX_VALUE
            )
        ) return
        if (isOwnReplyEcho(dao, row.conversationKey, row.message, now)) return
        outcome.saved += row.copy(id = dao.insertApp(row))
    }

    /** True when [text] is a reply this app just sent into the chat, echoed back by the chat app. */
    private suspend fun isOwnReplyEcho(
        dao: NotificationDao,
        conversationKey: String?,
        text: String,
        at: Long
    ): Boolean = conversationKey != null && dao.hasOwnReplyBetween(
        conversationKey = conversationKey,
        message = text,
        from = at - OWN_REPLY_ECHO_WINDOW_MS,
        to = at + OWN_REPLY_ECHO_WINDOW_MS
    )

    // The reason-carrying overload, so the probe can tell an app cancel from a swipe; the
    // default implementation chains down to onNotificationRemoved(sbn) below.
    override fun onNotificationRemoved(
        sbn: StatusBarNotification,
        rankingMap: RankingMap,
        reason: Int
    ) = guarded { handleRemoved(sbn, rankingMap, reason) }

    private fun handleRemoved(sbn: StatusBarNotification, rankingMap: RankingMap, reason: Int) {
        NotificationProbe.removed(sbn, reason)
        val key = sbn.key
        val now = SystemClock.elapsedRealtime()
        // Both are taken so neither outlives the notification.
        val survivor = key?.let { loneSurvivors.take(it, now) }
        val solo = key?.let { soloMessages.take(it, now) }
        val packageName = sbn.packageName
        val whatsApp = packageName in SoloMessages.PACKAGES
        val threadTitle = sbn.notification.extras?.getCharSequence(Notification.EXTRA_TITLE)?.toString()
        val title = { DeletionLog.quote(threadTitle) }

        if (whatsApp && isGroupSummary(sbn.notification)) {
            // A lone message waiting for its summary is decided by how close the two went.
            val decided = soloCancels.onSummaryRemoved(packageName, now, reason)
            DeletionLog.log(applicationContext) { "Summary removed (${removalReasonName(reason)})" }
            decided?.let { onLoneMessageDecided(it, "removed") }
            super.onNotificationRemoved(sbn, rankingMap, reason)
            return
        }

        val appCancelled = reason == REASON_APP_CANCEL || reason == REASON_GROUP_SUMMARY_CANCELED
        val verdict: String = when {
            key == null || (survivor == null && solo == null) -> "no candidate (not one message, or older than the window) → not deleted"
            !appCancelled -> "removed by ${removalReasonName(reason)}, not the app → not deleted"
            // Gone the moment it arrived: the chat was open; nobody deletes that fast.
            survivor == null && SoloMessages.tooSoonToBeDeleted(solo!!.arrivedAt, now) ->
                "lone message ${DeletionLog.quote(solo.message.text)} gone ${now - solo.arrivedAt} ms " +
                    "after arriving (too soon for a delete) → not deleted"
            // A thread left with one message after a deletion is near certain, unless the user
            // swiped its summary away.
            survivor != null -> {
                val swiped = whatsApp && reason == REASON_GROUP_SUMMARY_CANCELED &&
                    soloCancels.onThreadRemoved(packageName, key, survivor, now, reason) != SoloCancels.Verdict.Deleted
                if (swiped) {
                    "last one left after a deletion, but its summary was not cancelled by the app → not deleted"
                } else {
                    recoverLoneSurvivor(key, survivor, guess = false)
                    "last one left after a deletion: ${DeletionLog.quote(survivor.text)} → DELETED"
                }
            }
            // A lone message: WhatsApp's own cancel looks the same for a deletion and a read;
            // when its summary goes tells them apart.
            whatsApp -> when (soloCancels.onThreadRemoved(packageName, key, solo!!.message, now, reason, threadTitle)) {
                SoloCancels.Verdict.Deleted -> {
                    recoverLoneSurvivor(key, solo.message, guess = false)
                    "lone message ${DeletionLog.quote(solo.message.text)}: summary went first or says deleted → DELETED"
                }
                SoloCancels.Verdict.NotDeleted ->
                    "lone message ${DeletionLog.quote(solo.message.text)}: summary swiped or went separately → not deleted"
                SoloCancels.Verdict.Wait -> {
                    serviceScope.launch {
                        delay(SoloCancels.SUMMARY_WAIT_MS)
                        // The summary stayed (other chats showing): no signal. Most phones keep
                        // some chat's notification up, so guessing here flagged nearly every chat
                        // the user read (seen on a device); a missed deletion is the lesser harm.
                        soloCancels.expire(packageName, solo.message)?.let { message ->
                            DeletionLog.log(applicationContext) {
                                "Lone message ${DeletionLog.quote(message.text)}: summary stayed → not marked (no signal)"
                            }
                        }
                    }
                    "lone message ${DeletionLog.quote(solo.message.text)}: waiting for its summary"
                }
            }
            else -> {
                recoverLoneSurvivor(key, solo!!.message, guess = true)
                "lone message ${DeletionLog.quote(solo.message.text)} → POSSIBLY DELETED"
            }
        }
        if (whatsApp) {
            DeletionLog.log(applicationContext) { "Thread ${title()} removed (${removalReasonName(reason)}); $verdict" }
        }
        // Read (the app cancelled it, or the user tapped it): its messages can no longer be
        // found deleted. A swiped thread can still come back with a message gone, so its media
        // waits for the sweep (dropOrphanedUndeletedMedia).
        if (key != null && (reason == REASON_APP_CANCEL || reason == REASON_CLICK)) {
            dropUndeletedMedia(key, System.currentTimeMillis())
        }
        super.onNotificationRemoved(sbn, rankingMap, reason)
    }

    /**
     * Only photos and voice notes of deleted messages are kept. They are copied as they arrive
     * (the chat app's link stops working soon), and once the chat's notification is gone its
     * messages can no longer be found deleted, so the media of those still standing goes. Waits
     * first for this removal's own verdict, which may mark the last message deleted.
     */
    private fun dropUndeletedMedia(notificationKey: String, removedAt: Long) {
        serviceScope.launch {
            delay(MEDIA_VERDICT_WAIT_MS)
            try {
                val dao = AppDatabase.getInstance(applicationContext).notificationDao()
                val dropped = persistMutex.withLock {
                    val rows = dao.standingMediaOfKey(notificationKey, receivedBefore = removedAt)
                    if (rows.isNotEmpty()) dao.clearMediaForIds(rows.map { it.id })
                    rows
                }
                dropped.forEach { SavedMedia.delete(applicationContext, it.mediaPath) }
            } catch (t: Throwable) {
                CrashReporter.record(t)
            }
        }
    }

    /**
     * Media of messages that were never deleted and are past WhatsApp's delete-for-everyone
     * limit (about two days), whose notification no longer shows: swiped threads, and any
     * [dropUndeletedMedia] missed while the listener was down. Looks back a few days only.
     */
    private suspend fun dropOrphanedUndeletedMedia(dao: NotificationDao, now: Long) {
        val showing = runCatching { activeNotifications.orEmpty().mapNotNull { it.key }.toSet() }
            .getOrNull() ?: return
        val dropped = persistMutex.withLock {
            val rows = dao.standingMediaBetween(from = now - MEDIA_SWEEP_LOOKBACK_MS, to = now - MEDIA_DELETE_LIMIT_MS)
                .filter { it.notificationKey == null || it.notificationKey !in showing }
            if (rows.isNotEmpty()) dao.clearMediaForIds(rows.map { it.id })
            rows
        }
        dropped.forEach { SavedMedia.delete(applicationContext, it.mediaPath) }
    }

    /** See [SoloCancels.onSummarySaysDeleted]. */
    private fun noteSummarySaysDeleted(packageName: String, summary: Notification) {
        val extras = summary.extras ?: return
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString() ?: return
        val text = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString().orEmpty()
        if (!isDeletedPlaceholder(text)) return
        DeletionLog.log(applicationContext) { "Summary says deleted for ${DeletionLog.quote(title)}" }
        soloCancels.onSummarySaysDeleted(packageName, title, SystemClock.elapsedRealtime())
            ?.let { onLoneMessageDecided(it, "says deleted,") }
    }

    /**
     * A lone message waiting for its summary, decided when the summary was [how]. When a summary
     * that stays is updated, only its text tells anything, not its timing: measured 183-320 ms
     * after a deletion and 355 ms after a read.
     */
    private fun onLoneMessageDecided(decided: SoloCancels.Decided, how: String) {
        val deleted = decided.verdict == SoloCancels.Verdict.Deleted
        if (deleted) recoverLoneSurvivor(decided.key, decided.message, guess = false)
        DeletionLog.log(applicationContext) {
            "Lone message ${DeletionLog.quote(decided.message.text)}: summary $how " +
                (if (deleted) "with it → DELETED" else "after the chat → not deleted (read or marked as read)")
        }
    }

    private fun removalReasonName(reason: Int): String = when (reason) {
        REASON_APP_CANCEL -> "app cancel"
        REASON_GROUP_SUMMARY_CANCELED -> "group cancel"
        REASON_CLICK -> "tap"
        REASON_CANCEL -> "swipe"
        REASON_CANCEL_ALL -> "clear all"
        REASON_LISTENER_CANCEL -> "listener"
        REASON_TIMEOUT -> "timeout"
        else -> "reason $reason"
    }

    /**
     * The last message of a thread was deleted for everyone and WhatsApp cancelled the thread.
     * [guess] marks a lone message cancelled soon after arrival, which reading the chat also does.
     */
    private fun recoverLoneSurvivor(key: String, survivor: ExtractedMessage, guess: Boolean) {
        serviceScope.launch {
            try {
                val dao = AppDatabase.getInstance(applicationContext).notificationDao()
                val outcome = CaptureOutcome()
                persistMutex.withLock {
                    val fingerprint = survivor.fingerprint()
                    val target = dao.standingMessagesFrom(key, survivor.timestamp).firstOrNull {
                        it.messageTime == survivor.timestamp && it.contentFingerprint == fingerprint
                    } ?: return@withLock
                    if (isDeletedPlaceholder(target.message)) return@withLock
                    if (dao.markDeleted(target.id, System.currentTimeMillis(), guess) > 0) {
                        outcome.recovered += target.copy(deletedGuess = guess)
                    }
                }
                raiseAlerts(outcome)
                if (outcome.recovered.isNotEmpty()) WidgetUpdater.request(applicationContext)
            } catch (t: Throwable) {
                CrashReporter.record(t)
            }
        }
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification) {
        sbn.key?.let(activeContent::onRemoved)
        sbn.key?.let(shownThreads::forget)
        sbn.key?.let(ReplyTargetStore::forgetNotification)
    }

    private fun isGroupSummary(notification: Notification): Boolean =
        (notification.flags and Notification.FLAG_GROUP_SUMMARY) != 0

    private fun hasActiveGroupChildren(summary: StatusBarNotification): Boolean = runCatching {
        activeNotifications.orEmpty().any {
            it.packageName == summary.packageName &&
                it.groupKey == summary.groupKey &&
                it.key != summary.key &&
                !isGroupSummary(it.notification)
        }
    }.getOrDefault(false)

    private fun shouldSkip(
        notification: Notification,
        content: ExtractedNotificationContent
    ): Boolean {
        val isOngoing = (notification.flags and Notification.FLAG_ONGOING_EVENT) != 0
        val isForegroundService =
            (notification.flags and Notification.FLAG_FOREGROUND_SERVICE) != 0

        if (isOngoing || isForegroundService) return true

        // Meaningful group summaries are allowed; empty summaries fail this shared content check.
        return !content.hasMeaningfulContent
    }

    private suspend fun enforceRetentionIfDue(
        dao: NotificationDao,
        now: Long = System.currentTimeMillis()
    ) {
        if (!retentionGate.tryAcquire(now)) return

        val retention = historyRetentionDays
        if (retention > 0) {
            dao.deleteActiveNotificationsOlderThan(now - TimeUnit.DAYS.toMillis(retention.toLong()))
        }
        // Trash purges on its own fixed schedule, even when history is kept forever.
        dao.deleteTrashedBefore(
            now - TimeUnit.DAYS.toMillis(SettingState.TRASH_RETENTION_DAYS.toLong())
        )
        dao.forgetDeletedMessagesBefore(now - DELETED_MESSAGE_MEMORY_MS)
        dropOrphanedUndeletedMedia(dao, now)
        // Files of the rows just removed (and of any cleared in the app meanwhile).
        SavedMedia.sweepOrphans(applicationContext, dao, now)
    }

    companion object {
        /**
         * Live binding state, readable from the UI process (the listener runs in the
         * default app process). False also while the service has never been created.
         */
        var isConnected: Boolean
            get() = connectedState.value
            private set(value) {
                connectedState.value = value
            }

        private val connectedState = MutableStateFlow(false)

        /** [isConnected] as a flow, so the UI follows connects and drops while it is open. */
        val connected: StateFlow<Boolean> = connectedState.asStateFlow()

        /** Last known user toggle, readable by the delayed alert after the instance is gone. */
        @Volatile private var trackingEnabledSnapshot: Boolean = true

        private val KEY_DEDUPE_WINDOW_MS = TimeUnit.HOURS.toMillis(24)
        private val CONTENT_DEDUPE_WINDOW_MS = TimeUnit.MINUTES.toMillis(5)
        /** How long a deleted chat message is kept from coming back with its unread thread. */
        private val DELETED_MESSAGE_MEMORY_MS = TimeUnit.DAYS.toMillis(30)
        private val OWN_REPLY_ECHO_WINDOW_MS = TimeUnit.MINUTES.toMillis(2)
        private val SUMMARY_SETTLE_MS = TimeUnit.SECONDS.toMillis(2)
        private val RETENTION_CLEANUP_INTERVAL_MS = TimeUnit.HOURS.toMillis(6)
        private val DISCONNECT_ALERT_DELAY_MS = TimeUnit.SECONDS.toMillis(45)
        private val WATCHDOG_CHECK_DELAY_MS = TimeUnit.SECONDS.toMillis(30)

        /** Covers the main job's summary settle (2 s) plus a margin. */
        private const val MEDIA_ATTACH_ATTEMPTS = 4
        private const val MEDIA_ATTACH_RETRY_MS = 1_500L
        private const val MEDIA_SETTLED_CAPACITY = 512
        private const val MEDIA_MAX_MISSED_POSTS = 3
        /** A removal's own verdict waits up to SUMMARY_WAIT_MS for the summary; then the save. */
        private const val MEDIA_VERDICT_WAIT_MS = SoloCancels.SUMMARY_WAIT_MS + 3_500L
        /** WhatsApp lets a sender delete for everyone for about two days. */
        private val MEDIA_DELETE_LIMIT_MS = TimeUnit.DAYS.toMillis(2) + TimeUnit.HOURS.toMillis(12)
        /** The sweep runs every 6 h; this leaves room for a listener that was down a while. */
        private val MEDIA_SWEEP_LOOKBACK_MS = TimeUnit.DAYS.toMillis(7)
    }
}

internal fun matchesTitleFilter(title: String, filters: Set<String>): Boolean {
    if (filters.isEmpty()) return true
    val normalizedTitle = title.lowercase(Locale.ROOT).replace("\\s".toRegex(), "")
    return filters.any { filter ->
        normalizedTitle.contains(filter.lowercase(Locale.ROOT).replace("\\s".toRegex(), ""))
    }
}

/**
 * Never captures [ownPackage]: our keyword alerts repeat the matched text, so capturing them
 * would match again and re-post an alert about the alert, forever.
 */
internal fun shouldCaptureNotification(
    hasNotificationAccess: Boolean,
    trackingEnabled: Boolean,
    allowedPackages: Set<String>,
    packageName: String,
    ownPackage: String
): Boolean = hasNotificationAccess && trackingEnabled &&
    packageName != ownPackage && packageName in allowedPackages
