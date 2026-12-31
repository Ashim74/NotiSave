package com.droidnova.notificationhistory.data.datastore

import com.droidnova.notificationhistory.utils.CrashReporter
import java.io.IOException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.retry
import kotlinx.coroutines.flow.catch
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import android.content.Context
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.droidnova.notificationhistory.BuildConfig
import com.droidnova.notificationhistory.core.review.ReviewState
import com.droidnova.notificationhistory.data.datastore.DataStoreKeys.ALLOWED_APPS_KEY
import com.droidnova.notificationhistory.data.datastore.DataStoreKeys.BLOCK_PREFIX
import com.droidnova.notificationhistory.data.datastore.DataStoreKeys.DEBUG_PREMIUM
import com.droidnova.notificationhistory.data.datastore.DataStoreKeys.FILTERS_PREFIX
import com.droidnova.notificationhistory.data.datastore.DataStoreKeys.HIDDEN_APPS
import com.droidnova.notificationhistory.data.datastore.DataStoreKeys.HISTORY_RETENTION_DAYS
import com.droidnova.notificationhistory.data.datastore.DataStoreKeys.IS_PREMIUM
import com.droidnova.notificationhistory.data.datastore.DataStoreKeys.KEYWORD_ALERTS
import com.droidnova.notificationhistory.data.datastore.DataStoreKeys.KEY_USER_WANTS_TRACKING
import com.droidnova.notificationhistory.data.datastore.DataStoreKeys.LAUNCH_COUNT
import com.droidnova.notificationhistory.data.datastore.DataStoreKeys.LISTENER_CONNECTED
import com.droidnova.notificationhistory.data.datastore.DataStoreKeys.MEDIA_WARN_AT_BYTES
import com.droidnova.notificationhistory.data.datastore.DataStoreKeys.ONBOARDING_COMPLETE
import com.droidnova.notificationhistory.data.datastore.DataStoreKeys.SAVE_MEDIA
import com.droidnova.notificationhistory.data.datastore.DataStoreKeys.SHOW_RATE_US_CARD
import com.droidnova.notificationhistory.data.datastore.DataStoreKeys.THEME_COLOR
import com.droidnova.notificationhistory.data.datastore.DataStoreKeys.THEME_MODE
import com.droidnova.notificationhistory.data.model.TimeOfDayRange
import com.droidnova.notificationhistory.data_shared.SettingState
import com.droidnova.notificationhistory.data_shared.ThemeColor
import com.droidnova.notificationhistory.data_shared.ThemeMode
import com.droidnova.notificationhistory.service.AutoReplyRepeat
import com.droidnova.notificationhistory.data.model.ChatLook
import com.droidnova.notificationhistory.data.model.ChatLooks
import com.droidnova.notificationhistory.service.AutoReplySettings
import com.droidnova.notificationhistory.service.AutoReplyWhen
import com.droidnova.notificationhistory.service.KeywordRule
import com.droidnova.notificationhistory.service.RULE_SEPARATOR
import com.droidnova.notificationhistory.service.SavedMedia
import com.droidnova.notificationhistory.service.buildKeywordRules
import com.droidnova.notificationhistory.service.normalizeKeywordEntry
import com.droidnova.notificationhistory.service.replaceRuleValues
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map


private const val READ_RETRIES = 3L
private const val READ_RETRY_MS = 200L

private val Context.dataStore by preferencesDataStore(
    name = DataStoreKeys.PREF_NAME,
    // A damaged file (the phone died while writing) would otherwise close the app at every start.
    corruptionHandler = ReplaceFileCorruptionHandler { error ->
        CrashReporter.record(error)
        emptyPreferences()
    }
)

/**
 * An explicit flag always wins. Without one (every install older than 0.20), a user who has
 * selected apps or launched more than once is an upgrader and must not see the intro again.
 * The launch counter increments before the first frame, so a brand-new install reads 1.
 */
internal fun resolveOnboardingComplete(
    storedFlag: Boolean?,
    hasAllowedApps: Boolean,
    launchCount: Int
): Boolean = storedFlag ?: (hasAllowedApps || launchCount > 1)

class UserPreferences(private val context: Context) {

    /** The settings; a read that fails is tried again before the defaults are used. */
    private val stored: Flow<Preferences> = context.dataStore.data
        .retry(READ_RETRIES) { error -> (error is IOException).also { if (it) delay(READ_RETRY_MS) } }
        .catch { error ->
            if (error !is IOException) throw error
            CrashReporter.record(error)
            emit(emptyPreferences())
        }

