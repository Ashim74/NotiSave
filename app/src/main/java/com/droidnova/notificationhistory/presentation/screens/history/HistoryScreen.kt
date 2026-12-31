package com.droidnova.notificationhistory.presentation.screens.history

import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material.icons.filled.Star
import androidx.annotation.StringRes
import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.text.format.DateFormat
import android.os.Bundle
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.outlined.Archive
import androidx.compose.material.icons.outlined.Apps
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import androidx.compose.material.icons.outlined.DateRange
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Event
import androidx.compose.material.icons.outlined.Forum
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.border
import androidx.compose.material3.HorizontalDivider
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.ui.text.font.FontWeight
import com.droidnova.notificationhistory.presentation.components.AnimatedText
import com.droidnova.notificationhistory.presentation.components.ChoicePill
import com.droidnova.notificationhistory.presentation.components.HeaderButton
import com.droidnova.notificationhistory.presentation.components.IconBadge
import com.droidnova.notificationhistory.presentation.components.appearIn
import com.droidnova.notificationhistory.presentation.components.tileColor
import com.droidnova.notificationhistory.presentation.components.tintedCardColor
import com.droidnova.notificationhistory.presentation.ui.theme.AccentColors
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.droidnova.notificationhistory.MainViewModel
import com.droidnova.notificationhistory.ads.NativeAdCard
import com.droidnova.notificationhistory.ads.NativeAdSlots
import com.droidnova.notificationhistory.ads.rememberNativeAds
import com.droidnova.notificationhistory.ads.rememberShowAds
import com.google.android.gms.ads.nativead.NativeAd
import com.droidnova.notificationhistory.R
import com.droidnova.notificationhistory.data.model.NotificationModel
import com.droidnova.notificationhistory.data.model.HistoryDateFilter
import com.droidnova.notificationhistory.data.model.HistoryFilterState
import com.droidnova.notificationhistory.data.model.TimeOfDayRange
import com.droidnova.notificationhistory.presentation.dialogs.PremiumUpsell
import com.droidnova.notificationhistory.presentation.components.DeleteConfirmationDialog
import com.droidnova.notificationhistory.presentation.components.EmptyState
import com.droidnova.notificationhistory.presentation.components.GroupRowGap
import com.droidnova.notificationhistory.presentation.components.ListRow
import com.droidnova.notificationhistory.presentation.components.dayGroupedItems
import com.droidnova.notificationhistory.presentation.components.groupedShape
import com.droidnova.notificationhistory.presentation.components.HistoryAppIcon
import com.droidnova.notificationhistory.presentation.components.HistoryLoadingState
import com.droidnova.notificationhistory.presentation.components.NotificationActionSheet
import com.droidnova.notificationhistory.presentation.components.NotificationDetailsDialog
import com.droidnova.notificationhistory.presentation.components.NotificationHistoryCard
import com.droidnova.notificationhistory.presentation.components.ScreenTopBar
import com.droidnova.notificationhistory.presentation.components.SectionHeader
import androidx.compose.foundation.lazy.LazyItemScope
import com.droidnova.notificationhistory.presentation.components.fitToWidth
import com.droidnova.notificationhistory.presentation.navigation.Screens
import com.droidnova.notificationhistory.presentation.screens.conversations.ConversationListContent
import com.droidnova.notificationhistory.presentation.screens.conversations.isReplyUnlocked
import com.droidnova.notificationhistory.presentation.screens.conversations.rememberOpenChatToReply
import com.droidnova.notificationhistory.presentation.ui.theme.Dimens
import com.droidnova.notificationhistory.presentation.ui.theme.ScreenListContentPadding
import com.droidnova.notificationhistory.presentation.ui.theme.listItemPadding
import com.droidnova.notificationhistory.utils.Analytics
import com.droidnova.notificationhistory.utils.about_utils.IntentUtil
import com.droidnova.notificationhistory.utils.MessageCard
import com.droidnova.notificationhistory.utils.toReadableShareText
import java.time.LocalDate
import java.time.LocalTime
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle


