package com.droidnova.notificationhistory

import com.droidnova.notificationhistory.utils.orFallback
import com.droidnova.notificationhistory.utils.CrashSafeViewModel
import com.droidnova.notificationhistory.utils.crashSafeScope
import android.app.Application
import android.content.Context
import android.net.Uri
import android.text.format.DateUtils
import android.widget.Toast
import com.droidnova.notificationhistory.core.apps.AppInfoCache
import com.droidnova.notificationhistory.core.permission.NotificationAccessChecker
import com.droidnova.notificationhistory.data.backup.BackupFormatException
import com.droidnova.notificationhistory.data.backup.BackupManager
import com.droidnova.notificationhistory.data.datastore.UserPreferences
import com.droidnova.notificationhistory.data.db.AppDatabase
import com.droidnova.notificationhistory.data.db.NoteEntity
import com.droidnova.notificationhistory.data.db.NotificationEntity
import com.droidnova.notificationhistory.data.mapper.convertEntityToModel
import com.droidnova.notificationhistory.data.model.HistoryDateFilter
import com.droidnova.notificationhistory.data.model.HistoryFilterState
import com.droidnova.notificationhistory.data.model.NotificationModel
import com.droidnova.notificationhistory.data.model.TimeOfDayRange
import com.droidnova.notificationhistory.data.model.toDateBounds
import com.droidnova.notificationhistory.data_shared.SettingState
import com.droidnova.notificationhistory.data_shared.ThemeColor
import com.droidnova.notificationhistory.data_shared.ThemeMode
import com.droidnova.notificationhistory.presentation.components.ButterflyWelcome
import com.droidnova.notificationhistory.presentation.components.HomePetals
import com.droidnova.notificationhistory.presentation.components.areAlertsEnabled
import com.droidnova.notificationhistory.presentation.components.formatReminderTime
import com.droidnova.notificationhistory.presentation.screens.conversations.ConversationDetailUiState
import com.droidnova.notificationhistory.presentation.screens.conversations.ConversationHistoryController
import com.droidnova.notificationhistory.presentation.screens.conversations.ConversationListUiState
import com.droidnova.notificationhistory.presentation.screens.conversations.ConversationQuery
import com.droidnova.notificationhistory.presentation.screens.conversations.PendingReply
import com.droidnova.notificationhistory.presentation.screens.home.HomeUiEvent
import com.droidnova.notificationhistory.presentation.screens.notes.FREE_NOTE_LIMIT
import com.droidnova.notificationhistory.presentation.screens.notes.MAX_NOTE_LENGTH
import com.droidnova.notificationhistory.presentation.screens.notes.NoteStyle
import com.droidnova.notificationhistory.presentation.screens.select_app.AppInfo
import com.droidnova.notificationhistory.service.AutoReply
import com.droidnova.notificationhistory.service.AutoReplyRepeat
import com.droidnova.notificationhistory.data.model.ChatLook
import com.droidnova.notificationhistory.data.model.ChatLooks
import com.droidnova.notificationhistory.utils.WallpaperPhotos
import com.droidnova.notificationhistory.service.AutoReplySettings
import com.droidnova.notificationhistory.service.AutoReplyWhen
import com.droidnova.notificationhistory.service.DeletionLog
import com.droidnova.notificationhistory.service.KeywordMatchItem
import com.droidnova.notificationhistory.service.KeywordRule
import com.droidnova.notificationhistory.service.NotificationListener
import com.droidnova.notificationhistory.service.NotificationReminders
import com.droidnova.notificationhistory.service.ReplySender
import com.droidnova.notificationhistory.service.ReplyTarget
import com.droidnova.notificationhistory.service.ReplyTargetStore
import com.droidnova.notificationhistory.service.SavedMedia
import com.droidnova.notificationhistory.service.matchKeywordRule
import com.droidnova.notificationhistory.service.normalizeKeywordEntry
import com.droidnova.notificationhistory.utils.Analytics
import com.droidnova.notificationhistory.utils.CrashReporter
import com.droidnova.notificationhistory.utils.getInstalledApps
import java.time.LocalDate
import java.util.concurrent.TimeUnit
import kotlin.jvm.Volatile
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainViewModel(application: Application) : CrashSafeViewModel(application) {
    private val dao = AppDatabase.getInstance(application).notificationDao()
    private val userPrefs = UserPreferences(application)

    private val _settingState = MutableStateFlow(SettingState())
    val settingState: StateFlow<SettingState> = _settingState.asStateFlow()

    // The real value from the start: Home opens Keep capture running while access is missing.
    private val _hasNotificationAccess = MutableStateFlow(
        NotificationAccessChecker.hasNotificationAccessPermission(application)
    )
    val hasNotificationAccess: StateFlow<Boolean> = _hasNotificationAccess.asStateFlow()

    // The listener runs in this process, so its live state is the truth. The persisted flag only
    // bridges the first moments after a cold start, while the system is still binding.
    private val listenerStartupGraceOver = MutableStateFlow(false).also { over ->
        viewModelScope.launch {
            delay(LISTENER_STARTUP_GRACE_MS)
            over.value = true
        }
    }
    val listenerConnected: StateFlow<Boolean> =
        combine(
            userPrefs.listenerConnected,
            NotificationListener.connected,
            listenerStartupGraceOver,
            ::displayListenerConnected
        ).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), true)

    private val _events = MutableSharedFlow<HomeUiEvent>()
    val events: SharedFlow<HomeUiEvent> = _events.asSharedFlow()

    private val _history = MutableStateFlow<List<NotificationModel>>(emptyList())
    val history: StateFlow<List<NotificationModel>> = _history.asStateFlow()

    /** Pinned messages for the top of History, newest first; empty while Archived is open. */
    private val _pinnedHistory = MutableStateFlow<List<NotificationModel>>(emptyList())
    val pinnedHistory: StateFlow<List<NotificationModel>> = _pinnedHistory.asStateFlow()

    data class HistoryLoadState(
        val isLoadingMore: Boolean = false,
        val endReached: Boolean = false,
        /** True when the list stopped at [MAX_LOADED_HISTORY] rows rather than at the real end. */
        val isCapped: Boolean = false
    )

    private val _historyLoadState = MutableStateFlow(HistoryLoadState())
    val historyLoadState: StateFlow<HistoryLoadState> = _historyLoadState.asStateFlow()

    private val _historyFilters = MutableStateFlow(HistoryFilterState())
    val historyFilters: StateFlow<HistoryFilterState> = _historyFilters.asStateFlow()

    private val _appSummaries = MutableStateFlow<List<NotificationModel>>(emptyList())
    val appSummaries: StateFlow<List<NotificationModel>> = _appSummaries.asStateFlow()

    private val _trash = MutableStateFlow<List<NotificationModel>>(emptyList())
    val trash: StateFlow<List<NotificationModel>> = _trash.asStateFlow()

    private val _isTrashLoading = MutableStateFlow(true)
    val isTrashLoading: StateFlow<Boolean> = _isTrashLoading.asStateFlow()

    private val _titleFilters = MutableStateFlow<Map<String, Set<String>>>(emptyMap())
    val titleFilters: StateFlow<Map<String, Set<String>>> = _titleFilters.asStateFlow()

    private val _isHistoryRefreshing = MutableStateFlow(false)
    val isHistoryRefreshing: StateFlow<Boolean> = _isHistoryRefreshing.asStateFlow()

    val isPremium: StateFlow<Boolean> =
        userPrefs.isPremium.stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(5_000),
            false
        )

    /** null while DataStore is still loading; the splash stays up until it resolves. */
    val onboardingComplete: StateFlow<Boolean?> =
        userPrefs.onboardingComplete.map<Boolean, Boolean?> { it }
            .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    fun completeOnboarding() {
        ButterflyWelcome.setPending(getApplication(), true)
        HomePetals.set(getApplication(), HomePetals.Reason.Welcome)
        viewModelScope.launch { userPrefs.setOnboardingComplete() }
    }

    /** First-run convenience: if nothing is selected yet, pre-tick the installed messengers. */
    fun preselectCommonApps(installed: List<AppInfo>) {
        viewModelScope.launch {
            if (userPrefs.allowedApps.first().isNotEmpty()) return@launch
            val installedPackages = installed.mapTo(hashSetOf()) { it.packageName }
            val preset = COMMON_MESSAGING_APPS.filterTo(linkedSetOf()) { it in installedPackages }
            if (preset.isNotEmpty()) userPrefs.setAllowedApps(preset)
        }
    }

    // One-shot request from the "Search" launcher shortcut, consumed by HistoryScreen.
    private val _historySearchFocusRequested = MutableStateFlow(false)
    val historySearchFocusRequested: StateFlow<Boolean> = _historySearchFocusRequested.asStateFlow()

    fun requestHistorySearchFocus() {
        _historySearchFocusRequested.value = true
    }

    fun consumeHistorySearchFocus() {
        _historySearchFocusRequested.value = false
    }

    // Eager so the Activity applies the saved theme on its very first frame.
    val themeMode: StateFlow<ThemeMode> =
        userPrefs.themeMode.stateIn(viewModelScope, SharingStarted.Eagerly, ThemeMode.System)

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch { userPrefs.setThemeMode(mode) }
    }

    /** The saved color, falling back to teal if it is a Pro one and Premium is gone (refund). */
    val themeColor: StateFlow<ThemeColor> =
        combine(userPrefs.themeColor, userPrefs.isPremium) { color, premium ->
            if (color.pro && !premium) ThemeColor.Teal else color
        }.stateIn(viewModelScope, SharingStarted.Eagerly, ThemeColor.Teal)

    /** Callers route Pro colors to the Premium sheet for non-Premium users before calling this. */
    fun setThemeColor(color: ThemeColor) {
        viewModelScope.launch { userPrefs.setThemeColor(color) }
    }

    // ---- Premium features ----

    /** Messages their senders deleted, newest deletion first; null until the first read. */
    val deletedMessages: StateFlow<List<NotificationModel>?> =
        dao.observeDeleted()
            .map { rows -> rows.map { convertEntityToModel(getApplication(), it) } }
            .flowOn(Dispatchers.IO)
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** Messages with a saved photo or voice note; the Home row and the gallery screen. */
    val savedMedia: StateFlow<List<NotificationModel>?> =
        dao.observeSavedMedia()
            .map { rows -> rows.map { convertEntityToModel(getApplication(), it) } }
            .flowOn(Dispatchers.IO)
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val keywordAlerts: StateFlow<Set<String>> =
        userPrefs.keywordAlerts.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptySet())

    fun addKeywordAlert(word: String) {
        viewModelScope.launch { userPrefs.addKeywordAlert(word) }
    }

    fun removeKeywordAlert(word: String) {
        viewModelScope.launch { userPrefs.removeKeywordAlert(word) }
    }

    /** Keyword alerts with their own settings, newest first. */
    val keywordRules: StateFlow<List<KeywordRule>> =
        userPrefs.keywordRules.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val keywordQuietHours: StateFlow<TimeOfDayRange?> =
        userPrefs.keywordQuietHours.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    fun setKeywordApps(entry: String, apps: Set<String>) {
        viewModelScope.launch { userPrefs.setKeywordApps(entry, apps) }
    }

    fun setKeywordSenders(entry: String, senders: Set<String>) {
        viewModelScope.launch { userPrefs.setKeywordSenders(entry, senders) }
    }

    /** Pausing lasts until switched back on; switching on also ends a one-hour mute. */
    fun setKeywordPaused(entry: String, paused: Boolean) {
        viewModelScope.launch { userPrefs.setKeywordPausedUntil(entry, if (paused) KeywordRule.PAUSED else 0L) }
    }

    fun setKeywordQuietHours(range: TimeOfDayRange?) {
        viewModelScope.launch { userPrefs.setKeywordQuietHours(range) }
    }

    /** Saved rows of the last [KEYWORD_SCAN_DAYS] days, read when a keyword screen opens. */
    private val keywordScan = MutableStateFlow<List<NotificationEntity>?>(null)

    fun refreshKeywordScan() {
        viewModelScope.launch {
            val since = System.currentTimeMillis() - KEYWORD_SCAN_DAYS * DAY_MS
            keywordScan.value = withContext(Dispatchers.IO) { dao.activeSince(since, KEYWORD_SCAN_LIMIT) }
        }
    }

    /** Saved messages that match a keyword (paused ones too), newest first; null while loading. */
    val keywordMatches: StateFlow<List<KeywordMatchItem>?> =
        combine(keywordScan, userPrefs.keywordRules) { rows, rules ->
            rows?.mapNotNull { row ->
                val match = matchKeywordRule(
                    rules, row.packageName, row.title, row.message, row.conversationName,
                    now = 0L, includePaused = true
                ) ?: return@mapNotNull null
                KeywordMatchItem(convertEntityToModel(getApplication(), row), match.rule.entry, match.word)
            }
        }
            .flowOn(Dispatchers.Default)
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /**
     * How a keyword that isn't saved yet (or is being edited) would have done over the last
     * week: the messages it matches, newest first. Empty while nothing is loaded.
     */
    fun testKeyword(rule: KeywordRule, days: Int = 7): List<NotificationEntity> {
        val rows = keywordScan.value ?: return emptyList()
        if (normalizeKeywordEntry(rule.entry).isEmpty()) return emptyList()
        val since = System.currentTimeMillis() - days * DAY_MS
        val probe = rule.copy(entry = normalizeKeywordEntry(rule.entry), pausedUntil = 0L)
        return rows.filter { row ->
            row.receivedAt >= since && matchKeywordRule(
                listOf(probe), row.packageName, row.title, row.message, row.conversationName, now = 0L
            ) != null
        }
    }

    /**
     * Every scanned message (30 days) that one keyword matches on its own, newest first. Unlike
     * [keywordMatches], a message that another keyword also matches still counts here.
     */
    fun keywordMessages(rule: KeywordRule): List<NotificationModel> =
        testKeyword(rule, days = KEYWORD_SCAN_DAYS).map { convertEntityToModel(getApplication(), it) }

    /** Swiped away on the Matches screen: to Trash, then the matches are read again. */
    fun trashKeywordMatch(notification: NotificationModel) {
        removeNotificationFromUi(notification.id)
        viewModelScope.launch {
            withContext(Dispatchers.IO) { dao.moveNotificationToTrash(notification.id, System.currentTimeMillis()) }
            refreshKeywordScan()
        }
    }

    /** Delete all on the Matches screen: these messages to Trash, then the matches are read again. */
    fun trashKeywordMatches(ids: Set<Long>) {
        if (ids.isEmpty()) return
        removeTrashedNotificationsFromActiveUi(ids)
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                val trashedAt = System.currentTimeMillis()
                ids.chunked(TRASH_BATCH_SIZE).forEach { dao.moveNotificationsToTrash(it, trashedAt) }
            }
            refreshKeywordScan()
        }
    }

    /** Undo of [trashKeywordMatch]. */
    fun restoreKeywordMatch(notification: NotificationModel) {
        _trash.update { current -> current.filterNot { it.id == notification.id } }
        viewModelScope.launch {
            val restored = withContext(Dispatchers.IO) { dao.restoreNotification(notification.id) > 0 }
            if (restored) {
                resetHistoryAndLoad()
                refreshLoadedAppHistory(notification.packageName)
            }
            refreshKeywordScan()
        }
    }

    /** A saved message a keyword alert asked to open; shown over History, then cleared. */
    private val _openedFromAlert = MutableStateFlow<NotificationModel?>(null)
    val openedFromAlert: StateFlow<NotificationModel?> = _openedFromAlert.asStateFlow()

    fun openFromAlert(notificationId: Long) {
        viewModelScope.launch {
            val row = withContext(Dispatchers.IO) { dao.findById(notificationId) } ?: return@launch
            _openedFromAlert.value = convertEntityToModel(getApplication(), row)
        }
    }

    fun closeOpenedFromAlert() {
        _openedFromAlert.value = null
    }

    /**
     * The user says [id] was never deleted (a wrong guess, or a chat they just read): it leaves
     * Deleted messages and stands again in its chat.
     */
    fun markNotDeleted(id: Long) {
        viewModelScope.launch(Dispatchers.IO) {
            val row = dao.findById(id) ?: return@launch
            if (dao.clearDeleted(id) == 0) return@launch
            dao.deletePurgedLeftovers()
            Analytics.log(
                Analytics.DELETED_MARKED_WRONG,
                android.os.Bundle().apply { putString(Analytics.PARAM_GUESS, row.deletedGuess.toString()) }
            )
            DeletionLog.log(getApplication()) {
                "User: not deleted → ${DeletionLog.quote(row.message)} " +
                    "(was ${if (row.deletedGuess) "possibly deleted" else "deleted"})"
            }
        }
    }

    /** Removes [ids] from Deleted messages only: History, Trash and Photos keep theirs. */
    fun removeFromDeletedMessages(ids: Set<Long>) {
        viewModelScope.launch(Dispatchers.IO) {
            runCatching {
                ids.chunked(TRASH_BATCH_SIZE).forEach { dao.hideFromDeleted(it) }
                dao.deletePurgedLeftovers()
            }.onFailure(CrashReporter::record)
        }
    }

    val debugPremium: StateFlow<Boolean> =
        userPrefs.debugPremium.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    fun setDebugPremium(enabled: Boolean) {
        viewModelScope.launch { userPrefs.setDebugPremium(enabled) }
    }

    val saveMediaEnabled: StateFlow<Boolean> =
        userPrefs.saveMediaEnabled.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), true)

    fun setSaveMediaEnabled(enabled: Boolean) {
        viewModelScope.launch { userPrefs.setSaveMediaEnabled(enabled) }
    }

    /** Frees saved photos / voice notes whose rows are gone (Trash emptied, retention, ...). */
    private suspend fun sweepSavedMedia() = SavedMedia.sweepOrphans(getApplication(), dao)

    private val _savedMediaWarning = MutableStateFlow<Long?>(null)

    /** Bytes used by saved media once they pass the next warning step; null = no popup. */
    val savedMediaWarning: StateFlow<Long?> = _savedMediaWarning.asStateFlow()

    /** Called when Home shows: one directory listing, so cheap enough on every resume. */
    fun checkSavedMediaStorage() {
        viewModelScope.launch(Dispatchers.IO) {
            runCatching {
                val used = SavedMedia.totalBytes(getApplication())
                val warnAt = userPrefs.mediaWarnAtBytes.first()
                _savedMediaWarning.value = used.takeIf { it >= warnAt }
            }.onFailure(CrashReporter::record)
        }
    }

    /** "Delete photos": frees the space, keeps every message, and re-arms the 500 MB popup. */
    fun deleteSavedMedia(onDone: (freedBytes: Long) -> Unit) {
        _savedMediaWarning.value = null
        viewModelScope.launch(Dispatchers.IO) {
            val freed = runCatching {
                dao.clearAllMedia()
                dao.deletePurgedLeftovers()
                SavedMedia.deleteAll(getApplication()).also {
                    userPrefs.setMediaWarnAtBytes(SavedMedia.WARN_STEP_BYTES)
                }
            }.onFailure(CrashReporter::record).getOrDefault(0L)
            withContext(Dispatchers.Main) { onDone(freed) }
        }
    }

    /** Deletes the photos / voice notes of the rows [ids] (Photos screen); their messages stay. */
    fun deleteMediaFor(ids: Set<Long>, onDone: (freedBytes: Long) -> Unit) {
        viewModelScope.launch(Dispatchers.IO) {
            val freed = runCatching {
                // Chunked: SQLite caps the number of bound arguments in one query.
                ids.chunked(MEDIA_DELETE_CHUNK).sumOf { chunk ->
                    val rows = dao.getMediaForIds(chunk)
                    dao.clearMediaForIds(rows.map { it.id })
                    rows.sumOf { row ->
                        SavedMedia.file(getApplication(), row.mediaPath)
                            ?.let { file -> file.length().takeIf { file.delete() } }
                            ?: 0L
                    }
                }.also { dao.deletePurgedLeftovers() }
            }.onFailure(CrashReporter::record).getOrDefault(0L)
            withContext(Dispatchers.Main) { onDone(freed) }
        }
    }

    /** "Keep saving": no popup again until the next 500 MB. */
    fun keepSavingMedia() {
        val used = _savedMediaWarning.value ?: return
        _savedMediaWarning.value = null
        viewModelScope.launch { userPrefs.setMediaWarnAtBytes(SavedMedia.nextWarnAt(used)) }
    }

    /** The user's hidden-app choices (shown in the Hidden apps screen even without Premium). */
    val hiddenApps: StateFlow<Set<String>> =
        userPrefs.hiddenApps.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptySet())

    /** The stored hidden set, read through (unlike [hiddenApps], never a placeholder). */
    suspend fun currentHiddenApps(): Set<String> = userPrefs.hiddenApps.first()

    /** Apps whose notifications are being saved: the ones that can be hidden. */
    val savedApps: StateFlow<Set<String>> =
        userPrefs.allowedApps.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptySet())

    fun setAppHidden(packageName: String, hidden: Boolean) {
        viewModelScope.launch { userPrefs.setAppHidden(packageName, hidden) }
    }

    val blockWords: StateFlow<Map<String, Set<String>>> =
        userPrefs.allBlockWords.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyMap())

    fun addBlockWord(packageName: String, word: String) {
        viewModelScope.launch { userPrefs.addBlockWord(packageName, word) }
    }

    fun removeBlockWord(packageName: String, word: String) {
        viewModelScope.launch { userPrefs.removeBlockWord(packageName, word) }
    }

    fun clearBlockWords(packageName: String) {
        viewModelScope.launch { userPrefs.clearBlockWords(packageName) }
    }

    private val backupManager by lazy { BackupManager(getApplication()) }

    /** Backup, restore or export in progress (one at a time). */
    private val _isTransferring = MutableStateFlow(false)
    val isTransferring: StateFlow<Boolean> = _isTransferring.asStateFlow()

    /** Runs one backup-manager job, then reports the row count (or the failure) on the main thread. */
    private fun transfer(job: suspend BackupManager.() -> Int, onDone: (Result<Int>) -> Unit) {
        if (_isTransferring.value) return
        _isTransferring.value = true
        viewModelScope.launch {
            val result = runCatching { backupManager.job() }
                .onFailure { if (it !is BackupFormatException) CrashReporter.record(it) }
            _isTransferring.value = false
            onDone(result)
        }
    }

    fun exportCsv(uri: Uri, onDone: (Result<Int>) -> Unit) = transfer({ exportCsv(uri) }, onDone)

    fun exportChatPdf(uri: Uri, conversationKey: String, ownName: String, onDone: (Result<Int>) -> Unit) =
        transfer({ exportChatPdf(uri, conversationKey, ownName) }, onDone)

    fun backup(uri: Uri, onDone: (Result<Int>) -> Unit) = transfer({ backup(uri) }, onDone)

    fun restore(uri: Uri, onDone: (Result<Int>) -> Unit) = transfer({ restore(uri) }) { result ->
        if (result.isSuccess) resetHistoryAndLoad()
        onDone(result)
    }

    private val _showPremiumWelcome = MutableStateFlow(false)
    val showPremiumWelcome: StateFlow<Boolean> = _showPremiumWelcome.asStateFlow()
    private var hasRemoveAdsClick = false
    private var lastPremiumStatus = false

    private val pageSize = 100
    private val conversations = ConversationHistoryController(
        context = application,
        dao = dao,
        scope = viewModelScope,
        pageSize = pageSize
    )
    val conversationList: StateFlow<ConversationListUiState> = conversations.conversationList
    private var endReached = false
    private var hasLoadedInitialHistory = false
    private var lastRetentionDays = SettingState.DEFAULT_HISTORY_RETENTION_DAYS
    private var historyLoadGeneration = 0
    private var latestHistoryCursor: HistoryCursor? = null
    private var historyCursor: HistoryCursor? = null
    private var activeHistoryQuery = HistoryPageQuery()
    /** The app whose chats the chat list shows (see showAppConversations); null before any. */
    private var appConversationQuery: ConversationQuery? = null
    private var historySearchJob: Job? = null

    /** Hidden apps (Premium), sorted so an unchanged set compares equal. */
    @Volatile
    private var hiddenPackages: List<String> = emptyList()

    @Volatile
    private var activeHistoryLoadGeneration: Int? = null
    private var refreshGeneration: Int? = null

    private val _allInstalledApps = MutableStateFlow<List<AppInfo>>(emptyList())
    val allInstalledApps: StateFlow<List<AppInfo>> =
        combine(_allInstalledApps, userPrefs.allowedApps) { apps, allowed ->
            apps.map { it.copy(isAllowed = it.packageName in allowed) }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private var allowedPackagesSet = emptySet<String>()
    private var awaitingGrant = false
    private var launchCounted = false

    data class AppHistoryUiState(
        val notifications: List<NotificationModel> = emptyList(),
        val isRefreshing: Boolean = false,
        val isLoadingMore: Boolean = false,
        val endReached: Boolean = false,
        val searchQuery: String = "",
        val cursorReceivedAt: Long? = null,
        val cursorId: Long? = null,
        val generation: Int = 0
    )

    private val appHistoryStates =
        mutableMapOf<String, MutableStateFlow<AppHistoryUiState>>()
    private val appHistorySearchJobs = mutableMapOf<String, Job>()

    private data class HistoryCursor(val receivedAt: Long, val id: Long)

    private data class HistoryPageQuery(
        val packageName: String? = null,
        val searchQuery: String = "",
        val startInclusive: Long = Long.MIN_VALUE,
        val endExclusive: Long = Long.MAX_VALUE,
        val excludedPackages: List<String> = emptyList(),
        /** See [HistoryFilterState.showArchived]. */
        val showArchived: Boolean = false,
        /** See [HistoryFilterState.timeOfDay]; [TimeOfDayRange.NONE] = any time. */
        val timeStartMinute: Int = TimeOfDayRange.NONE,
        val timeEndMinute: Int = TimeOfDayRange.NONE
    )

    init {
        viewModelScope.launch {
            userPrefs.allTitleFilters.collect { map ->
                _titleFilters.value = map
            }
        }

        viewModelScope.launch {
            userPrefs.allowedApps.collect { allowed ->
                allowedPackagesSet = allowed
            }
        }
        viewModelScope.launch {
            userPrefs.settingFlow.collectLatest { settingState ->
                val retentionChanged = settingState.historyRetentionDays != lastRetentionDays
                lastRetentionDays = settingState.historyRetentionDays
                _settingState.value = settingState
                if (!hasLoadedInitialHistory) {
                    hasLoadedInitialHistory = true
                    // Known before the first page so hidden apps never flash in.
                    hiddenPackages = userPrefs.effectiveHiddenApps.first().sorted()
                    refreshHistory(settingState.historyRetentionDays)
                } else if (retentionChanged) {
                    refreshHistory(settingState.historyRetentionDays)
                }
            }
        }
        viewModelScope.launch {
            dao.observeLatestNotification().collectLatest { latest ->
                if (latest == null) {
                    if (_history.value.isNotEmpty()) {
                        resetHistoryAndLoad()
                    }
                    latestHistoryCursor = null
                    return@collectLatest
                }

                val latestCursor = HistoryCursor(latest.receivedAt, latest.id)
                val previous = latestHistoryCursor
                latestHistoryCursor = latestCursor

                if (previous != null && latestCursor.isNewerThan(previous)) {
                    resetHistoryAndLoad()
                } else if (previous == null && hasLoadedInitialHistory && _history.value.isEmpty()) {
                    resetHistoryAndLoad()
                }
            }
        }
        // A photo / voice note attaches to its message seconds after the text was saved (and
        // "Delete photos" clears them all). Neither adds a newer row, so the loaded History and
        // app lists would keep the old copy; patch just the media fields in place.
        viewModelScope.launch(Dispatchers.IO) {
            dao.observeMediaCount().distinctUntilChanged().drop(1).collectLatest {
                runCatching { patchLoadedMedia() }.onFailure(CrashReporter::record)
            }
        }
        // A sender's edit rewrites a saved row in place, the same way: patch the text.
        viewModelScope.launch(Dispatchers.IO) {
            dao.observeLatestEdit().distinctUntilChanged().drop(1).collectLatest {
                runCatching { patchLoadedEdits() }.onFailure(CrashReporter::record)
            }
        }
        viewModelScope.launch {
            userPrefs.effectiveHiddenApps.collect { hidden ->
                val sorted = hidden.sorted()
                if (sorted == hiddenPackages) return@collect
                hiddenPackages = sorted
                if (hasLoadedInitialHistory) resetHistoryAndLoad()
            }
        }
        viewModelScope.launch {
            // Icons and card colors are ready before History opens, so its cards never change color.
            launch { _appSummaries.collectLatest { apps -> apps.forEach { AppInfoCache.accent(application, it.packageName) } } }
            combine(dao.observeLatestNotificationsByApp(), userPrefs.effectiveHiddenApps) { entities, hidden ->
                entities.filterNot { it.packageName in hidden }
            }.collectLatest { entities ->
                _appSummaries.value = withContext(Dispatchers.IO) {
                    entities.map { convertEntityToModel(getApplication(), it) }
                }
            }
        }
        viewModelScope.launch {
            dao.observeTrash().collectLatest { entities ->
                val trashModels = withContext(Dispatchers.IO) {
                    entities.map { convertEntityToModel(getApplication(), it) }
                }
                _trash.value = trashModels
                removeTrashedNotificationsFromActiveUi(trashModels.mapTo(hashSetOf()) { it.id })
                _isTrashLoading.value = false
            }
        }
        refreshListenerGranted()
    }

    /** Called when user taps "Enable". */
    fun onEnableClick() {
        val granted = NotificationAccessChecker.hasNotificationAccessPermission(getApplication())
        if (granted) {
            viewModelScope.launch {
                enableTrackingAndRouteIfNeeded()
            }
        } else {
            awaitingGrant = true
        }
    }

    /** Call from UI when screen resumes (user could have granted in Settings). */
    fun onResume() {
        val granted = NotificationAccessChecker.hasNotificationAccessPermission(getApplication())
        _hasNotificationAccess.value = granted
        if (granted) {
            if (awaitingGrant) {
                awaitingGrant = false
                viewModelScope.launch {
                    enableTrackingAndRouteIfNeeded()
                }
            }
        } else {
            if (awaitingGrant) {
                awaitingGrant = false
                viewModelScope.launch {
                    _events.emit(HomeUiEvent.ShowPermissionRequiredMessage)
                }
            }
            viewModelScope.launch {
                userPrefs.setToggleTracking(false)
            }
        }
    }

    fun onPermissionSettingsOpened() {
        awaitingGrant = true
    }

    fun setToggleTracking(isSwitchOn: Boolean) {
        viewModelScope.launch {
            userPrefs.setToggleTracking(isSwitchOn)
        }
    }

    fun refreshListenerGranted() = onResume()

    /**
     * Counts one launch per ViewModel lifetime. The ViewModel survives configuration changes,
     * so rotation / theme switches no longer inflate the count that gates the rate-us card.
     */
    fun incrementLaunchCount() {
        if (launchCounted) return
        launchCounted = true
        viewModelScope.launch {
            userPrefs.markFirstOpen(System.currentTimeMillis())
            userPrefs.incrementLaunchCount()
        }
    }

    fun getAllInstalledApps(context: Context) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                AppInfoCache.invalidateMisses()
                val allApps = getInstalledApps(context, allowedPackagesSet)
                _allInstalledApps.value = allApps
            }
        }
    }

    /** Call when user toggles an app in the allow_notify_screen  UI */
    fun addToAllowedApps(packageName: String, add: Boolean) {
        viewModelScope.launch {
            if (add) userPrefs.allowApp(packageName) else userPrefs.blockApp(packageName)
            // No manual refresh needed: allowedApps flow triggers recompute.
        }
    }

    suspend fun setAllowedAppsForPackages(packageNames: List<String>, add: Boolean) {
        withContext(Dispatchers.IO) {
            val updatedAllowedApps = if (add) packageNames.toSet() else emptySet()
            userPrefs.setAllowedApps(updatedAllowedApps)
        }
    }

    fun addTitleFilter(packageName: String, title: String) {
        // Update cache immediately
        _titleFilters.update { current ->
            val updated = current[packageName].orEmpty().plus(title)
            current.toMutableMap().apply { put(packageName, updated) }
        }
        // Persist in DataStore
        viewModelScope.launch {
            userPrefs.addTitleFilter(packageName, title)
        }
    }

    fun removeTitleFilter(packageName: String, title: String) {
        viewModelScope.launch {
            userPrefs.removeTitleFilter(packageName, title)
        }
    }

    fun clearTitleFilters(packageName: String) {
        viewModelScope.launch {
            userPrefs.clearTitleFilters(packageName)
        }
    }

    fun refreshHistory() {
        refreshHistory(lastRetentionDays)
    }

    fun updateHistorySearchQuery(query: String) {
        historySearchJob?.cancel()
        historySearchJob = viewModelScope.launch {
            delay(SEARCH_DEBOUNCE_MS)
            val normalized = normalizeSearchQuery(query)
            if (_historyFilters.value.searchQuery != normalized) {
                _historyFilters.update { it.copy(searchQuery = normalized) }
                resetHistoryAndLoad()
            }
        }
    }

    fun setHistoryAppFilter(packageName: String?) {
        if (_historyFilters.value.packageName == packageName) return
        _historyFilters.update { it.copy(packageName = packageName) }
        resetHistoryAndLoad()
    }

    fun setHistoryDateFilter(
        dateFilter: HistoryDateFilter,
        customStartDate: LocalDate? = null,
        customEndDate: LocalDate? = null
    ): Boolean {
        if (dateFilter == HistoryDateFilter.Custom &&
            (customStartDate == null || customEndDate == null || customStartDate.isAfter(customEndDate))
        ) return false

        val updated = _historyFilters.value.copy(
            dateFilter = dateFilter,
            customStartDate = if (dateFilter == HistoryDateFilter.Custom) customStartDate else null,
            customEndDate = if (dateFilter == HistoryDateFilter.Custom) customEndDate else null
        )
        if (updated == _historyFilters.value) return true
        _historyFilters.value = updated
        resetHistoryAndLoad()
        return true
    }

    /**
     * Premium: show only what arrived in [range] on the phone's clock, on every day the date
     * filter allows; null clears it. Without Premium a window is refused (clearing still works).
     */
    fun setHistoryTimeFilter(range: TimeOfDayRange?): Boolean {
        if (range != null && !isPremium.value) return false
        if (_historyFilters.value.timeOfDay == range) return true
        _historyFilters.update { it.copy(timeOfDay = range) }
        resetHistoryAndLoad()
        if (range != null) Analytics.log(Analytics.HISTORY_TIME_FILTER)
        return true
    }

    fun clearHistoryFilters() {
        val current = _historyFilters.value
        if (!current.hasActiveFilters) return
        _historyFilters.value = current.copy(
            packageName = null,
            dateFilter = HistoryDateFilter.AllTime,
            customStartDate = null,
            customEndDate = null,
            timeOfDay = null
        )
        resetHistoryAndLoad()
    }

    /** The Archived chip: swaps the History list for archived messages; filters stay as they are. */
    fun setHistoryShowArchived(showArchived: Boolean) {
        if (_historyFilters.value.showArchived == showArchived) return
        _historyFilters.update { it.copy(showArchived = showArchived) }
        resetHistoryAndLoad()
        if (showArchived) Analytics.log(Analytics.HISTORY_ARCHIVED_OPEN)
    }

    /**
     * Mark one message Important (a star) or take the star off. It stays in the main History list;
     * the Important view lists only starred messages. The database follows.
     */
    fun setArchived(notification: NotificationModel, archived: Boolean) {
        val id = notification.id
        fun List<NotificationModel>.withArchived() = map { if (it.id == id) it.copy(isArchived = archived) else it }
        // The main list keeps the message and shows its star; the Important view drops an unstarred one.
        _pinnedHistory.update { it.withArchived() }
        _history.update { current ->
            if (activeHistoryQuery.showArchived && !archived) current.filterNot { it.id == id }
            else current.withArchived()
        }
        appHistoryStates.values.forEach { state ->
            state.update { it.copy(notifications = it.notifications.withArchived()) }
        }
        conversations.updateMessage(id) { it.copy(isArchived = archived) }
        Analytics.log(
            if (archived) Analytics.NOTIFICATION_ARCHIVED else Analytics.NOTIFICATION_UNARCHIVED
        )
        viewModelScope.launch(Dispatchers.IO) {
            runCatching { dao.setArchived(id, archived) }.onFailure(CrashReporter::record)
        }
    }

    private fun refreshHistory(retentionDays: Int) {
        val sanitizedDays = retentionDays.coerceAtLeast(0)
        _isHistoryRefreshing.value = true
        viewModelScope.launch(Dispatchers.IO) {
            val now = System.currentTimeMillis()
            runCatching {
                dao.deleteTrashedBefore(
                    now - TimeUnit.DAYS.toMillis(SettingState.TRASH_RETENTION_DAYS.toLong())
                )
            }.onFailure(CrashReporter::record)
            val deletedCount = if (sanitizedDays > 0) {
                val threshold = now - TimeUnit.DAYS.toMillis(sanitizedDays.toLong())
                dao.deleteActiveNotificationsOlderThan(threshold)
            } else 0
            sweepSavedMedia()
            withContext(Dispatchers.Main) {
                resetHistoryAndLoad()
                if (deletedCount > 0) refreshAllLoadedAppHistories()
            }
        }
    }

    private fun resetHistoryAndLoad() {
        historyLoadGeneration++
        refreshGeneration = historyLoadGeneration
        activeHistoryLoadGeneration = null
        historyCursor = null
        endReached = false
        activeHistoryQuery = _historyFilters.value.toPageQuery()
        conversations.setQuery(appConversationQuery ?: activeHistoryQuery.toConversationQuery())
        _history.value = emptyList()
        _historyLoadState.value = HistoryLoadState()
        _isHistoryRefreshing.value = true
        loadMoreHistory()
        loadPinnedHistory(activeHistoryQuery, historyLoadGeneration)
    }

    /** Pinned rows sit above the paged list and follow the same app, date and search filters. */
    private fun loadPinnedHistory(query: HistoryPageQuery, generation: Int) {
        if (query.showArchived) {
            _pinnedHistory.value = emptyList()
            return
        }
        viewModelScope.launch(Dispatchers.IO) {
            val models = runCatching {
                dao.getHistoryPage(
                    packageName = query.packageName,
                    excludedPackages = query.excludedPackages,
                    searchQuery = query.searchQuery,
                    startInclusive = query.startInclusive,
                    endExclusive = query.endExclusive,
                    cursorReceivedAt = null,
                    cursorId = null,
                    limit = MAX_LOADED_PINNED,
                    archived = null,
                    pinned = true,
                    timeStartMinute = query.timeStartMinute,
                    timeEndMinute = query.timeEndMinute
                ).map { convertEntityToModel(getApplication(), it) }
            }.onFailure(CrashReporter::record).getOrDefault(emptyList())
            if (generation == historyLoadGeneration) _pinnedHistory.value = models
        }
    }

    /**
     * Pin or unpin one message. It moves between the Pinned section and the list below at once;
     * an unpinned message older than what is loaded comes back with paging.
     */
    fun setPinned(notification: NotificationModel, pinned: Boolean) {
        val id = notification.id
        val updated = notification.copy(isPinned = pinned)
        if (pinned) {
            _history.update { current -> current.filterNot { it.id == id } }
            _pinnedHistory.update { current ->
                (current.filterNot { it.id == id } + updated).sortedWith(newestFirst)
            }
        } else {
            _pinnedHistory.update { current -> current.filterNot { it.id == id } }
            _history.update { current ->
                val oldestLoaded = current.lastOrNull()
                val belongsInLoaded = endReached || oldestLoaded == null ||
                    newestFirst.compare(updated, oldestLoaded) <= 0
                if (belongsInLoaded) (current.filterNot { it.id == id } + updated).sortedWith(newestFirst)
                else current
            }
        }
        fun List<NotificationModel>.withPinned() = map { if (it.id == id) it.copy(isPinned = pinned) else it }
        appHistoryStates.values.forEach { state ->
            state.update { it.copy(notifications = it.notifications.withPinned()) }
        }
        conversations.updateMessage(id) { it.copy(isPinned = pinned) }
        Analytics.log(if (pinned) Analytics.NOTIFICATION_PINNED else Analytics.NOTIFICATION_UNPINNED)
        viewModelScope.launch(Dispatchers.IO) {
            runCatching { dao.setPinned(id, pinned) }.onFailure(CrashReporter::record)
        }
    }

    private val newestFirst: Comparator<NotificationModel> =
        compareByDescending<NotificationModel> { it.receivedAtEpoch }.thenByDescending { it.id }

    fun loadMoreHistory() {
        if (endReached || _historyLoadState.value.isLoadingMore) return
        val generation = historyLoadGeneration
        if (activeHistoryLoadGeneration == generation) return
        activeHistoryLoadGeneration = generation
        _historyLoadState.value = _historyLoadState.value.copy(isLoadingMore = true)
        val cursor = historyCursor
        val query = activeHistoryQuery
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val entities = dao.getHistoryPage(
                    packageName = query.packageName,
                    excludedPackages = query.excludedPackages,
                    searchQuery = query.searchQuery,
                    startInclusive = query.startInclusive,
                    endExclusive = query.endExclusive,
                    cursorReceivedAt = cursor?.receivedAt,
                    cursorId = cursor?.id,
                    limit = pageSize,
                    // Important view: starred only. Main list: everything, starred rows included.
                    archived = if (query.showArchived) true else null,
                    // Pinned rows have their own section above the main list.
                    pinned = if (query.showArchived) null else false,
                    timeStartMinute = query.timeStartMinute,
                    timeEndMinute = query.timeEndMinute
                )
                val models = entities.map { convertEntityToModel(getApplication(), it) }
                if (generation != historyLoadGeneration) {
                    return@launch
                }
                entities.lastOrNull()?.let {
                    historyCursor = HistoryCursor(it.receivedAt, it.id)
                }
                if (models.isNotEmpty()) {
                    _history.update { current ->
                        val existingIds = current.asSequence().map { it.id }.toHashSet()
                        current + models.filterNot { it.id in existingIds }
                    }
                }
                val capped = _history.value.size >= MAX_LOADED_HISTORY
                if (models.size < pageSize || capped) {
                    endReached = true
                    _historyLoadState.update { it.copy(endReached = true, isCapped = capped) }
                }
            } finally {
                if (activeHistoryLoadGeneration == generation) {
                    activeHistoryLoadGeneration = null
                    if (refreshGeneration == generation) {
                        refreshGeneration = null
                        _isHistoryRefreshing.value = false
                    }
                    _historyLoadState.update { it.copy(isLoadingMore = false) }
                }
            }
        }
    }

    fun updateHistoryRetentionDays(days: Int) {
        val sanitizedDays = days.coerceAtLeast(0)
        if (sanitizedDays == lastRetentionDays) return
        viewModelScope.launch {
            userPrefs.updateHistoryRetentionDays(sanitizedDays)
        }
    }

    private fun getAppHistoryState(packageName: String): MutableStateFlow<AppHistoryUiState> {
        return appHistoryStates.getOrPut(packageName) { MutableStateFlow(AppHistoryUiState()) }
    }

    fun appHistoryState(packageName: String): StateFlow<AppHistoryUiState> =
        getAppHistoryState(packageName).asStateFlow()

    fun ensureAppHistoryLoaded(packageName: String) {
        val state = getAppHistoryState(packageName).value
        if (state.notifications.isEmpty() && !state.isLoadingMore && !state.isRefreshing) {
            refreshAppHistory(packageName)
        }
    }

    fun refreshAppHistory(packageName: String) {
        val stateFlow = getAppHistoryState(packageName)
        resetAppHistory(packageName, stateFlow.value.searchQuery)
    }

    /** Called when AppHistoryScreen leaves composition; the state is rebuilt on next visit. */
    fun releaseAppHistory(packageName: String) {
        appHistorySearchJobs.remove(packageName)?.cancel()
        appHistoryStates.remove(packageName)
    }

    fun releaseConversationDetail(conversationKey: String) =
        conversations.releaseDetail(conversationKey)

    fun updateAppHistorySearchQuery(packageName: String, query: String) {
        appHistorySearchJobs.remove(packageName)?.cancel()
        appHistorySearchJobs[packageName] = viewModelScope.launch {
            delay(SEARCH_DEBOUNCE_MS)
            val normalized = normalizeSearchQuery(query)
            if (getAppHistoryState(packageName).value.searchQuery != normalized) {
                resetAppHistory(packageName, normalized)
            }
        }
    }

    private fun resetAppHistory(packageName: String, searchQuery: String) {
        val stateFlow = getAppHistoryState(packageName)
        val nextGeneration = stateFlow.value.generation + 1
        stateFlow.value = AppHistoryUiState(
            notifications = emptyList(),
            isRefreshing = true,
            isLoadingMore = false,
            endReached = false,
            searchQuery = searchQuery,
            generation = nextGeneration
        )
        loadMoreAppHistory(packageName, nextGeneration)
    }

    fun loadMoreAppHistory(packageName: String, generationOverride: Int? = null) {
        val stateFlow = getAppHistoryState(packageName)
        val current = stateFlow.value
        if (current.endReached || current.isLoadingMore) return
        val generation = generationOverride ?: current.generation
        stateFlow.value = current.copy(isLoadingMore = true)
        viewModelScope.launch(Dispatchers.IO) {
            val entities = dao.getHistoryPage(
                packageName = packageName,
                excludedPackages = emptyList(),
                searchQuery = current.searchQuery,
                startInclusive = Long.MIN_VALUE,
                endExclusive = Long.MAX_VALUE,
                cursorReceivedAt = current.cursorReceivedAt,
                cursorId = current.cursorId,
                limit = pageSize,
                // An app's own screen lists everything, archived included.
                archived = null,
            )
            val models = entities.map { convertEntityToModel(getApplication(), it) }
            withContext(Dispatchers.Main) {
                val latest = stateFlow.value
                if (latest.generation != generation) {
                    return@withContext
                }
                val existingIds = latest.notifications.asSequence().map { it.id }.toHashSet()
                val updatedNotifications =
                    latest.notifications + models.filterNot { it.id in existingIds }
                val reachedEnd = models.size < pageSize
                val nextCursor = entities.lastOrNull()
                stateFlow.value = latest.copy(
                    notifications = updatedNotifications,
                    endReached = reachedEnd,
                    isLoadingMore = false,
                    isRefreshing = false,
                    cursorReceivedAt = nextCursor?.receivedAt ?: latest.cursorReceivedAt,
                    cursorId = nextCursor?.id ?: latest.cursorId
                )
            }
        }
    }

    fun moveNotificationToTrash(notification: NotificationModel) {
        removeNotificationFromUi(notification.id)
        viewModelScope.launch(Dispatchers.IO) {
            dao.moveNotificationToTrash(
                notificationId = notification.id,
                trashedAt = System.currentTimeMillis()
            )
        }
    }

    /** Ids of every active notification of [packageNames], also those no list has loaded yet. */
    suspend fun activeNotificationIds(packageNames: Set<String>): Set<Long> =
        orFallback(emptySet()) {
            packageNames.chunked(TRASH_BATCH_SIZE).flatMapTo(HashSet()) { dao.activeIdsForPackages(it) }
        }

    /** Moves every saved message of these chats to Trash. */
    fun clearConversations(conversationKeys: Set<String>) {
        viewModelScope.launch {
            moveNotificationsToTrash(conversationKeys.flatMapTo(HashSet()) { dao.activeIdsForConversation(it) })
        }
    }

    /** Ids of every active message of one chat, also those not loaded on screen yet. */
    suspend fun conversationMessageIds(conversationKey: String): Set<Long> =
        orFallback(emptySet()) { dao.activeIdsForConversation(conversationKey).toSet() }

    /** Every chat of [packageName], also those not loaded in the list yet. */
    suspend fun conversationKeys(packageName: String): Set<String> =
        orFallback(emptySet()) { dao.conversationKeys(packageName).toSet() }

    fun moveNotificationsToTrash(notificationIds: Set<Long>) {
        if (notificationIds.isEmpty()) return
        removeTrashedNotificationsFromActiveUi(notificationIds)
        viewModelScope.launch(Dispatchers.IO) {
            val trashedAt = System.currentTimeMillis()
            notificationIds.chunked(TRASH_BATCH_SIZE).forEach { batch ->
                dao.moveNotificationsToTrash(batch, trashedAt)
            }
        }
    }

    fun restoreNotification(notification: NotificationModel) {
        _trash.update { current -> current.filterNot { it.id == notification.id } }
        viewModelScope.launch(Dispatchers.IO) {
            if (dao.restoreNotification(notification.id) > 0) {
                withContext(Dispatchers.Main) {
                    resetHistoryAndLoad()
                    refreshLoadedAppHistory(notification.packageName)
                }
            }
        }
    }

    fun permanentlyDeleteNotification(notification: NotificationModel) {
        _trash.update { current -> current.filterNot { it.id == notification.id } }
        viewModelScope.launch(Dispatchers.IO) {
            dao.permanentlyDeleteNotification(notification.id)
            // This one row's file can go right away, unless Photos still lists it.
            if (dao.findById(notification.id) == null) {
                SavedMedia.delete(getApplication(), notification.mediaPath)
            }
        }
    }

    fun restoreAllNotifications() {
        _trash.value = emptyList()
        viewModelScope.launch(Dispatchers.IO) {
            if (dao.restoreAllNotifications() > 0) {
                withContext(Dispatchers.Main) {
                    resetHistoryAndLoad()
                    refreshAllLoadedAppHistories()
                }
            }
        }
    }

    fun emptyTrash() {
        _trash.value = emptyList()
        viewModelScope.launch(Dispatchers.IO) {
            dao.emptyTrash()
            sweepSavedMedia()
        }
    }

    fun loadMoreConversations() = conversations.loadMoreConversations()

    /**
     * The chat list belongs to one app's screen (History → Apps → an app → Chats): it lists only
     * [packageName]'s chats matching [searchQuery], whatever History's own filters are.
     */
    fun showAppConversations(packageName: String, searchQuery: String = "") {
        val query = ConversationQuery(packageName = packageName, searchQuery = searchQuery)
        appConversationQuery = query
        conversations.setQuery(query)
    }

    fun conversationDetailState(conversationKey: String): StateFlow<ConversationDetailUiState> =
        conversations.conversationDetail(conversationKey)

    suspend fun searchConversation(conversationKey: String, query: String): List<NotificationModel> =
        orFallback(emptyList()) { conversations.searchMessages(conversationKey, query) }

    fun loadOlderConversationMessages(conversationKey: String) =
        conversations.loadOlderMessages(conversationKey)

    /** Loaded eagerly so it is known long before anyone can tap Reply. */
    val replyNoticeShown: StateFlow<Boolean> =
        userPrefs.replyNoticeShown.stateIn(viewModelScope, SharingStarted.Eagerly, false)

    /** Starts true so the hint never flashes before the real value loads. */
    val keywordTapHintDone: StateFlow<Boolean> =
        userPrefs.keywordTapHintDone.stateIn(viewModelScope, SharingStarted.Eagerly, true)

    fun markKeywordTapHintDone() {
        viewModelScope.launch { userPrefs.markKeywordTapHintDone() }
    }

    /** Ready-made keyword chips the user closed with ✕ (positions in keyword_suggestions). */
    val dismissedKeywordSuggestions: StateFlow<Set<Int>> =
        userPrefs.dismissedKeywordSuggestions.stateIn(viewModelScope, SharingStarted.Eagerly, emptySet())

    fun dismissKeywordSuggestion(index: Int) {
        viewModelScope.launch { userPrefs.dismissKeywordSuggestion(index) }
    }

    fun markReplyNoticeShown() {
        viewModelScope.launch { userPrefs.markReplyNoticeShown() }
    }

    private val noteDao = AppDatabase.getInstance(application).noteDao()

    /** Sticky notes, newest first; null until loaded. */
    val notes: StateFlow<List<NoteEntity>?> =
        noteDao.observeAll().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** The note open in the editor; id 0 for one not saved yet. */
    private val _openNote = MutableStateFlow<NoteEntity?>(null)
    val openNote: StateFlow<NoteEntity?> = _openNote.asStateFlow()

    /** The note just deleted, while it can be brought back. */
    private val _deletedNote = MutableStateFlow<NoteEntity?>(null)
    val deletedNote: StateFlow<NoteEntity?> = _deletedNote.asStateFlow()

    /** True right after the user's very first note was saved: the wall opens to show it. */
    private val _showFirstNote = MutableStateFlow(false)
    val showFirstNote: StateFlow<Boolean> = _showFirstNote.asStateFlow()

    fun firstNoteShown() {
        _showFirstNote.value = false
    }

    /** True when a free user asked for a note past [FREE_NOTE_LIMIT]: the Premium sheet opens. */
    private val _noteLimitHit = MutableStateFlow(false)
    val noteLimitHit: StateFlow<Boolean> = _noteLimitHit.asStateFlow()

    fun noteLimitShown() {
        _noteLimitHit.value = false
    }

    fun startNote(text: String, author: String) {
        viewModelScope.launch {
            // Notes made before stay readable and editable; only new ones need Premium.
            if (!userPrefs.isPremium.first() && noteDao.count() >= FREE_NOTE_LIMIT) {
                _noteLimitHit.value = true
                return@launch
            }
            _openNote.value = NoteEntity(
                text = text.take(MAX_NOTE_LENGTH),
                author = author,
                style = NoteStyle.YELLOW.name,
                handwriting = true,
                createdAt = System.currentTimeMillis()
            )
        }
    }

    fun editNote(note: NoteEntity) {
        _openNote.value = note
    }

    fun closeNote() {
        _openNote.value = null
    }

    fun saveNote(note: NoteEntity) {
        _openNote.value = null
        viewModelScope.launch {
            noteDao.save(note)
            if (note.id != 0L) return@launch
            Toast.makeText(getApplication(), R.string.note_saved, Toast.LENGTH_SHORT).show()
            val prefs = getApplication<Application>()
                .getSharedPreferences("notes", android.content.Context.MODE_PRIVATE)
            if (!prefs.getBoolean("first_note_made", false)) {
                prefs.edit().putBoolean("first_note_made", true).apply()
                _showFirstNote.value = true
            }
        }
    }

    fun deleteNote(note: NoteEntity) {
        _openNote.value = null
        viewModelScope.launch {
            noteDao.delete(note)
            _deletedNote.value = note
        }
    }

    /** The Undo time of [note] is over; [restore] puts it back as it was. */
    fun finishNoteDelete(note: NoteEntity, restore: Boolean) {
        _deletedNote.compareAndSet(note, null)
        if (restore) viewModelScope.launch { noteDao.save(note) }
    }

    /** The live reply action for [conversationKey]; null once its notification is gone. */
    fun conversationReplyTarget(conversationKey: String): Flow<ReplyTarget?> =
        ReplyTargetStore.observe(conversationKey)

    /** The user's own quick replies; null means the ready-made ones (quick_replies). */
    val quickReplies: StateFlow<List<String>?> =
        userPrefs.quickReplies.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    fun setQuickReplies(replies: List<String>) {
        viewModelScope.launch { userPrefs.setQuickReplies(replies) }
    }

    /** Null until loaded, so the screen never flashes "off" first. */
    val autoReply: StateFlow<AutoReplySettings?> =
        userPrefs.autoReply.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    fun setAutoReplyEnabled(enabled: Boolean) {
        viewModelScope.launch { userPrefs.setAutoReplyEnabled(enabled) }
    }

    fun setAutoReplyMessage(message: String) {
        viewModelScope.launch { userPrefs.setAutoReplyMessage(message) }
    }

    fun setAutoReplyWhen(answerWhen: AutoReplyWhen) {
        viewModelScope.launch { userPrefs.setAutoReplyWhen(answerWhen) }
    }

    fun setAutoReplyHours(hours: TimeOfDayRange) {
        viewModelScope.launch { userPrefs.setAutoReplyHours(hours) }
    }

    fun setAutoReplyRepeat(repeat: AutoReplyRepeat) {
        viewModelScope.launch { userPrefs.setAutoReplyRepeat(repeat) }
    }

    fun toggleAutoReplyChosen(conversationKey: String, name: String) {
        viewModelScope.launch { userPrefs.toggleAutoReplyChosen(conversationKey, name) }
    }

    /** Wallpaper and bubble color of the chats; null until loaded. */
    val chatLooks: StateFlow<ChatLooks?> =
        userPrefs.chatLooks.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    /** Sets the look of all chats, or with [ownChat] of that chat only (null: like the others again). */
    fun setChatLook(look: ChatLook?, ownChat: String?) {
        viewModelScope.launch { saveChatLook(look, ownChat) }
    }

    /** Makes [photo] the wallpaper; [onFailed] runs when it can't be read. */
    fun setChatPhoto(photo: Uri, look: ChatLook, ownChat: String?, onFailed: () -> Unit) {
        viewModelScope.launch {
            val file = WallpaperPhotos.save(getApplication(), photo)
            if (file == null) onFailed() else saveChatLook(look.copy(wallpaper = ChatLook.PHOTO_PREFIX + file), ownChat)
        }
    }

    private suspend fun saveChatLook(look: ChatLook?, ownChat: String?) {
        if (ownChat != null) userPrefs.setOwnChatLook(ownChat, look) else userPrefs.setChatLook(look ?: ChatLook.DEFAULT)
        WallpaperPhotos.deleteAllBut(getApplication(), userPrefs.chatLooks.first().photoFiles())
    }

    /** Turns the auto reply on or off for one chat; [onDone] gets whether auto reply itself is on. */
    fun setAutoReplyFor(conversationKey: String, name: String, chosen: Boolean, onDone: (Boolean) -> Unit) {
        viewModelScope.launch { onDone(userPrefs.setAutoReplyFor(conversationKey, name, chosen)) }
    }

    /** Auto reply answers one-to-one WhatsApp chats only. */
    suspend fun canAutoReply(conversationKey: String): Boolean =
        conversationKey.substringBefore('|') in AutoReply.ANSWERED_PACKAGES &&
            autoReplyPeople().any { it.first == conversationKey }

    /**
     * Who can be chosen for the auto reply, as conversationKey to name: those already chosen
     * (also when their messages are gone from History), then everyone who wrote, latest first.
     */
    suspend fun autoReplyPeople(): List<Pair<String, String>> = orFallback(emptyList()) {
        val hidden = currentHiddenApps()
        val chosen = userPrefs.autoReply.first().chosen
            .filterKeys { it.substringBefore('|') !in hidden }.toList().sortedBy { it.second.lowercase() }
        val wrote = dao.oneToOneChats(AutoReply.ANSWERED_PACKAGES - hidden)
            .map { it.conversationKey to it.conversationName }
        (chosen + wrote).distinctBy { it.first }
    }

    /** Packages whose notifications are being saved; null until loaded. */
    val allowedApps: StateFlow<Set<String>?> =
        userPrefs.allowedApps.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    private val _pendingReplies = MutableStateFlow<Map<String, PendingReply>>(emptyMap())
    /** Replies still waiting out their Undo time, by conversationKey. */
    val pendingReplies: StateFlow<Map<String, PendingReply>> = _pendingReplies.asStateFlow()
    private val pendingReplyJobs = mutableMapOf<String, Job>()

    /**
     * Sends [reply] after a short Undo time, also when the user leaves the chat or the app
     * meanwhile. A chat takes one waiting reply at a time. [onFailed] runs if it couldn't be sent.
     */
    fun queueConversationReply(conversationKey: String, reply: PendingReply, onFailed: () -> Unit) {
        if (reply.text.isBlank() || conversationKey in _pendingReplies.value) return
        _pendingReplies.update { it + (conversationKey to reply) }
        pendingReplyJobs[conversationKey] = replyScope.launch {
            delay(REPLY_UNDO_MS)
            pendingReplyJobs.remove(conversationKey)
            _pendingReplies.update { it - conversationKey }
            sendConversationReply(conversationKey, reply.text) { sent ->
                if (sent) {
                    reply.remindId?.let(::remindInAnHour)
                } else {
                    Toast.makeText(getApplication(), R.string.conversation_reply_failed, Toast.LENGTH_LONG).show()
                    onFailed()
                }
            }
        }
    }

    /** Takes back the waiting reply of [conversationKey]; null when it is already on its way. */
    fun undoConversationReply(conversationKey: String): PendingReply? {
        val reply = _pendingReplies.value[conversationKey] ?: return null
        pendingReplyJobs.remove(conversationKey)?.cancel()
        _pendingReplies.update { it - conversationKey }
        return reply
    }

    private fun remindInAnHour(notificationId: Long) {
        val app = getApplication<Application>()
        val at = System.currentTimeMillis() + DateUtils.HOUR_IN_MILLIS
        NotificationReminders.set(app, notificationId, at)
        // The reminder is a notification: say so when this app may not post any.
        val message = if (areAlertsEnabled(app)) {
            app.getString(R.string.notif_reminder_set_for, formatReminderTime(app, at))
        } else {
            app.getString(R.string.alerts_blocked)
        }
        Toast.makeText(app, message, Toast.LENGTH_LONG).show()
    }

    private fun sendConversationReply(conversationKey: String, text: String, onResult: (Boolean) -> Unit) {
        replyScope.launch(Dispatchers.IO) {
            val sent = ReplySender.send(getApplication(), conversationKey, text)
            withContext(Dispatchers.Main) { onResult(sent) }
        }
    }

    private fun refreshLoadedAppHistory(packageName: String) {
        val state = appHistoryStates[packageName]?.value ?: return
        resetAppHistory(packageName, state.searchQuery)
    }

    private fun refreshAllLoadedAppHistories() {
        appHistoryStates.toMap().forEach { (packageName, stateFlow) ->
            resetAppHistory(packageName, stateFlow.value.searchQuery)
        }
    }

    private fun removeNotificationFromUi(notificationId: Long) {
        _history.update { current -> current.filterNot { it.id == notificationId } }
        _pinnedHistory.update { current -> current.filterNot { it.id == notificationId } }
        _appSummaries.update { current -> current.filterNot { it.id == notificationId } }
        conversations.removeNotifications(setOf(notificationId))
        appHistoryStates.values.forEach { stateFlow ->
            stateFlow.update { current ->
                current.copy(
                    notifications = current.notifications.filterNot { it.id == notificationId }
                )
            }
        }
    }

    /** Brings the media fields of every loaded list up to date with the database. */
    private suspend fun patchLoadedMedia() {
        val loadedIds = buildSet {
            _history.value.forEach { add(it.id) }
            _pinnedHistory.value.forEach { add(it.id) }
            appHistoryStates.values.forEach { state -> state.value.notifications.forEach { add(it.id) } }
        }
        if (loadedIds.isEmpty()) return
        val media = loadedIds.chunked(MEDIA_PATCH_BATCH_SIZE)
            .flatMap { dao.getMediaForIds(it) }
            .associateBy { it.id }
        fun NotificationModel.withMedia(): NotificationModel {
            val row = media[id]
            return if (row?.mediaPath == mediaPath && row?.mediaType == mediaType) this
            else copy(mediaPath = row?.mediaPath, mediaType = row?.mediaType)
        }
        _history.update { list -> list.map { it.withMedia() } }
        _pinnedHistory.update { list -> list.map { it.withMedia() } }
        appHistoryStates.values.forEach { state ->
            state.update { it.copy(notifications = it.notifications.map { n -> n.withMedia() }) }
        }
    }

    /** Brings the text of edited messages in every loaded list up to date with the database. */
    private suspend fun patchLoadedEdits() {
        val loadedIds = buildSet {
            _history.value.forEach { add(it.id) }
            _pinnedHistory.value.forEach { add(it.id) }
            appHistoryStates.values.forEach { state -> state.value.notifications.forEach { add(it.id) } }
        }
        if (loadedIds.isEmpty()) return
        val edits = loadedIds.chunked(MEDIA_PATCH_BATCH_SIZE)
            .flatMap { dao.getEditsForIds(it) }
            .associateBy { it.id }
        if (edits.isEmpty()) return
        fun NotificationModel.withEdit(): NotificationModel {
            val row = edits[id] ?: return this
            return if (row.editedAt == editedAtEpoch && row.message == text) this
            else copy(text = row.message, originalText = row.originalMessage, editedAtEpoch = row.editedAt)
        }
        _history.update { list -> list.map { it.withEdit() } }
        _pinnedHistory.update { list -> list.map { it.withEdit() } }
        appHistoryStates.values.forEach { state ->
            state.update { it.copy(notifications = it.notifications.map { n -> n.withEdit() }) }
        }
    }

    private fun removeTrashedNotificationsFromActiveUi(trashedIds: Set<Long>) {
        if (trashedIds.isEmpty()) return
        _history.update { current -> current.filterNot { it.id in trashedIds } }
        _pinnedHistory.update { current -> current.filterNot { it.id in trashedIds } }
        _appSummaries.update { current -> current.filterNot { it.id in trashedIds } }
        conversations.removeNotifications(trashedIds)
        appHistoryStates.values.forEach { stateFlow ->
            stateFlow.update { current ->
                current.copy(notifications = current.notifications.filterNot { it.id in trashedIds })
            }
        }
    }

    fun hideRateUsCard() {
        viewModelScope.launch {
            userPrefs.hideRateUsCard()
        }
    }

    fun resetLaunchCount() {
        viewModelScope.launch {
            userPrefs.updateLaunchCount(0)
        }
    }

    fun setPremiumPurchased(isPremium: Boolean) {
        viewModelScope.launch {
            userPrefs.setPremium(isPremium)
        }
        // A purchase is reported twice (granted, then acknowledged): the second must not hide the welcome.
        if (isPremium && !lastPremiumStatus && hasRemoveAdsClick) _showPremiumWelcome.value = true
        if (isPremium) {
            hasRemoveAdsClick = false
        }
        lastPremiumStatus = isPremium
    }

    fun dismissPremiumWelcome() {
        _showPremiumWelcome.value = false
    }

    fun onRemoveAdsClicked() {
        hasRemoveAdsClick = true
    }

    private fun HistoryFilterState.toPageQuery(): HistoryPageQuery {
        val bounds = toDateBounds()
        return HistoryPageQuery(
            packageName = packageName,
            searchQuery = searchQuery,
            startInclusive = bounds.startInclusive,
            endExclusive = bounds.endExclusive,
            excludedPackages = hiddenPackages,
            showArchived = showArchived,
            timeStartMinute = timeOfDay?.startMinute ?: TimeOfDayRange.NONE,
            timeEndMinute = timeOfDay?.endMinute ?: TimeOfDayRange.NONE
        )
    }

    private fun HistoryPageQuery.toConversationQuery() = ConversationQuery(
        packageName = packageName,
        searchQuery = searchQuery,
        startInclusive = startInclusive,
        endExclusive = endExclusive,
        excludedPackages = excludedPackages,
        timeStartMinute = timeStartMinute,
        timeEndMinute = timeEndMinute
    )

    private fun HistoryCursor.isNewerThan(other: HistoryCursor): Boolean =
        receivedAt > other.receivedAt || (receivedAt == other.receivedAt && id > other.id)

    private suspend fun enableTrackingAndRouteIfNeeded() {
        userPrefs.setToggleTracking(true)
        if (userPrefs.allowedApps.first().isEmpty()) {
            _events.emit(HomeUiEvent.NavigateToSelectApps)
        }
    }

    private companion object {
        /** Outlives the screen, so closing the app never drops a reply the user already sent. */
        val replyScope = crashSafeScope()
        /** How long a reply can be taken back before it goes out. */
        const val REPLY_UNDO_MS = 3_000L
        const val SEARCH_DEBOUNCE_MS = 300L
        const val DAY_MS = 24 * 60 * 60 * 1000L
        /** Keyword matches and counts look this far back, over at most this many rows. */
        const val KEYWORD_SCAN_DAYS = 30
        const val KEYWORD_SCAN_LIMIT = 5_000
        /** Rows per query when deleting chosen media (SQLite's bound-argument limit is 999). */
        const val MEDIA_DELETE_CHUNK = 500
        /** How long a cold start trusts the persisted "connected" flag before the live state. */
        const val LISTENER_STARTUP_GRACE_MS = 5_000L
        /** Upper bound on rows held in memory for the flat history list (30 pages of 100). */
        const val MAX_LOADED_HISTORY = 3_000
        /** Pins are few by nature; this only bounds one query. */
        const val MAX_LOADED_PINNED = 200

        /** Stays well under SQLite's 999 bound-variable limit. */
        const val TRASH_BATCH_SIZE = 500
        const val MEDIA_PATCH_BATCH_SIZE = 500

        /** Messengers most users want saved; pre-selected during onboarding when installed. */
        val COMMON_MESSAGING_APPS = listOf(
            "com.whatsapp",
            "com.whatsapp.w4b",
            "org.telegram.messenger",
            "com.facebook.orca",
            "com.instagram.android",
            "org.thoughtcrime.securesms",
            "com.google.android.apps.messaging",
            "com.samsung.android.messaging",
            "com.snapchat.android",
            "com.discord",
            "com.viber.voip"
        )
        val SEARCH_WHITESPACE = Regex("\\s+")

        fun normalizeSearchQuery(query: String): String =
            query.trim().replace(SEARCH_WHITESPACE, " ")
    }
}

/**
 * What Home shows as "capturing". The live binding wins; the persisted flag only counts during
 * the startup grace. Afterwards a flag that still says connected while the live state says not is
 * a listener the system killed without a callback, and showing "Recording" there hid it.
 */
internal fun displayListenerConnected(
    persisted: Boolean,
    live: Boolean,
    startupGraceOver: Boolean
): Boolean = live || (persisted && !startupGraceOver)