    private val allowedAppsKey = stringSetPreferencesKey(ALLOWED_APPS_KEY)

    val settingFlow: Flow<SettingState> = stored.map { preferences->
        val allowed = preferences[allowedAppsKey] ?: emptySet()
        SettingState(
            launchCount = preferences[LAUNCH_COUNT] ?: 0,
            showRateUsCard = preferences[SHOW_RATE_US_CARD]?: true,
            userToggleTracking = preferences[KEY_USER_WANTS_TRACKING] ?: true,
            selectedAppsCount = allowed.size,
            historyRetentionDays = preferences[HISTORY_RETENTION_DAYS]
                ?: SettingState.DEFAULT_HISTORY_RETENTION_DAYS,
           // allowedApps = allowed,
        )
    }


    suspend fun setToggleTracking(enabled: Boolean) {
        context.dataStore.edit { prefs ->
            prefs[KEY_USER_WANTS_TRACKING] = enabled
        }
    }

    // New: Flow allowed apps list
    val allowedApps: Flow<Set<String>> = stored.map { prefs ->
        prefs[allowedAppsKey] ?: emptySet()
    }

    // Per-app title filters
    fun titleFiltersFor(packageName: String): Flow<Set<String>> =
        stored.map { prefs ->
            prefs[stringSetPreferencesKey(FILTERS_PREFIX + packageName)] ?: emptySet()
        }

    val allTitleFilters: Flow<Map<String, Set<String>>> = stored.map { prefs ->
        val map = mutableMapOf<String, Set<String>>()
        prefs.asMap().forEach { (key, value) ->
            val name = (key as Preferences.Key<*>).name
            if (name.startsWith(FILTERS_PREFIX)) {
                val pkg = name.removePrefix(FILTERS_PREFIX)
                @Suppress("UNCHECKED_CAST")
                val set = value as? Set<String> ?: emptySet()
                map[pkg] = set
            }
        }
        map
    }

    val isPremium: Flow<Boolean> = stored.map { prefs -> prefs.hasPremium() }

    /** Debug builds: Premium unlocked without a purchase; the billing check never clears it. */
    val debugPremium: Flow<Boolean> = stored.map { prefs -> prefs.debugPremium() }

    suspend fun setDebugPremium(enabled: Boolean) {
        context.dataStore.edit { it[DEBUG_PREMIUM] = enabled }
    }

    private fun Preferences.debugPremium(): Boolean =
        BuildConfig.DEBUG && (this[DEBUG_PREMIUM] ?: true)

    private fun Preferences.hasPremium(): Boolean = this[IS_PREMIUM] == true || debugPremium()

    suspend fun setPremium(isPremium: Boolean) {
        context.dataStore.edit { prefs ->
            prefs[IS_PREMIUM] = isPremium
        }
    }

    // Written by the notification listener; lets the UI show a reconnect state.
    val listenerConnected: Flow<Boolean> = stored.map { prefs ->
        prefs[LISTENER_CONNECTED] ?: false
    }

    suspend fun setListenerConnected(connected: Boolean) {
        context.dataStore.edit { prefs ->
            prefs[LISTENER_CONNECTED] = connected
        }
    }

    val oemGuidanceDismissed: Flow<Boolean> = stored.map { prefs ->
        prefs[DataStoreKeys.OEM_GUIDANCE_DISMISSED] ?: false
    }

    suspend fun dismissOemGuidance() {
        context.dataStore.edit { it[DataStoreKeys.OEM_GUIDANCE_DISMISSED] = true }
    }

    val reliabilitySetupShown: Flow<Boolean> = stored.map { prefs ->
        prefs[DataStoreKeys.RELIABILITY_SETUP_SHOWN] ?: false
    }

    suspend fun markReliabilitySetupShown() {
        context.dataStore.edit { it[DataStoreKeys.RELIABILITY_SETUP_SHOWN] = true }
    }

    /** True once the user acknowledged that in-app reply is new and may not work everywhere. */
    val replyNoticeShown: Flow<Boolean> = stored.map { prefs ->
        prefs[DataStoreKeys.REPLY_NOTICE_SHOWN] ?: false
    }