/** One segmented control replaces the former Messages/Apps tabs plus All/Conversations selector. */
enum class HistoryView { All, Apps }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HistoryScreen(
    mainViewmodel: MainViewModel,
    navController: NavController,
    initialPackageFilter: String? = null
) {
    val context = LocalContext.current

    // Transient app filter handed over by Insights; it lives in the ViewModel, never DataStore.
    LaunchedEffect(initialPackageFilter) {
        if (initialPackageFilter != null) mainViewmodel.setHistoryAppFilter(initialPackageFilter)
    }
    val packages = mainViewmodel.history.collectAsState()
    val pinned by mainViewmodel.pinnedHistory.collectAsState()
    val appSummaries by mainViewmodel.appSummaries.collectAsState()
    val historyFilters by mainViewmodel.historyFilters.collectAsState()
    val isRefreshing by mainViewmodel.isHistoryRefreshing.collectAsState()
    val historyLoadState by mainViewmodel.historyLoadState.collectAsState()
    val isPremium by mainViewmodel.isPremium.collectAsState()
    // Native ads between notifications for free users (none while premium or ad-free)
    val nativeAds = rememberNativeAds(enabled = rememberShowAds(isPremium))
    var showMenu by remember { mutableStateOf(false) }
    var showCustomDateRange by remember { mutableStateOf(false) }
    var showTimeRange by remember { mutableStateOf(false) }
    var showPremium by remember { mutableStateOf(false) }
    var view by rememberSaveable { mutableStateOf(HistoryView.All) }
    var selectedNotification by remember { mutableStateOf<NotificationModel?>(null) }
    val openChatToReply = rememberOpenChatToReply(mainViewmodel, navController)
    var showDetailsDialog by remember { mutableStateOf<NotificationModel?>(null) }
    var showDeleteConfirmDialog by remember { mutableStateOf<NotificationModel?>(null) }
    var searchQuery by rememberSaveable { mutableStateOf(historyFilters.searchQuery) }
    var isSearchActive by remember { mutableStateOf(false) }
    val focusRequester = remember { FocusRequester() }
    // Long-press selection on the All list; ids that leave the list drop out of the selection.
    var selectedIds by remember { mutableStateOf(emptySet<Long>()) }
    var showBulkDeleteConfirm by remember { mutableStateOf(false) }
    // The Apps tab selects whole apps; deleting them trashes every notification they have.
    var selectedApps by remember { mutableStateOf(emptySet<String>()) }
    var appDeleteIds by remember { mutableStateOf<Set<Long>?>(null) }
    val scope = rememberCoroutineScope()
    val selectedCount = if (view == HistoryView.Apps) selectedApps.size else selectedIds.size
    val isSelecting = selectedCount > 0
    val clearSelection = {
        selectedIds = emptySet()
        selectedApps = emptySet()
    }
    val toggleApp = { packageName: String ->
        selectedApps = if (packageName in selectedApps) selectedApps - packageName else selectedApps + packageName
    }
    val visibleApps = appSummaries.filter { app ->
        searchQuery.isBlank() ||
            app.appName.contains(searchQuery.trim(), ignoreCase = true) ||
            app.packageName.contains(searchQuery.trim(), ignoreCase = true)
    }
    val toggleSelection = { id: Long ->
        selectedIds = if (id in selectedIds) selectedIds - id else selectedIds + id
    }

    LaunchedEffect(packages.value, pinned) {
        val loadedIds = (pinned + packages.value).mapTo(HashSet()) { it.id }
        selectedIds = selectedIds.filterTo(HashSet()) { it in loadedIds }
    }
    LaunchedEffect(appSummaries) {
        val present = appSummaries.mapTo(HashSet()) { it.packageName }
        selectedApps = selectedApps.filterTo(HashSet()) { it in present }
    }
    BackHandler(enabled = isSelecting) { clearSelection() }

    LaunchedEffect(view) { clearSelection() }
    // "Search" launcher shortcut: land on the flat list with the search field open.
    val searchFocusRequested by mainViewmodel.historySearchFocusRequested.collectAsState()
    LaunchedEffect(searchFocusRequested) {
        if (searchFocusRequested) {
            view = HistoryView.All
            isSearchActive = true
            mainViewmodel.consumeHistorySearchFocus()
        }
    }
    LaunchedEffect(Unit) { Analytics.log(Analytics.HISTORY_OPEN) }

    val clearSearch = {
        searchQuery = ""
        mainViewmodel.updateHistorySearchQuery("")
    }
    val closeSearch = {
        isSearchActive = false
        searchQuery = ""
        mainViewmodel.updateHistorySearchQuery("")
    }
    // The inline field has no back arrow of its own: Back closes it.
    BackHandler(enabled = isSearchActive && !isSelecting) { closeSearch() }
    val openManageApps = { navController.navigate(Screens.ManageNotifications.route) }

    Scaffold(
        topBar = {
            Column {
                AnimatedContent(
                    targetState = if (isSelecting) HistoryBarMode.Selecting else HistoryBarMode.Normal,
                    transitionSpec = { fadeIn(tween(180)) togetherWith fadeOut(tween(120)) },
                    label = "historyTopBar"
                ) { mode ->
                    when (mode) {
                        HistoryBarMode.Selecting -> TopAppBar(
                            title = {
                                AnimatedText(
                                    text = pluralStringResource(
                                        R.plurals.history_selected_count,
                                        selectedCount,
                                        selectedCount
                                    ),
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.Bold
                                )
                            },
                            navigationIcon = {
                                IconButton(onClick = clearSelection) {
                                    Icon(
                                        imageVector = Icons.Default.Close,
                                        contentDescription = stringResource(R.string.content_description_cancel_selection)
                                    )
                                }
                            },
                            actions = {
                                TextButton(onClick = {
                                    if (view == HistoryView.Apps) {
                                        selectedApps = visibleApps.mapTo(HashSet()) { it.packageName }
                                    } else {
                                        selectedIds = (pinned + packages.value).mapTo(HashSet()) { it.id }
                                    }
                                }) {
                                    Text(stringResource(R.string.history_select_all))
                                }
                                HeaderButton(
                                    icon = Icons.Outlined.DeleteOutline,
                                    contentDescription = stringResource(R.string.move_to_trash),
                                    onClick = {
                                        if (view == HistoryView.Apps) {
                                            scope.launch {
                                                appDeleteIds = mainViewmodel.activeNotificationIds(selectedApps)
                                            }
                                        } else {
                                            showBulkDeleteConfirm = true
                                        }
                                    },
                                    tint = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.padding(end = 8.dp)
                                )
                            },
                            colors = TopAppBarDefaults.topAppBarColors(
                                containerColor = MaterialTheme.colorScheme.background
                            )
                        )
                        HistoryBarMode.Normal -> Column(Modifier.statusBarsPadding()) {
                            EditorialTitleRow(title = stringResource(R.string.history_title)) {
                                CircleIconButton(
                                    icon = Icons.Default.Search,
                                    contentDescription = stringResource(
                                        if (isSearchActive) R.string.content_description_close_search
                                        else R.string.content_description_search
                                    ),
                                    active = isSearchActive,
                                    onClick = { if (isSearchActive) closeSearch() else isSearchActive = true }
                                )
                                CircleIconButton(
                                    icon = Icons.Outlined.DeleteOutline,
                                    contentDescription = stringResource(R.string.trash_title),
                                    onClick = { navController.navigate(Screens.Trash.route) }
                                )
                            }
                            AnimatedVisibility(visible = isSearchActive) {
                                InlineSearchField(
                                    query = searchQuery,
                                    hint = if (view == HistoryView.Apps) R.string.search_apps_hint else R.string.search_notifications_hint,
                                    focusRequester = focusRequester,
                                    onQueryChange = {
                                        searchQuery = it
                                        // On Apps the field only narrows the app list, on screen.
                                        if (view != HistoryView.Apps) mainViewmodel.updateHistorySearchQuery(it)
                                    },
                                    onClear = clearSearch
                                )
                                LaunchedEffect(Unit) { focusRequester.requestFocus() }
                            }
                        }
                    }
                }
                HistoryTabsAndFilters(
                    view = view,
                    onViewSelected = { next ->
                        if (next != view) {
                            // The search field stays open; its text meant something else there.
                            if (searchQuery.isNotEmpty()) {
                                searchQuery = ""
                                mainViewmodel.updateHistorySearchQuery("")
                            }
                            view = next
                        }
                        // Archived is a peek, not a mode: any tab tap leaves it.
                        mainViewmodel.setHistoryShowArchived(false)
                    },
                    filters = historyFilters,
                    onDateSelected = { mainViewmodel.setHistoryDateFilter(it) },
                    onCustomDateRequested = { showCustomDateRange = true },
                    onTimeRequested = { showTimeRange = true },
                    onClearFilters = mainViewmodel::clearHistoryFilters,
                    onLeaveArchived = { mainViewmodel.setHistoryShowArchived(false) },
                    onArchivedToggled = { mainViewmodel.setHistoryShowArchived(!historyFilters.showArchived) }
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
            }
        }
    ) { innerPadding ->
        Column(modifier = Modifier.padding(innerPadding)) {
            when (view) {
                HistoryView.All -> HistoryScreenContent(
                    modifier = Modifier.weight(1f),
                    isRefreshing = isRefreshing,
                    isLoadingMore = historyLoadState.isLoadingMore,
                    canLoadMore = !historyLoadState.endReached,
                    isCapped = historyLoadState.isCapped,
                    packages = packages.value,
                    pinned = pinned,
                    searchQuery = searchQuery,
                    hasActiveFilters = historyFilters.hasActiveFilters,
                    showArchived = historyFilters.showArchived,
                    selectedIds = selectedIds,
                    nativeAds = nativeAds,
                    onLoadMore = { mainViewmodel.loadMoreHistory() },
                    onItemClick = {
                        if (isSelecting) toggleSelection(it.id) else selectedNotification = it
                    },
                    onItemLongClick = { toggleSelection(it.id) },
                    // Swipe right: delete (asks first). Swipe left: the same details as the sheet's button.
                    onSwipeDelete = if (isSelecting) null else { item ->
                        Analytics.log(Analytics.HISTORY_SWIPE, Bundle().apply { putString(Analytics.PARAM_ACTION, "delete") })
                        showDeleteConfirmDialog = item
                    },
                    onSwipeDetails = if (isSelecting) null else { item ->
                        Analytics.log(Analytics.HISTORY_SWIPE, Bundle().apply { putString(Analytics.PARAM_ACTION, "details") })
                        showDetailsDialog = item
                    },
                    onRefresh = { mainViewmodel.refreshHistory() },
                    onClearSearch = clearSearch,
                    onClearFilters = mainViewmodel::clearHistoryFilters,
                    onManageApps = openManageApps
                )
                HistoryView.Apps -> AppHistoryContent(
                    modifier = Modifier.weight(1f),
                    isRefreshing = isRefreshing,
                    packages = visibleApps,
                    selectedApps = selectedApps,
                    searchQuery = searchQuery,
                    onClearSearch = clearSearch,
                    onAppClick = { packageName ->
                        if (isSelecting) {
                            toggleApp(packageName)
                        } else {
                            navController.navigate(Screens.AppsNotificationListScreen.createRoute(packageName))
                        }
                    },
                    onAppLongClick = toggleApp,
                    onRefresh = { mainViewmodel.refreshHistory() },
                    onManageApps = openManageApps
                )
            }
        }
    }

    if (showCustomDateRange) {
        CustomDateRangeDialog(
            initialStart = historyFilters.customStartDate,
            initialEnd = historyFilters.customEndDate,
            onDismiss = { showCustomDateRange = false },
            onApply = { start, end ->
                if (mainViewmodel.setHistoryDateFilter(HistoryDateFilter.Custom, start, end)) {
                    showCustomDateRange = false
                }
            }
        )
    }

    if (showTimeRange) {
        TimeOfDayRangeDialog(
            initial = historyFilters.timeOfDay,
            onDismiss = { showTimeRange = false },
            onApply = { range ->
                mainViewmodel.setHistoryTimeFilter(range)
                showTimeRange = false
            }
        )
    }
    PremiumUpsell(mainViewmodel, visible = showPremium, onDismiss = { showPremium = false })

    showDetailsDialog?.let { notification ->
        NotificationDetailsDialog(
            notification = notification,
            onDismiss = { showDetailsDialog = null },
            mainViewModel = mainViewmodel
        )
    }

    if (showDeleteConfirmDialog != null) {
        DeleteConfirmationDialog(
            onConfirm = {
                mainViewmodel.moveNotificationToTrash(showDeleteConfirmDialog!!)
                showDeleteConfirmDialog = null
            },
            onDismiss = { showDeleteConfirmDialog = null }
        )
    }

    appDeleteIds?.let { ids ->
        DeleteConfirmationDialog(
            message = pluralStringResource(R.plurals.delete_selected_confirmation_message, ids.size, ids.size),
            onConfirm = {
                mainViewmodel.moveNotificationsToTrash(ids)
                clearSelection()
                appDeleteIds = null
            },
            onDismiss = { appDeleteIds = null }
        )
    }

    if (showBulkDeleteConfirm && isSelecting) {
        DeleteConfirmationDialog(
            message = pluralStringResource(
                R.plurals.delete_selected_confirmation_message,
                selectedIds.size,
                selectedIds.size
            ),
            onConfirm = {
                mainViewmodel.moveNotificationsToTrash(selectedIds)
                selectedIds = emptySet()
                showBulkDeleteConfirm = false
            },
            onDismiss = { showBulkDeleteConfirm = false }
        )
    }

    selectedNotification?.let { notification ->
        NotificationActionSheet(
            notification = notification,
            onViewDetails = {
                showDetailsDialog = notification
                selectedNotification = null
            },
            onOpenApp = {
                IntentUtil.openApp(context, notification.packageName)
                selectedNotification = null
            },
            onCopy = {
                IntentUtil.copyToClipboard(
                    context,
                    context.getString(R.string.notification_fallback_title),
                    notification.toReadableShareText(context)
                )
                selectedNotification = null
            },
            onShare = {
                IntentUtil.shareText(
                    context,
                    context.getString(R.string.share_notification_chooser),
                    notification.toReadableShareText(context)
                )
                selectedNotification = null
            },
            onShareImage = {
                MessageCard.share(context, notification)
                selectedNotification = null
            },
            onMakeNote = if (notification.text.isBlank()) null else ({
                mainViewmodel.startNote(notification.text, notification.title)
                selectedNotification = null
            }),
            onDelete = {
                showDeleteConfirmDialog = notification
                selectedNotification = null
            },
            onDismiss = { selectedNotification = null },
            onToggleArchive = {
                mainViewmodel.setArchived(notification, !notification.isArchived)
                selectedNotification = null
            },
            isArchived = notification.isArchived,
            // Pins live at the top of the main list; the Important view has no pinned section.
            onTogglePin = if (historyFilters.showArchived) null else {
                {
                    mainViewmodel.setPinned(notification, !notification.isPinned)
                    selectedNotification = null
                }
            },
            isPinned = notification.isPinned,
            onReply = notification.conversationKey?.let { key ->
                {
                    selectedNotification = null
                    openChatToReply(key)
                }
            },
            replyLocked = !isReplyUnlocked(isPremium)
        )
    }
}//historyScreen



@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HistoryScreenContent(
    modifier: Modifier,
    isRefreshing: Boolean,
    isLoadingMore: Boolean,
    canLoadMore: Boolean,
    isCapped: Boolean,
    packages: List<NotificationModel>,
    /** Pinned messages, drawn above [packages] under a "Pinned" header. */
    pinned: List<NotificationModel> = emptyList(),
    searchQuery: String,
    hasActiveFilters: Boolean,
    showArchived: Boolean = false,
    selectedIds: Set<Long>,
    nativeAds: List<NativeAd> = emptyList(),
    onLoadMore: () -> Unit,
    onItemClick: (NotificationModel) -> Unit,
    onItemLongClick: (NotificationModel) -> Unit,
    /** Swipe right; null turns swiping off (e.g. while selecting). */
    onSwipeDelete: ((NotificationModel) -> Unit)? = null,
    /** Swipe left. */
    onSwipeDetails: ((NotificationModel) -> Unit)? = null,
    onRefresh: () -> Unit,
    onClearSearch: () -> Unit,
    onClearFilters: () -> Unit,
    onManageApps: () -> Unit
) {
    // A pin racing a reload could list a row twice, and duplicate keys crash a lazy list.
    val pinnedIds = remember(pinned) { pinned.mapTo(HashSet()) { it.id } }
    val packages = remember(packages, pinnedIds) {
        if (pinnedIds.isEmpty()) packages else packages.filterNot { it.id in pinnedIds }
    }
    val listState = rememberLazyListState()
    // The first page is still on its way: show a spinner, never a premature "No notifications".
    val isInitialLoading = packages.isEmpty() && pinned.isEmpty() && (isRefreshing || isLoadingMore)

    LaunchedEffect(packages, listState, canLoadMore, isLoadingMore) {
        snapshotFlow { listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index }
            .collect { index ->
                if (
                    index != null &&
                    index >= packages.size - 1 &&
                    canLoadMore &&
                    !isLoadingMore
                ) {
                    onLoadMore()
                }
            }
    }

    PullToRefreshBox(isRefreshing = isRefreshing, onRefresh = onRefresh, modifier = modifier) {
        LazyColumn(state = listState, contentPadding = ScreenListContentPadding) {
            if (packages.isEmpty() && pinned.isEmpty()) {
                item(key = "history-state") {
                    // fillParentMaxSize centers the state in the viewport (fillMaxSize is
                    // unbounded inside a lazy list) while keeping pull-to-refresh working.
                    if (isInitialLoading) {
                        HistoryLoadingState(Modifier.fillParentMaxSize())
                    } else {
                        when {
                            searchQuery.isNotBlank() -> EmptyState(
                                title = stringResource(R.string.history_empty_search),
                                modifier = Modifier.fillParentMaxSize(),
                                icon = Icons.Default.Search,
                                actionLabel = stringResource(R.string.content_description_clear_search),
                                onAction = onClearSearch
                            )
                            showArchived -> EmptyState(
                                title = stringResource(R.string.history_empty_archived),
                                description = stringResource(R.string.history_empty_archived_hint),
                                modifier = Modifier.fillParentMaxSize(),
                                icon = Icons.Outlined.StarOutline,
                                garden = true
                            )
                            hasActiveFilters -> EmptyState(
                                title = stringResource(R.string.history_empty_filters),
                                modifier = Modifier.fillParentMaxSize(),
                                actionLabel = stringResource(R.string.history_clear_filters),
                                onAction = onClearFilters
                            )
                            else -> EmptyState(
                                title = stringResource(R.string.history_empty),
                                modifier = Modifier.fillParentMaxSize(),
                                actionLabel = stringResource(R.string.home_manage_apps),
                                onAction = onManageApps,
                                garden = true
                            )
                        }
                    }
                }
            } else {
                // Every notification is its own card, a small gap apart (the day block's shape is unused).
                val row: @Composable LazyItemScope.(NotificationModel, Shape) -> Unit = { item, _ ->
                    SwipeableHistoryRow(
                        modifier = Modifier.animateItem(),
                        shape = EditorialCardShape,
                        spacing = EditorialCardGap,
                        onSwipeDelete = onSwipeDelete?.let { { it(item) } },
                        onSwipeDetails = onSwipeDetails?.let { { it(item) } }
                    ) {
                        EditorialNotificationCard(
                            notification = item,
                            searchQuery = searchQuery,
                            selected = item.id in selectedIds,
                            onClick = { onItemClick(item) },
                            onLongClick = { onItemLongClick(item) }
                        )
                    }
                }
                // Pinned messages first, under their own heading.
                if (pinned.isNotEmpty()) {
                    item(key = "pinned-header", contentType = "day-header") {
                        Text(
                            text = stringResource(R.string.history_section_pinned),
                            modifier = Modifier
                                .animateItem()
                                .fillMaxWidth()
                                .padding(
                                    start = Dimens.ScreenHorizontal + 4.dp,
                                    end = Dimens.ScreenHorizontal,
                                    top = 12.dp,
                                    bottom = 6.dp
                                )
                                .semantics { heading() },
                            style = EditorialHeadingStyle,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                    }
                    items(pinned, key = { item -> item.id }, contentType = { "row" }) { item ->
                        row(item, EditorialCardShape)
                    }
                    item(key = "pinned-gap") { Spacer(Modifier.height(10.dp)) }
                }
                dayGroupedItems(
                    items = packages,
                    key = { it.id },
                    epochOf = { it.receivedAtEpoch },
                    // Each loaded ad gets one slot; no ads loaded means no gaps at all
                    slotAfter = { index ->
                        NativeAdSlots.slotAfter(index)?.takeIf { it < nativeAds.size }
                    },
                    slot = { slot ->
                        NativeAdCard(nativeAds[slot], Modifier.animateItem())
                    },
                    header = { date, first ->
                        EditorialDayHeader(date = date, first = first && pinned.isEmpty(), modifier = Modifier.animateItem())
                    }
                ) { item, shape -> row(item, shape) }
                if (isLoadingMore) {
                    item {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            LinearProgressIndicator(
                                modifier = Modifier
                                    .width(96.dp)
                                    .clip(RoundedCornerShape(50)),
                                trackColor = tintedCardColor()
                            )
                        }
                    }
                }
                if (isCapped) {
                    item {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = Dimens.ScreenHorizontal, vertical = 12.dp)
                                .clip(RoundedCornerShape(Dimens.TileCornerRadius))
                                .background(tintedCardColor())
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                Icons.Outlined.Info,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(10.dp))
                            Text(
                                text = stringResource(R.string.history_cap_hint, packages.size),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * History's second header row: All / Apps as underline tabs on the left; on All, a round
 * calendar button (date and time of day, filled while one is set) and the Important chip.
 */
@Composable
private fun HistoryTabsAndFilters(
    view: HistoryView,
    onViewSelected: (HistoryView) -> Unit,
    filters: HistoryFilterState,
    onDateSelected: (HistoryDateFilter) -> Unit,
    onCustomDateRequested: () -> Unit,
    onTimeRequested: () -> Unit,
    onClearFilters: () -> Unit,
    onArchivedToggled: () -> Unit,
    /** Tapping the date button leaves the Important view at once. */
    onLeaveArchived: () -> Unit = {}
) {
    var showDateMenu by remember { mutableStateOf(false) }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = Dimens.ScreenHorizontal - 6.dp, end = Dimens.ScreenHorizontal, top = 4.dp),
        verticalAlignment = Alignment.Bottom
    ) {
        UnderlineTabs(
            labels = HistoryView.entries.map { it.label },
            selectedIndex = view.ordinal,
            onSelected = { onViewSelected(HistoryView.entries[it]) },
            modifier = Modifier.weight(1f)
        )
        if (view == HistoryView.All) Row(
            modifier = Modifier.padding(bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
        Box {
            // One button for when: the date, plus the time of day once one is set.
            val timeLabel = filters.timeOfDay?.displayName()
            val whenLabel = if (timeLabel != null) "${filters.dateFilter.displayName()} · $timeLabel"
            else filters.dateFilter.displayName()
            CircleIconButton(
                icon = Icons.Outlined.DateRange,
                contentDescription = whenLabel,
                active = filters.dateFilter != HistoryDateFilter.AllTime || filters.timeOfDay != null,
                size = 36.dp,
                iconSize = 17.dp,
                onClick = {
                    onLeaveArchived()
                    showDateMenu = true
                }
            )
            DropdownMenu(
                expanded = showDateMenu,
                onDismissRequest = { showDateMenu = false }
            ) {
                HistoryDateFilter.entries.forEach { option ->
                    DropdownMenuItem(
                        text = { Text(option.displayName()) },
                        trailingIcon = if (option == filters.dateFilter) {
                            { Icon(Icons.Default.Check, contentDescription = null) }
                        } else {
                            null
                        },
                        onClick = {
                            showDateMenu = false
                            if (option == HistoryDateFilter.Custom) {
                                onCustomDateRequested()
                            } else {
                                onDateSelected(option)
                            }
                        }
                    )
                }
                // Time of day (free) lives in the same menu, under the dates.
                androidx.compose.material3.HorizontalDivider()
                DropdownMenuItem(
                    text = { Text(timeLabel ?: stringResource(R.string.time_filter_pick)) },
                    leadingIcon = { Icon(Icons.Outlined.Schedule, contentDescription = null) },
                    trailingIcon = when {
                        timeLabel != null -> { { Icon(Icons.Default.Check, contentDescription = null) } }
                        else -> null
                    },
                    onClick = {
                        showDateMenu = false
                        onTimeRequested()
                    }
                )
                // "Clear filters" moved here from its own chip, shown while any filter is on.
                if (filters.hasActiveFilters) {
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.history_clear_filters)) },
                        leadingIcon = { Icon(Icons.Default.Close, contentDescription = null) },
                        onClick = {
                            showDateMenu = false
                            onClearFilters()
                        }
                    )
                }
            }
        }

        // A view switch, not a filter: it never brings up "Clear filters" and leaves the app chip alone.
        EditorialChip(
            label = stringResource(R.string.history_filter_archived),
            icon = if (filters.showArchived) Icons.Filled.Star else Icons.Outlined.StarOutline,
            selected = filters.showArchived,
            onClick = onArchivedToggled
        )
        }
    }
}

/** The search field, opened inline under the title by the search button. */
@Composable
internal fun InlineSearchField(
    query: String,
    @StringRes hint: Int,
    focusRequester: FocusRequester,
    onQueryChange: (String) -> Unit,
    onClear: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    TextField(
        value = query,
        onValueChange = onQueryChange,
        placeholder = { Text(stringResource(hint), maxLines = 1, overflow = TextOverflow.Ellipsis) },
        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = colors.onSurfaceVariant) },
        trailingIcon = {
            AnimatedVisibility(visible = query.isNotEmpty(), enter = fadeIn() + scaleIn(), exit = fadeOut() + scaleOut()) {
                IconButton(onClick = onClear) {
                    Icon(
                        imageVector = Icons.Default.Clear,
                        contentDescription = stringResource(R.string.content_description_clear_search)
                    )
                }
            }
        },
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = Dimens.ScreenHorizontal, end = Dimens.ScreenHorizontal, top = 10.dp)
            .height(56.dp)
            .border(1.dp, colors.outlineVariant, RoundedCornerShape(50))
            .focusRequester(focusRequester),
        singleLine = true,
        shape = RoundedCornerShape(50),
        textStyle = MaterialTheme.typography.bodyLarge,
        colors = TextFieldDefaults.colors(
            focusedContainerColor = colors.surfaceContainerLowest,
            unfocusedContainerColor = colors.surfaceContainerLowest,
            disabledContainerColor = colors.surfaceContainerLowest,
            focusedIndicatorColor = Color.Transparent,
            unfocusedIndicatorColor = Color.Transparent,
            disabledIndicatorColor = Color.Transparent,
        )
    )
}

