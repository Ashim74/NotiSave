package com.droidnova.notificationhistory.presentation.screens.app_history

import androidx.compose.material.icons.outlined.Forum
import com.droidnova.notificationhistory.presentation.navigation.Screens
import com.droidnova.notificationhistory.presentation.screens.conversations.ConversationListContent
import com.droidnova.notificationhistory.presentation.screens.history.PillTab
import com.droidnova.notificationhistory.presentation.screens.history.PillTabs
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.ui.draw.clip
import com.droidnova.notificationhistory.presentation.components.EmptyState
import com.droidnova.notificationhistory.presentation.screens.conversations.isReplyUnlocked
import com.droidnova.notificationhistory.presentation.screens.conversations.rememberOpenChatToReply
import com.droidnova.notificationhistory.presentation.components.HeaderButton
import com.droidnova.notificationhistory.presentation.components.SelectionTopBar
import androidx.activity.compose.BackHandler
import androidx.compose.ui.res.pluralStringResource
import com.droidnova.notificationhistory.presentation.components.HistoryAppIcon
import com.droidnova.notificationhistory.presentation.components.tintedCardColor
import com.droidnova.notificationhistory.presentation.ui.theme.Dimens
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.text.style.TextOverflow
import androidx.navigation.NavController
import com.droidnova.notificationhistory.MainViewModel
import com.droidnova.notificationhistory.R
import com.droidnova.notificationhistory.data.model.NotificationModel
import com.droidnova.notificationhistory.presentation.components.DeleteConfirmationDialog
import com.droidnova.notificationhistory.presentation.components.GroupRowGap
import androidx.compose.material.icons.outlined.Notifications
import com.droidnova.notificationhistory.presentation.components.dayGroupedItems
import com.droidnova.notificationhistory.presentation.components.HistoryLoadingState
import com.droidnova.notificationhistory.presentation.components.NotificationActionSheet
import com.droidnova.notificationhistory.presentation.components.NotificationDetailsDialog
import com.droidnova.notificationhistory.presentation.components.NotificationHistoryCard
import com.droidnova.notificationhistory.utils.about_utils.IntentUtil
import com.droidnova.notificationhistory.utils.MessageCard
import com.droidnova.notificationhistory.utils.toReadableShareText

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppHistoryScreen(
    mainViewModel: MainViewModel,
    packageName: String,
    navController: NavController
) {
    val context = LocalContext.current
    val appHistoryState by mainViewModel.appHistoryState(packageName).collectAsState()
    val notifications = appHistoryState.notifications
    val isRefreshing = appHistoryState.isRefreshing
    val isLoadingMore = appHistoryState.isLoadingMore
    val canLoadMore = !appHistoryState.endReached
    var selectedNotification by remember { mutableStateOf<NotificationModel?>(null) }
    val openChatToReply = rememberOpenChatToReply(mainViewModel, navController)
    val isPremium by mainViewModel.isPremium.collectAsState()
    var showDetailsDialog by remember { mutableStateOf<NotificationModel?>(null) }
    var showDeleteConfirmDialog by remember { mutableStateOf<NotificationModel?>(null) }
    var searchQuery by rememberSaveable(packageName) {
        mutableStateOf(appHistoryState.searchQuery)
    }
    var isSearchActive by remember { mutableStateOf(false) }
    val focusRequester = remember { FocusRequester() }
    val listState = rememberLazyListState()

    var title by remember { mutableStateOf(packageName) }

    // Chats / History tabs, shown once this app turns out to have chats (WhatsApp, Telegram...);
    // apps without chats (mail, banking) open straight on their history.
    val chatState by mainViewModel.conversationList.collectAsState()
    val appChats = chatState.conversations.filter { it.packageName == packageName }
    var hasChats by rememberSaveable(packageName) { mutableStateOf(false) }
    if (!hasChats && appChats.isNotEmpty()) hasChats = true
    var tab by rememberSaveable(packageName) { mutableStateOf(AppTab.Chats) }
    LaunchedEffect(packageName, searchQuery) {
        mainViewModel.showAppConversations(packageName, searchQuery)
    }

    LaunchedEffect(packageName) {
        mainViewModel.ensureAppHistoryLoaded(packageName)
    }
    DisposableEffect(packageName) {
        onDispose { mainViewModel.releaseAppHistory(packageName) }
    }

    LaunchedEffect(notifications) {
        notifications.firstOrNull()?.appName?.ifBlank { packageName }?.let { appName ->
            if (appName.isNotBlank()) {
                title = appName
            }
        }
    }

    LaunchedEffect(notifications, listState, canLoadMore, isLoadingMore) {
        snapshotFlow { listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index }
            .collect { index ->
                if (
                    index != null &&
                    index >= notifications.size - 1 &&
                    canLoadMore &&
                    !isLoadingMore
                ) {
                    mainViewModel.loadMoreAppHistory(packageName)
                }
            }
    }

    // Long-press selection on this app's notifications, as on History's All list.
    var selectedIds by remember { mutableStateOf(emptySet<Long>()) }
    var showBulkDeleteConfirm by remember { mutableStateOf(false) }
    val isSelecting = selectedIds.isNotEmpty()
    val toggleSelection = { id: Long ->
        selectedIds = if (id in selectedIds) selectedIds - id else selectedIds + id
    }
    LaunchedEffect(notifications) {
        val loadedIds = notifications.mapTo(HashSet()) { it.id }
        selectedIds = selectedIds.filterTo(HashSet()) { it in loadedIds }
    }
    BackHandler(enabled = isSelecting) { selectedIds = emptySet() }
    // The same on the Chats tab, for whole chats.
    var selectedChats by remember { mutableStateOf(emptySet<String>()) }
    var showClearChatsConfirm by remember { mutableStateOf(false) }
    BackHandler(enabled = selectedChats.isNotEmpty()) { selectedChats = emptySet() }
    val scope = rememberCoroutineScope()

    Scaffold(
        topBar = {
            if (selectedChats.isNotEmpty()) SelectionTopBar(
                count = selectedChats.size,
                onCancel = { selectedChats = emptySet() },
                onSelectAll = {
                    if (searchQuery.isBlank()) {
                        scope.launch { selectedChats = mainViewModel.conversationKeys(packageName) }
                    } else {
                        selectedChats = appChats.mapTo(HashSet()) { it.conversationKey }
                    }
                },
                onDelete = { showClearChatsConfirm = true }
            ) else if (isSelecting) SelectionTopBar(
                count = selectedIds.size,
                onCancel = { selectedIds = emptySet() },
                onSelectAll = { selectedIds = notifications.mapTo(HashSet()) { it.id } },
                onDelete = { showBulkDeleteConfirm = true }
            ) else AnimatedContent(
                targetState = isSearchActive,
                transitionSpec = { fadeIn(tween(180)) togetherWith fadeOut(tween(120)) },
                label = "appHistoryTopBar"
            ) { searching ->
                if (searching) {
                    TopAppBar(
                        title = {
                            TextField(
                                value = searchQuery,
                                onValueChange = {
                                    searchQuery = it
                                    mainViewModel.updateAppHistorySearchQuery(packageName, it)
                                },
                                placeholder = { Text(stringResource(R.string.search_notifications_hint), maxLines = 1) },
                                leadingIcon = {
                                    Icon(Icons.Default.Search, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                },
                                trailingIcon = {
                                    AnimatedVisibility(
                                        visible = searchQuery.isNotEmpty(),
                                        enter = fadeIn() + scaleIn(),
                                        exit = fadeOut() + scaleOut()
                                    ) {
                                        IconButton(onClick = {
                                            searchQuery = ""
                                            mainViewModel.updateAppHistorySearchQuery(packageName, "")
                                        }) {
                                            Icon(
                                                imageVector = Icons.Default.Clear,
                                                contentDescription = stringResource(R.string.content_description_clear_search)
                                            )
                                        }
                                    }
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(end = 12.dp)
                                    .height(52.dp)
                                    .focusRequester(focusRequester),
                                singleLine = true,
                                shape = RoundedCornerShape(50),
                                textStyle = MaterialTheme.typography.bodyLarge,
                                colors = TextFieldDefaults.colors(
                                    focusedContainerColor = tintedCardColor(),
                                    unfocusedContainerColor = tintedCardColor(),
                                    disabledContainerColor = tintedCardColor(),
                                    focusedIndicatorColor = Color.Transparent,
                                    unfocusedIndicatorColor = Color.Transparent,
                                    disabledIndicatorColor = Color.Transparent,
                                )
                            )
                        },
                        navigationIcon = {
                            IconButton(onClick = {
                                isSearchActive = false
                                searchQuery = ""
                                mainViewModel.updateAppHistorySearchQuery(packageName, "")
                            }) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                    contentDescription = stringResource(R.string.content_description_close_search)
                                )
                            }
                        },
                        colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background)
                    )
                    LaunchedEffect(Unit) {
                        focusRequester.requestFocus()
                    }
                } else {
                    TopAppBar(
                        title = {
                            // The app's own icon next to its name, so the screen is recognizable at a glance
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(
                                    modifier = Modifier
                                        .size(34.dp)
                                        .clip(RoundedCornerShape(Dimens.TileCornerRadius))
                                        .background(tintedCardColor()),
                                    contentAlignment = Alignment.Center
                                ) {
                                    HistoryAppIcon(packageName = packageName, size = 24.dp)
                                }
                                Spacer(Modifier.width(10.dp))
                                Text(
                                    title,
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        },
                        navigationIcon = {
                            IconButton(onClick = { navController.popBackStack() }) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                    contentDescription = stringResource(R.string.back)
                                )
                            }
                        },
                        actions = {
                            HeaderButton(
                                icon = Icons.Default.Search,
                                contentDescription = stringResource(R.string.content_description_search),
                                onClick = { isSearchActive = true },
                                modifier = Modifier.padding(end = 8.dp)
                            )
                        },
                        colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background)
                    )
                }
            }
        },
        contentWindowInsets = WindowInsets(bottom = 4.dp)
    ) { innerPadding ->
        Column(
            Modifier
                .padding(innerPadding)
                .fillMaxSize()
        ) {
            if (hasChats) {
                PillTabs(
                    tabs = AppTab.entries.map { it.tab },
                    selectedIndex = tab.ordinal,
                    onSelected = {
                        tab = AppTab.entries[it]
                        selectedIds = emptySet()
                        selectedChats = emptySet()
                    }
                )
            }
            if (hasChats && tab == AppTab.Chats) {
                ConversationListContent(
                    mainViewModel = mainViewModel,
                    searchQuery = searchQuery,
                    hasActiveFilters = false,
                    onConversationClick = { conversation ->
                        navController.navigate(
                            Screens.ConversationDetail.createRoute(conversation.conversationKey)
                        )
                    },
                    selectedKeys = selectedChats,
                    onToggleSelected = { key ->
                        selectedChats = if (key in selectedChats) selectedChats - key else selectedChats + key
                    },
                    modifier = Modifier.weight(1f),
                    onClearSearch = {
                        searchQuery = ""
                        mainViewModel.updateAppHistorySearchQuery(packageName, "")
                    }
                )
            } else PullToRefreshBox(
                isRefreshing = isRefreshing,
                onRefresh = { mainViewModel.refreshAppHistory(packageName) },
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    state = listState,
                    contentPadding = PaddingValues(top = 4.dp, bottom = 16.dp)
                ) {
                    if (notifications.isEmpty()) {
                        item(key = "app-history-state") {
                            if (isRefreshing) {
                                HistoryLoadingState(Modifier.fillParentMaxSize())
                            } else {
                                EmptyState(
                                    title = if (searchQuery.isNotBlank()) {
                                        stringResource(R.string.history_empty_search)
                                    } else {
                                        stringResource(R.string.history_empty)
                                    },
                                    icon = if (searchQuery.isNotBlank()) Icons.Default.Search else Icons.Outlined.Notifications,
                                    modifier = Modifier.fillParentMaxSize()
                                )
                            }
                        }
                    } else {
                        dayGroupedItems(
                            items = notifications,
                            key = { it.id },
                            epochOf = { it.receivedAtEpoch }
                        ) { item, shape ->
                            NotificationHistoryCard(
                                modifier = Modifier.animateItem(),
                                notification = item,
                                searchQuery = searchQuery,
                                onClick = {
                                    if (isSelecting) toggleSelection(item.id) else selectedNotification = item
                                },
                                onLongClick = { toggleSelection(item.id) },
                                selected = item.id in selectedIds,
                                shape = shape,
                                spacing = GroupRowGap
                            )
                        }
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
                    }
                }
            }
        }
    }

    showDetailsDialog?.let { notification ->
        NotificationDetailsDialog(
            notification = notification,
            onDismiss = { showDetailsDialog = null },
            mainViewModel = mainViewModel
        )
    }

    if (showClearChatsConfirm && selectedChats.isNotEmpty()) {
        DeleteConfirmationDialog(
            message = stringResource(R.string.chat_clear_text, title),
            onConfirm = {
                mainViewModel.clearConversations(selectedChats)
                selectedChats = emptySet()
                showClearChatsConfirm = false
            },
            onDismiss = { showClearChatsConfirm = false }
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
                mainViewModel.moveNotificationsToTrash(selectedIds)
                selectedIds = emptySet()
                showBulkDeleteConfirm = false
            },
            onDismiss = { showBulkDeleteConfirm = false }
        )
    }

    if (showDeleteConfirmDialog != null) {
        DeleteConfirmationDialog(
            onConfirm = {
                showDeleteConfirmDialog?.let(mainViewModel::moveNotificationToTrash)
                showDeleteConfirmDialog = null
            },
            onDismiss = { showDeleteConfirmDialog = null }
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
                mainViewModel.startNote(notification.text, notification.title)
                selectedNotification = null
            }),
            onDelete = {
                showDeleteConfirmDialog = notification
                selectedNotification = null
            },
            onDismiss = { selectedNotification = null },
            onToggleArchive = {
                mainViewModel.setArchived(notification, !notification.isArchived)
                selectedNotification = null
            },
            isArchived = notification.isArchived,
            onReply = notification.conversationKey?.let { key ->
                {
                    selectedNotification = null
                    openChatToReply(key)
                }
            },
            replyLocked = !isReplyUnlocked(isPremium)
        )
    }
}

/** The two views of an app that has chats: its chats, and every notification it posted. */
private enum class AppTab(val tab: PillTab) {
    Chats(PillTab(Icons.Outlined.Forum, R.string.history_mode_conversations)),
    History(PillTab(Icons.Outlined.Notifications, R.string.history_title))
}