    /** The user's own quick replies; null until they first edit the ready-made ones. */
    val quickReplies: Flow<List<String>?> = stored.map { prefs ->
        prefs[DataStoreKeys.QUICK_REPLIES]?.lines()?.filter { it.isNotBlank() }
    }

    suspend fun setQuickReplies(replies: List<String>) {
        context.dataStore.edit { it[DataStoreKeys.QUICK_REPLIES] = replies.joinToString("\n") }
    }

    val autoReply: Flow<AutoReplySettings> = stored.map { prefs ->
        AutoReplySettings(
            enabled = prefs[DataStoreKeys.AUTO_REPLY_ENABLED] ?: false,
            message = prefs[DataStoreKeys.AUTO_REPLY_MESSAGE].orEmpty(),
            chosen = prefs[DataStoreKeys.AUTO_REPLY_CHOSEN].orEmpty()
                .associate { it.substringAfter('\n') to it.substringBefore('\n') },
            repeat = AutoReplyRepeat.entries.find { it.name == prefs[DataStoreKeys.AUTO_REPLY_REPEAT] }
                ?: AutoReplyRepeat.AFTER_HOUR,
            answerWhen = AutoReplyWhen.entries.find { it.name == prefs[DataStoreKeys.AUTO_REPLY_WHEN] }
                ?: AutoReplyWhen.ALWAYS,
            hours = prefs[DataStoreKeys.AUTO_REPLY_FROM]?.let { from ->
                prefs[DataStoreKeys.AUTO_REPLY_TO]?.let { to -> runCatching { TimeOfDayRange(from, to) }.getOrNull() }
            } ?: AutoReplySettings.DEFAULT_HOURS,
            onSince = prefs[DataStoreKeys.AUTO_REPLY_ON_SINCE] ?: 0
        )
    }.distinctUntilChanged()

    suspend fun setAutoReplyEnabled(enabled: Boolean) {
        context.dataStore.edit {
            it[DataStoreKeys.AUTO_REPLY_ENABLED] = enabled
            if (enabled) it[DataStoreKeys.AUTO_REPLY_ON_SINCE] = System.currentTimeMillis()
        }
    }

    suspend fun setAutoReplyMessage(message: String) {
        context.dataStore.edit { it[DataStoreKeys.AUTO_REPLY_MESSAGE] = message }
    }

    suspend fun setAutoReplyWhen(answerWhen: AutoReplyWhen) {
        context.dataStore.edit { it[DataStoreKeys.AUTO_REPLY_WHEN] = answerWhen.name }
    }

    suspend fun setAutoReplyHours(hours: TimeOfDayRange) {
        context.dataStore.edit {
            it[DataStoreKeys.AUTO_REPLY_FROM] = hours.startMinute
            it[DataStoreKeys.AUTO_REPLY_TO] = hours.endMinute
        }
    }

    suspend fun setAutoReplyRepeat(repeat: AutoReplyRepeat) {
        context.dataStore.edit { it[DataStoreKeys.AUTO_REPLY_REPEAT] = repeat.name }
    }

    /** Adds the chat to the chosen ones, or takes it out. */
    suspend fun toggleAutoReplyChosen(conversationKey: String, name: String) {
        context.dataStore.edit { prefs ->
            val saved = prefs[DataStoreKeys.AUTO_REPLY_CHOSEN].orEmpty()
            val others = saved.filterTo(HashSet()) { it.substringAfter('\n') != conversationKey }
            prefs[DataStoreKeys.AUTO_REPLY_CHOSEN] =
                if (others.size < saved.size) others
                else others + "${name.replace('\n', ' ')}\n$conversationKey"
        }
    }

    /**
     * Adds one chat to the chosen ones or takes it out. Adding also turns auto reply on, but not
     * when it is off with other people chosen: they would start getting it too. Returns whether
     * auto reply is on.
     */
    suspend fun setAutoReplyFor(conversationKey: String, name: String, chosen: Boolean): Boolean {
        val after = context.dataStore.edit { prefs ->
            val others = prefs[DataStoreKeys.AUTO_REPLY_CHOSEN].orEmpty()
                .filterTo(HashSet()) { it.substringAfter('\n') != conversationKey }
            if (chosen && others.isEmpty() && prefs[DataStoreKeys.AUTO_REPLY_ENABLED] != true) {
                prefs[DataStoreKeys.AUTO_REPLY_ENABLED] = true
                prefs[DataStoreKeys.AUTO_REPLY_ON_SINCE] = System.currentTimeMillis()
            }
            prefs[DataStoreKeys.AUTO_REPLY_CHOSEN] =
                if (chosen) others + "${name.replace('\n', ' ')}\n$conversationKey" else others
        }
        return after[DataStoreKeys.AUTO_REPLY_ENABLED] ?: false
    }