/** One option of [PillTabs]: an icon and a short word. */
internal data class PillTab(val icon: ImageVector, @param:StringRes val label: Int)

/**
 * Options as one rounded track with a soft sliding highlight, each an icon and a short word.
 * Used for History's All / Apps and an app's Chats / History.
 */
@Composable
internal fun PillTabs(
    tabs: List<PillTab>,
    selectedIndex: Int,
    onSelected: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = MaterialTheme.colorScheme
    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = Dimens.ScreenHorizontal, vertical = 4.dp)
            .clip(RoundedCornerShape(50))
            .background(tintedCardColor())
            .padding(4.dp)
    ) {
        val segment = maxWidth / tabs.size
        val offset by animateDpAsState(
            targetValue = segment * selectedIndex,
            animationSpec = spring(dampingRatio = Spring.DampingRatioLowBouncy, stiffness = Spring.StiffnessMediumLow),
            label = "pillTabsIndicator"
        )
        Box(
            Modifier
                .offset(x = offset)
                .width(segment)
                .height(40.dp)
                .clip(RoundedCornerShape(50))
                .background(colors.surface)
        )
        Row(
            Modifier
                .fillMaxWidth()
                .selectableGroup()
        ) {
            tabs.forEachIndexed { index, tab ->
                val isSelected = index == selectedIndex
                val content by animateColorAsState(
                    if (isSelected) colors.primary else colors.onSurfaceVariant,
                    label = "pillTabsContent"
                )
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .height(40.dp)
                        .clip(RoundedCornerShape(50))
                        .selectable(selected = isSelected, role = Role.Tab, onClick = { onSelected(index) })
                        .padding(horizontal = 6.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = tab.icon,
                        contentDescription = null,
                        tint = content,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = stringResource(tab.label),
                        color = content,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis,
                        autoSize = fitToWidth(MaterialTheme.typography.labelLarge.fontSize)
                    )
                }
            }
        }
    }
}

