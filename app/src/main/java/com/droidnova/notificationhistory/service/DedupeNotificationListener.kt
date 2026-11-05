package com.droidnova.notificationhistory.service

import android.app.Notification
import android.content.ComponentName
import android.os.Handler
import android.os.Looper
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.droidnova.notificationhistory.core.permission.NotificationAccessChecker
import com.droidnova.notificationhistory.data.datastore.UserPreferences
import com.droidnova.notificationhistory.data.db.AppDatabase
import com.droidnova.notificationhistory.data.db.NotificationDao
import com.droidnova.notificationhistory.data.db.NotificationEntity
import com.droidnova.notificationhistory.data.mapper.fetchAppName
import com.droidnova.notificationhistory.data_shared.SettingState
import com.droidnova.notificationhistory.utils.CrashReporter
import java.util.Locale
import java.util.concurrent.TimeUnit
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

    private val cache = DedupeCache(ttlMs = 2000L)
    private val activeContent = ActiveContentTracker()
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

    // Premium features; each only acts while isPremium is true.
    @Volatile private var isPremium: Boolean = false
    @Volatile private var blockWords: Map<String, Set<String>> = emptyMap()
    @Volatile private var keywordAlerts: Set<String> = emptySet()
    @Volatile private var deletedAlertsEnabled: Boolean = true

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
        serviceScope.launch { prefs.keywordAlerts.collect { keywordAlerts = it } }
        serviceScope.launch { prefs.deletedAlertsEnabled.collect { deletedAlertsEnabled = it } }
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

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        val packageName = sbn.packageName ?: return
        // Our own alerts must never be captured or matched (see shouldCaptureNotification).
        if (packageName == applicationContext.packageName) return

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

        // The system key is stable for updates; the fallback is not package-only.
        val notificationKey = sbn.key ?: "$packageName:${sbn.id}:${sbn.tag.orEmpty()}"
        val postTime = sbn.postTime
        val notification = sbn.notification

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

            if (!cache.allowAndReserve(notificationKey, content.normalizedForDedupe())) {
                return@launch
            }

            val contentFingerprint = content.contentFingerprint()
            val verdict = activeContent.onPosted(notificationKey, contentFingerprint)
            if (verdict == ActiveContentTracker.Verdict.Unchanged) return@launch

            // A summary repeats what its children already say; save the children only.
            // Apps often post the summary a moment before its children, so let them land.
            if (isGroupSummary(notification)) {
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
            val messages = NotificationContentExtractor.extractMessages(notification)

            try {
                val dao = AppDatabase.getInstance(applicationContext).notificationDao()
                val outcome = CaptureOutcome()
                // Apps fire several posts per message within milliseconds; checking and
                // inserting under one lock stops parallel posts from each saving a copy.
                persistMutex.withLock {
                    when {
                        messages.isNotEmpty() -> saveNewMessages(dao, row, messages, outcome)
                        isDeletedPlaceholder(row.message) -> {
                            // Only a fresh change of this very notification counts: after a
                            // restart (Unknown) the newest row may not be the one that went.
                            if (verdict == ActiveContentTracker.Verdict.Changed) {
                                recoverDeleted(dao, row, timestamp = null)?.let(outcome.recovered::add)
                            }
                        }
                        else -> saveNotification(dao, row, verdict, outcome)
                    }
                }
                raiseAlerts(outcome)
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
        messages.forEach { message ->
            // Message times come from the sender's clock; never place a message in the future.
            val receivedAt = message.timestamp
                .takeIf { it > 0 && it <= row.receivedAt }
                ?: row.receivedAt
            // A deleted message keeps its place (and time) in the re-posted thread with its text
            // swapped for "This message was deleted": flag the saved original, save nothing.
            if (isDeletedPlaceholder(message.text)) {
                recoverDeleted(dao, row, timestamp = receivedAt)?.let(outcome.recovered::add)
                return@forEach
            }
            // Anything at or before the newest saved row of this thread was already captured.
            if (latestSaved != null && receivedAt <= latestSaved) return@forEach
            if (isOwnReplyEcho(dao, row.conversationKey, message.text, receivedAt)) return@forEach
            val fingerprint = message.fingerprint()
            if (dao.hasSameContentBetween(
                    packageName = row.packageName,
                    contentFingerprint = fingerprint,
                    from = receivedAt - CONTENT_DEDUPE_WINDOW_MS,
                    to = receivedAt + CONTENT_DEDUPE_WINDOW_MS
                )
            ) return@forEach
            val saved = row.copy(
                message = message.displayText(row.title),
                receivedAt = receivedAt,
                contentFingerprint = fingerprint
            )
            dao.insertApp(saved)
            outcome.saved += saved
        }
    }

    /**
     * Flags the saved message a sender deleted and returns it. With a [timestamp] (chat threads)
     * only that exact message qualifies; without one, the notification's newest saved row does.
     */
    private suspend fun recoverDeleted(
        dao: NotificationDao,
        row: NotificationEntity,
        timestamp: Long?
    ): NotificationEntity? {
        val key = row.notificationKey ?: return null
        val now = System.currentTimeMillis()
        val target = if (timestamp != null) {
            dao.findStandingMessage(key, timestamp)
        } else {
            dao.recentStandingForKey(key, since = now - KEY_DEDUPE_WINDOW_MS, limit = 1).firstOrNull()
        } ?: return null
        if (isDeletedPlaceholder(target.message)) return null
        return if (dao.markDeleted(target.id, now) > 0) target else null
    }

    /** Premium alerts for what this post saved or recovered. */
    private fun raiseAlerts(outcome: CaptureOutcome) {
        if (!isPremium) return
        val context = applicationContext
        if (deletedAlertsEnabled) {
            outcome.recovered.forEach { original ->
                SmartAlerts.showDeletedMessage(
                    context,
                    appName = fetchAppName(packageManager, original.packageName),
                    sender = original.title,
                    original = original.message
                )
            }
        }
        val keywords = keywordAlerts
        if (keywords.isNotEmpty()) {
            outcome.saved.forEach { saved ->
                val keyword = matchedKeyword("${saved.title}\n${saved.message}", keywords) ?: return@forEach
                SmartAlerts.showKeyword(
                    context,
                    keyword = keyword,
                    appName = fetchAppName(packageManager, saved.packageName),
                    sender = saved.title,
                    message = saved.message
                )
            }
        }
    }

    /** What one post changed: rows saved (keyword alerts) and originals recovered (deleted alerts). */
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
        dao.insertApp(row)
        outcome.saved += row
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

    override fun onNotificationRemoved(sbn: StatusBarNotification) {
        sbn.key?.let(activeContent::onRemoved)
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
        private val OWN_REPLY_ECHO_WINDOW_MS = TimeUnit.MINUTES.toMillis(2)
        private val SUMMARY_SETTLE_MS = TimeUnit.SECONDS.toMillis(2)
        private val RETENTION_CLEANUP_INTERVAL_MS = TimeUnit.HOURS.toMillis(6)
        private val DISCONNECT_ALERT_DELAY_MS = TimeUnit.SECONDS.toMillis(45)
        private val WATCHDOG_CHECK_DELAY_MS = TimeUnit.SECONDS.toMillis(30)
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