    val chatLooks: Flow<ChatLooks> = stored.map { prefs ->
        ChatLooks(
            all = ChatLook.ofAllChats(prefs[DataStoreKeys.CHAT_LOOK]),
            own = prefs[DataStoreKeys.CHAT_LOOK_OWN].orEmpty()
                .associate { it.substringAfter('\n') to ChatLook.decode(it.substringBefore('\n')) }
        )
    }.distinctUntilChanged()

    suspend fun setChatLook(look: ChatLook) {
        context.dataStore.edit { it[DataStoreKeys.CHAT_LOOK] = look.encode() }
    }

    /** Gives one chat its own look; null takes it away again. */
    suspend fun setOwnChatLook(conversationKey: String, look: ChatLook?) {
        context.dataStore.edit { prefs ->
            val others = prefs[DataStoreKeys.CHAT_LOOK_OWN].orEmpty()
                .filterTo(HashSet()) { it.substringAfter('\n') != conversationKey }
            prefs[DataStoreKeys.CHAT_LOOK_OWN] =
                if (look == null) others else others + "${look.encode()}\n$conversationKey"
        }
    }

    val keywordTapHintDone: Flow<Boolean> = stored.map { prefs ->
        prefs[DataStoreKeys.KEYWORD_TAP_HINT_DONE] ?: false
    }

    suspend fun markKeywordTapHintDone() {
        context.dataStore.edit { it[DataStoreKeys.KEYWORD_TAP_HINT_DONE] = true }
    }

    val dismissedKeywordSuggestions: Flow<Set<Int>> = stored.map { prefs ->
        prefs[DataStoreKeys.KEYWORD_SUGGESTIONS_DISMISSED].orEmpty().mapNotNullTo(HashSet()) { it.toIntOrNull() }
    }

    suspend fun dismissKeywordSuggestion(index: Int) {
        context.dataStore.edit {
            it[DataStoreKeys.KEYWORD_SUGGESTIONS_DISMISSED] =
                it[DataStoreKeys.KEYWORD_SUGGESTIONS_DISMISSED].orEmpty() + index.toString()
        }
    }

    suspend fun markReplyNoticeShown() {
        context.dataStore.edit { it[DataStoreKeys.REPLY_NOTICE_SHOWN] = true }
    }

    /**
     * The flag is written by the onboarding flow (added in 0.20) and, for users upgrading from
     * older versions, by [incrementLaunchCount] at startup: anyone who already selected apps or
     * launched the app more than once is treated as onboarded instead of being shown the intro.
     * The fallback only covers the moment before that first write lands.
     */
    val onboardingComplete: Flow<Boolean> = stored.map { prefs ->
        resolveOnboardingComplete(
            storedFlag = prefs[ONBOARDING_COMPLETE],
            hasAllowedApps = prefs[allowedAppsKey]?.isNotEmpty() == true,
            launchCount = prefs[LAUNCH_COUNT] ?: 0
        )
    }

    suspend fun setOnboardingComplete() {
        context.dataStore.edit { prefs ->
            prefs[ONBOARDING_COMPLETE] = true
        }
    }

    val themeMode: Flow<ThemeMode> = stored.map { prefs ->
        ThemeMode.fromStorageKey(prefs[THEME_MODE])
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.dataStore.edit { prefs ->
            prefs[THEME_MODE] = mode.storageKey
        }
    }

    val themeColor: Flow<ThemeColor> = stored.map { prefs ->
        ThemeColor.fromStorageKey(prefs[THEME_COLOR])
    }

    suspend fun setThemeColor(color: ThemeColor) {
        context.dataStore.edit { prefs ->
            prefs[THEME_COLOR] = color.storageKey
        }
    }

    // ---- Premium features ----

    /** Words that raise an alert when a saved notification contains one. */
    val keywordAlerts: Flow<Set<String>> = stored.map { it[KEYWORD_ALERTS] ?: emptySet() }