@get:StringRes
private val HistoryView.label: Int
    get() = when (this) {
        HistoryView.All -> R.string.history_mode_all
        HistoryView.Apps -> R.string.history_tab_apps
    }

@Composable
private fun CustomDateRangeDialog(
    initialStart: LocalDate?,
    initialEnd: LocalDate?,
    onDismiss: () -> Unit,
    onApply: (LocalDate, LocalDate) -> Unit
) {
    val context = LocalContext.current
    var startDate by remember(initialStart) { mutableStateOf(initialStart ?: LocalDate.now()) }
    var endDate by remember(initialEnd) { mutableStateOf(initialEnd ?: LocalDate.now()) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    val formatter = remember { DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM) }

    fun showDatePicker(initialDate: LocalDate, onSelected: (LocalDate) -> Unit) {
        DatePickerDialog(
            context,
            { _, year, month, dayOfMonth ->
                onSelected(LocalDate.of(year, month + 1, dayOfMonth))
                errorMessage = null
            },
            initialDate.year,
            initialDate.monthValue - 1,
            initialDate.dayOfMonth
        ).show()
    }

    val rangeError = stringResource(R.string.history_date_range_error)
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { IconBadge(Icons.Outlined.DateRange, containerColor = tintedCardColor(), size = 52.dp) },
        title = { Text(stringResource(R.string.history_custom_date_range)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(GroupRowGap)) {
                ListRow(
                    title = stringResource(R.string.history_date_start, startDate.format(formatter)),
                    shape = groupedShape(0, 2),
                    leading = { IconBadge(Icons.Outlined.Event, accent = AccentColors.Teal, size = 34.dp) },
                    onClick = { showDatePicker(startDate) { startDate = it } }
                )
                ListRow(
                    title = stringResource(R.string.history_date_end, endDate.format(formatter)),
                    shape = groupedShape(1, 2),
                    leading = { IconBadge(Icons.Outlined.Event, accent = AccentColors.Orange, size = 34.dp) },
                    onClick = { showDatePicker(endDate) { endDate = it } }
                )
                AnimatedVisibility(visible = errorMessage != null) {
                    Text(
                        text = errorMessage.orEmpty(),
                        modifier = Modifier.padding(start = 6.dp, top = 6.dp),
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    if (startDate.isAfter(endDate)) {
                        errorMessage = rangeError
                    } else {
                        onApply(startDate, endDate)
                    }
                }
            ) {
                Text(stringResource(R.string.btn_apply))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
        }
    )
}

/**
 * Premium time-of-day window: two clock pickers. A "to" earlier than "from" is allowed and means
 * overnight (22:00 – 02:00); only two equal times are refused.
 */
@Composable
private fun TimeOfDayRangeDialog(
    initial: TimeOfDayRange?,
    onDismiss: () -> Unit,
    onApply: (TimeOfDayRange?) -> Unit
) {
    val context = LocalContext.current
    var fromMinute by remember(initial) { mutableStateOf(initial?.startMinute ?: DEFAULT_FROM_MINUTE) }
    var toMinute by remember(initial) { mutableStateOf(initial?.endMinute ?: DEFAULT_TO_MINUTE) }
    var showError by remember { mutableStateOf(false) }

    fun showTimePicker(minute: Int, onSelected: (Int) -> Unit) {
        TimePickerDialog(
            context,
            { _, hour, min ->
                onSelected(hour * 60 + min)
                showError = false
            },
            minute / 60,
            minute % 60,
            DateFormat.is24HourFormat(context)
        ).show()
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { IconBadge(Icons.Outlined.Schedule, containerColor = tintedCardColor(), size = 52.dp) },
        title = { Text(stringResource(R.string.history_time_range_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(GroupRowGap)) {
                Text(
                    text = stringResource(R.string.history_time_range_hint),
                    modifier = Modifier.padding(bottom = 6.dp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodyMedium
                )
                ListRow(
                    title = stringResource(R.string.history_time_from, formatMinuteOfDay(fromMinute)),
                    shape = groupedShape(0, 2),
                    leading = { IconBadge(Icons.Outlined.Schedule, accent = AccentColors.Teal, size = 34.dp) },
                    onClick = { showTimePicker(fromMinute) { fromMinute = it } }
                )
                ListRow(
                    title = stringResource(R.string.history_time_to, formatMinuteOfDay(toMinute)),
                    shape = groupedShape(1, 2),
                    leading = { IconBadge(Icons.Outlined.Schedule, accent = AccentColors.Orange, size = 34.dp) },
                    onClick = { showTimePicker(toMinute) { toMinute = it } }
                )
                AnimatedVisibility(visible = showError) {
                    Text(
                        text = stringResource(R.string.history_time_range_error),
                        modifier = Modifier.padding(start = 6.dp, top = 6.dp),
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    if (fromMinute == toMinute) {
                        showError = true
                    } else {
                        onApply(TimeOfDayRange(fromMinute, toMinute))
                    }
                }
            ) {
                Text(stringResource(R.string.btn_apply))
            }
        },
        dismissButton = {
            Row {
                if (initial != null) {
                    TextButton(onClick = { onApply(null) }) { Text(stringResource(R.string.time_filter_any)) }
                }
                TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
            }
        }
    )
}

/** Default window when none is set yet: the afternoon, a typical "when was that?" search. */
private const val DEFAULT_FROM_MINUTE = 14 * 60
private const val DEFAULT_TO_MINUTE = 16 * 60

/** "2:00 PM" or "14:00", following the phone's 12/24-hour setting. */
@Composable
private fun formatMinuteOfDay(minute: Int): String {
    val context = LocalContext.current
    val is24Hour = DateFormat.is24HourFormat(context)
    val formatter = remember(is24Hour) {
        DateTimeFormatter.ofPattern(
            DateFormat.getBestDateTimePattern(java.util.Locale.getDefault(), if (is24Hour) "Hm" else "hm")
        )
    }
    return LocalTime.of(minute / 60, minute % 60).format(formatter)
}

@Composable
private fun TimeOfDayRange.displayName(): String =
    stringResource(R.string.time_filter_range, formatMinuteOfDay(startMinute), formatMinuteOfDay(endMinute))

@Composable
private fun HistoryDateFilter.displayName(): String = stringResource(
    when (this) {
        HistoryDateFilter.AllTime -> R.string.date_filter_all_time
        HistoryDateFilter.Today -> R.string.date_today
        HistoryDateFilter.Yesterday -> R.string.date_yesterday
        HistoryDateFilter.Last7Days -> R.string.date_filter_last_7_days
        HistoryDateFilter.Last30Days -> R.string.date_filter_last_30_days
        HistoryDateFilter.Custom -> R.string.date_filter_custom
    }
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppHistoryContent(
    modifier: Modifier,
    isRefreshing: Boolean,
    packages: List<NotificationModel>,
    /** What the search field holds; the caller has already narrowed [packages] by it. */
    searchQuery: String = "",
    onClearSearch: () -> Unit = {},
    onAppClick: (String) -> Unit,
    selectedApps: Set<String> = emptySet(),
    onAppLongClick: (String) -> Unit = {},
    onRefresh: () -> Unit,
    onManageApps: () -> Unit
) {

    PullToRefreshBox(isRefreshing = isRefreshing, onRefresh = onRefresh, modifier = modifier) {
        LazyColumn(contentPadding = ScreenListContentPadding) {
            if (packages.isEmpty()) {
                item(key = "apps-state") {
                    if (isRefreshing) {
                        HistoryLoadingState(Modifier.fillParentMaxSize())
                    } else if (searchQuery.isNotBlank()) {
                        EmptyState(
                            title = stringResource(R.string.history_empty_search),
                            modifier = Modifier.fillParentMaxSize(),
                            actionLabel = stringResource(R.string.content_description_clear_search),
                            onAction = onClearSearch
                        )
                    } else {
                        EmptyState(
                            title = stringResource(R.string.history_empty),
                            modifier = Modifier.fillParentMaxSize(),
                            icon = ImageVector.vectorResource(R.drawable.ic_apps),
                            actionLabel = stringResource(R.string.home_manage_apps),
                            onAction = onManageApps,
                            garden = true
                        )
                    }
                }
            } else {
                itemsIndexed(packages, key = { _, item -> item.packageName }) { index, latest ->
                    // Just the app, logo and name: no last-notification time.
                    EditorialAppCard(
                        packageName = latest.packageName,
                        appName = latest.appName.ifBlank { latest.packageName },
                        selected = latest.packageName in selectedApps,
                        onClick = { onAppClick(latest.packageName) },
                        onLongClick = { onAppLongClick(latest.packageName) },
                        modifier = Modifier
                            .animateItem()
                            .appearIn(index)
                            .padding(horizontal = Dimens.ScreenHorizontal, vertical = EditorialCardGap / 2)
                    )
                }
            }
        }
    }
}

/**
 * A History row with two swipes: right reveals Delete, left reveals Details. Neither removes the
 * row by itself; it springs back and the callback asks (delete) or shows (details).
 */
@Composable
private fun SwipeableHistoryRow(
    shape: Shape,
    spacing: Dp,
    onSwipeDelete: (() -> Unit)?,
    onSwipeDetails: (() -> Unit)?,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val state = rememberSwipeToDismissBoxState()
    val scope = rememberCoroutineScope()
    SwipeToDismissBox(
        state = state,
        modifier = modifier
            .padding(horizontal = Dimens.ScreenHorizontal, vertical = spacing / 2)
            .clip(shape),
        enableDismissFromStartToEnd = onSwipeDelete != null,
        enableDismissFromEndToStart = onSwipeDetails != null,
        gesturesEnabled = onSwipeDelete != null || onSwipeDetails != null,
        onDismiss = { value ->
            when (value) {
                SwipeToDismissBoxValue.StartToEnd -> onSwipeDelete?.invoke()
                SwipeToDismissBoxValue.EndToStart -> onSwipeDetails?.invoke()
                SwipeToDismissBoxValue.Settled -> Unit
            }
            scope.launch { state.reset() }
        },
        backgroundContent = { SwipeBackground(state.dismissDirection) }
    ) {
        content()
    }
}

@Composable
private fun SwipeBackground(direction: SwipeToDismissBoxValue) {
    val colors = MaterialTheme.colorScheme
    val (container, onContainer) = when (direction) {
        SwipeToDismissBoxValue.StartToEnd -> colors.errorContainer to colors.onErrorContainer
        SwipeToDismissBoxValue.EndToStart -> colors.primaryContainer to colors.onPrimaryContainer
        SwipeToDismissBoxValue.Settled -> Color.Transparent to Color.Transparent
    }
    Row(
        modifier = Modifier
            .fillMaxSize()
            .background(container)
            .padding(horizontal = 20.dp),
        horizontalArrangement = if (direction == SwipeToDismissBoxValue.EndToStart) {
            Arrangement.End
        } else {
            Arrangement.Start
        },
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (direction == SwipeToDismissBoxValue.Settled) return@Row
        val isDelete = direction == SwipeToDismissBoxValue.StartToEnd
        Icon(
            imageVector = if (isDelete) Icons.Outlined.DeleteOutline else Icons.Outlined.Info,
            contentDescription = null,
            tint = onContainer,
            modifier = Modifier.size(22.dp)
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = stringResource(if (isDelete) R.string.history_swipe_delete else R.string.history_swipe_details),
            color = onContainer,
            style = MaterialTheme.typography.labelLarge
        )
    }
}

private enum class HistoryBarMode { Normal, Selecting }