    suspend fun addKeywordAlert(word: String) {
        val entry = normalizeKeywordEntry(word)
        if (entry.isNotEmpty()) editStringSet(KEYWORD_ALERTS) { it + entry }
    }

    /** Removes a keyword alert and all of its own settings. */
    suspend fun removeKeywordAlert(word: String) {
        context.dataStore.edit { prefs ->
            prefs.editSet(KEYWORD_ALERTS) { it - word }
            listOf(DataStoreKeys.KEYWORD_RULE_APPS, DataStoreKeys.KEYWORD_RULE_SENDERS, DataStoreKeys.KEYWORD_RULE_PAUSED)
                .forEach { key -> prefs.editSet(key) { replaceRuleValues(it, word, emptySet()) } }
        }
    }

    /** Keyword alerts with their settings, newest first. */
    val keywordRules: Flow<List<KeywordRule>> = stored.map { prefs ->
        buildKeywordRules(
            entries = prefs[KEYWORD_ALERTS].orEmpty(),
            apps = prefs[DataStoreKeys.KEYWORD_RULE_APPS].orEmpty(),
            senders = prefs[DataStoreKeys.KEYWORD_RULE_SENDERS].orEmpty(),
            paused = prefs[DataStoreKeys.KEYWORD_RULE_PAUSED].orEmpty()
        )
    }.distinctUntilChanged()

    suspend fun setKeywordApps(entry: String, apps: Set<String>) =
        editStringSet(DataStoreKeys.KEYWORD_RULE_APPS) { replaceRuleValues(it, entry, apps) }

    suspend fun setKeywordSenders(entry: String, senders: Set<String>) =
        editStringSet(DataStoreKeys.KEYWORD_RULE_SENDERS) { replaceRuleValues(it, entry, senders) }

    /** [until] 0 turns the keyword back on; [KeywordRule.PAUSED] pauses it until turned on. */
    suspend fun setKeywordPausedUntil(entry: String, until: Long) =
        editStringSet(DataStoreKeys.KEYWORD_RULE_PAUSED) {
            replaceRuleValues(it, entry, if (until > 0L) setOf(until.toString()) else emptySet())
        }

    /** Quiet hours for keyword alerts (they arrive without sound); null = off. */
    val keywordQuietHours: Flow<TimeOfDayRange?> = stored.map { prefs ->
        val start = prefs[DataStoreKeys.KEYWORD_QUIET_START]
        val end = prefs[DataStoreKeys.KEYWORD_QUIET_END]
        if (start == null || end == null || start == end) null
        else runCatching { TimeOfDayRange(start, end) }.getOrNull()
    }.distinctUntilChanged()

    suspend fun setKeywordQuietHours(range: TimeOfDayRange?) {
        context.dataStore.edit { prefs ->
            if (range == null) {
                prefs.remove(DataStoreKeys.KEYWORD_QUIET_START)
                prefs.remove(DataStoreKeys.KEYWORD_QUIET_END)
            } else {
                prefs[DataStoreKeys.KEYWORD_QUIET_START] = range.startMinute
                prefs[DataStoreKeys.KEYWORD_QUIET_END] = range.endMinute
            }
        }
    }

    /** Every keyword setting as tagged lines, for backups ("type␟entry␟value"). */
    suspend fun exportKeywordSettings(): Set<String> {
        val prefs = stored.first()
        return buildSet {
            prefs[DataStoreKeys.KEYWORD_RULE_APPS].orEmpty().forEach { add("apps$RULE_SEPARATOR$it") }
            prefs[DataStoreKeys.KEYWORD_RULE_SENDERS].orEmpty().forEach { add("senders$RULE_SEPARATOR$it") }
        }
    }

    /** Adds what [exportKeywordSettings] wrote to the settings already here. */
    suspend fun importKeywordSettings(lines: Collection<String>) {
        context.dataStore.edit { prefs ->
            lines.forEach { line ->
                val type = line.substringBefore(RULE_SEPARATOR)
                val rest = line.substringAfter(RULE_SEPARATOR, "")
                if (rest.isEmpty()) return@forEach
                when (type) {
                    "apps" -> prefs.editSet(DataStoreKeys.KEYWORD_RULE_APPS) { it + rest }
                    "senders" -> prefs.editSet(DataStoreKeys.KEYWORD_RULE_SENDERS) { it + rest }
                }
            }
        }
    }

    private fun androidx.datastore.preferences.core.MutablePreferences.editSet(
        key: Preferences.Key<Set<String>>,
        change: (Set<String>) -> Set<String>
    ) {
        val next = change(this[key].orEmpty()).filterTo(linkedSetOf()) { it.isNotBlank() }
        if (next.isEmpty()) remove(key) else this[key] = next
    }

    /** Premium: keep copies of chat photos and voice notes. On by default once Premium. */
    val saveMediaEnabled: Flow<Boolean> = stored.map { it[SAVE_MEDIA] ?: true }

    suspend fun setSaveMediaEnabled(enabled: Boolean) {
        context.dataStore.edit { it[SAVE_MEDIA] = enabled }
    }

    /** Where the storage popup shows next; starts at [SavedMedia.WARN_STEP_BYTES] (500 MB). */
    val mediaWarnAtBytes: Flow<Long> =
        stored.map { it[MEDIA_WARN_AT_BYTES] ?: SavedMedia.WARN_STEP_BYTES }

    suspend fun setMediaWarnAtBytes(bytes: Long) {
        context.dataStore.edit { it[MEDIA_WARN_AT_BYTES] = bytes }
    }

    /** Apps the user chose to hide, whether or not Premium is active. */
    val hiddenApps: Flow<Set<String>> = stored.map { it[HIDDEN_APPS] ?: emptySet() }

    /**
     * The apps to keep out of History, Home and Insights right now: hiding is a Premium feature,
     * so nothing stays hidden without it. Premium and the set come from the same snapshot, so a
     * Premium user never sees hidden apps flash in while preferences load.
     */
    val effectiveHiddenApps: Flow<Set<String>> = stored
        .map { prefs -> if (prefs.hasPremium()) prefs[HIDDEN_APPS] ?: emptySet() else emptySet() }
        .distinctUntilChanged()

    suspend fun setAppHidden(packageName: String, hidden: Boolean) =
        editStringSet(HIDDEN_APPS) { if (hidden) it + packageName else it - packageName }

    /** Per-app block words: a notification containing any of them is never saved. */
    val allBlockWords: Flow<Map<String, Set<String>>> = stored.map { prefs ->
        buildMap {
            prefs.asMap().forEach { (key, value) ->
                if (key.name.startsWith(BLOCK_PREFIX)) {
                    @Suppress("UNCHECKED_CAST")
                    put(key.name.removePrefix(BLOCK_PREFIX), value as? Set<String> ?: emptySet())
                }
            }
        }
    }

    suspend fun addBlockWord(packageName: String, word: String) =
        editStringSet(stringSetPreferencesKey(BLOCK_PREFIX + packageName)) { it + word.trim() }

    suspend fun removeBlockWord(packageName: String, word: String) =
        editStringSet(stringSetPreferencesKey(BLOCK_PREFIX + packageName)) { it - word }

    suspend fun clearBlockWords(packageName: String) {
        context.dataStore.edit { it.remove(stringSetPreferencesKey(BLOCK_PREFIX + packageName)) }
    }

    /** Applies [change] to a string set, dropping blank entries; an empty result removes the key. */
    private suspend fun editStringSet(key: Preferences.Key<Set<String>>, change: (Set<String>) -> Set<String>) {
        context.dataStore.edit { prefs ->
            val next = change(prefs[key] ?: emptySet()).filterTo(linkedSetOf()) { it.isNotBlank() }
            if (next.isEmpty()) prefs.remove(key) else prefs[key] = next
        }
    }

    suspend fun allowApp(packageAppName: String) {
        context.dataStore.edit { prefs ->
            val currentAppsPackage = prefs[allowedAppsKey] ?: emptySet()
            prefs[allowedAppsKey] = currentAppsPackage + packageAppName
        }
    }

    suspend fun blockApp(packageAppName: String) {
        context.dataStore.edit { prefs ->
            val currentAppsPackage = prefs[allowedAppsKey] ?: emptySet()
            prefs[allowedAppsKey] = currentAppsPackage - packageAppName
        }
    }

    suspend fun setAllowedApps(packageNames: Set<String>) {
        context.dataStore.edit { prefs ->
            prefs[allowedAppsKey] = packageNames
        }
    }

    suspend fun addTitleFilter(packageName: String, title: String) {
        val key = stringSetPreferencesKey(FILTERS_PREFIX + packageName)
        context.dataStore.edit { prefs ->
            val curr = prefs[key] ?: emptySet()
            val newTitle = title.trim()
            if (newTitle.isNotEmpty()) {
                prefs[key] = curr + newTitle
            }
        }
    }

    suspend fun removeTitleFilter(packageName: String, title: String) {
        val key = stringSetPreferencesKey(FILTERS_PREFIX + packageName)
        context.dataStore.edit { prefs ->
            val curr = prefs[key] ?: emptySet()
            prefs[key] = curr - title
        }
    }

    suspend fun clearTitleFilters(packageName: String) {
        val key = stringSetPreferencesKey(FILTERS_PREFIX + packageName)
        context.dataStore.edit { prefs ->
            prefs[key] = emptySet()
        }
    }

    suspend fun updateLaunchCount(value:Int){
        context.dataStore.edit { preference->
            preference[LAUNCH_COUNT] = value
        }
    }

    /**
     * Atomic read-modify-write; the previous read-then-write could lose concurrent increments.
     * Also settles the onboarding flag on the first launch that lacks one, so the upgrade
     * heuristic is judged once instead of live: otherwise ticking apps mid-onboarding jumped to
     * Home without saving the flag, and clearing every app later brought onboarding back.
     */
    suspend fun incrementLaunchCount() {
        context.dataStore.edit { preference ->
            val launchCount = (preference[LAUNCH_COUNT] ?: 0) + 1
            preference[LAUNCH_COUNT] = launchCount
            if (preference[ONBOARDING_COMPLETE] == null) {
                preference[ONBOARDING_COMPLETE] = resolveOnboardingComplete(
                    storedFlag = null,
                    hasAllowedApps = preference[allowedAppsKey]?.isNotEmpty() == true,
                    launchCount = launchCount
                )
            }
        }
    }

    /**
     * Counts one "it helped" moment (the user read, copied or restored a saved notification) and
     * returns the review state after it. Also stamps the first-open time the first time it runs.
     */
    suspend fun recordValueMoment(now: Long): ReviewState {
        val prefs = context.dataStore.edit { p ->
            if (p[DataStoreKeys.FIRST_OPEN_AT] == null) p[DataStoreKeys.FIRST_OPEN_AT] = now
            p[DataStoreKeys.VALUE_MOMENTS] = (p[DataStoreKeys.VALUE_MOMENTS] ?: 0) + 1
        }
        return ReviewState(
            firstOpenAt = prefs[DataStoreKeys.FIRST_OPEN_AT] ?: now,
            launchCount = prefs[LAUNCH_COUNT] ?: 0,
            valueMoments = prefs[DataStoreKeys.VALUE_MOMENTS] ?: 0,
            lastAskedAt = prefs[DataStoreKeys.REVIEW_LAST_ASKED_AT],
            askCount = prefs[DataStoreKeys.REVIEW_ASK_COUNT] ?: 0
        )
    }

    /** Stamps the first-open time if it isn't set yet (called on every launch). */
    suspend fun markFirstOpen(now: Long) {
        context.dataStore.edit { p ->
            if (p[DataStoreKeys.FIRST_OPEN_AT] == null) p[DataStoreKeys.FIRST_OPEN_AT] = now
        }
    }

    suspend fun markReviewAsked(now: Long) {
        context.dataStore.edit { p ->
            p[DataStoreKeys.REVIEW_LAST_ASKED_AT] = now
            p[DataStoreKeys.REVIEW_ASK_COUNT] = (p[DataStoreKeys.REVIEW_ASK_COUNT] ?: 0) + 1
        }
    }

    /** When the rewarded ad-free period ends (epoch millis); 0 if never earned. */
    val adFreeUntil: Flow<Long> = stored.map { it[DataStoreKeys.AD_FREE_UNTIL] ?: 0L }

    suspend fun setAdFreeUntil(until: Long) {
        context.dataStore.edit { it[DataStoreKeys.AD_FREE_UNTIL] = until }
    }

    suspend fun hideRateUsCard(){
        context.dataStore.edit {
            it[SHOW_RATE_US_CARD] = false
        }
    }
    suspend fun updateHistoryRetentionDays(days: Int) {
        context.dataStore.edit { preference ->
            preference[HISTORY_RETENTION_DAYS] = days
        }
    }
}
