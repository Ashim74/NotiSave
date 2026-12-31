package com.droidnova.notificationhistory.presentation.screens.conversations

import com.droidnova.notificationhistory.utils.launchSafely
import android.widget.Toast
import androidx.compose.material.icons.outlined.Wallpaper
import com.droidnova.notificationhistory.data.model.BubbleColor
import com.droidnova.notificationhistory.data.model.ChatLook
import com.droidnova.notificationhistory.data.model.senderLabel
import androidx.compose.foundation.combinedClickable
import androidx.compose.ui.semantics.selected
import com.droidnova.notificationhistory.presentation.components.SelectionTopBar
import androidx.activity.compose.BackHandler
import androidx.annotation.StringRes
import androidx.compose.material.icons.automirrored.outlined.Reply
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Search
import androidx.compose.runtime.produceState
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.vector.ImageVector
import com.droidnova.notificationhistory.presentation.navigation.Screens
import com.droidnova.notificationhistory.presentation.screens.history.InlineSearchField
import kotlinx.coroutines.delay
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.ripple
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import com.droidnova.notificationhistory.presentation.components.CountPill
import com.droidnova.notificationhistory.presentation.components.MessageMedia
import com.droidnova.notificationhistory.presentation.components.ScreenTopBar
import com.droidnova.notificationhistory.presentation.components.TimeSheet
import com.droidnova.notificationhistory.presentation.components.appearIn
import com.droidnova.notificationhistory.presentation.components.formatReminderTime
import com.droidnova.notificationhistory.presentation.components.pressScale
import com.droidnova.notificationhistory.presentation.components.tileColor
import com.droidnova.notificationhistory.presentation.components.tintedCardColor
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.semantics.Role
import com.droidnova.notificationhistory.presentation.components.CrownBadge
import com.droidnova.notificationhistory.presentation.dialogs.PremiumUpsell
import androidx.navigation.NavController
import com.droidnova.notificationhistory.MainViewModel
import com.droidnova.notificationhistory.R
import com.droidnova.notificationhistory.data.model.ConversationModel
import com.droidnova.notificationhistory.data.model.NotificationModel
import com.droidnova.notificationhistory.presentation.components.AppCardDefaults
import com.droidnova.notificationhistory.presentation.components.GroupRowGap
import com.droidnova.notificationhistory.presentation.components.groupedShape
import com.droidnova.notificationhistory.presentation.ui.theme.Dimens
import androidx.compose.material3.Surface
import androidx.compose.ui.graphics.Shape
import com.droidnova.notificationhistory.presentation.components.DeleteConfirmationDialog
import com.droidnova.notificationhistory.presentation.components.EmptyState
import com.droidnova.notificationhistory.presentation.components.HistoryAppIcon
import com.droidnova.notificationhistory.presentation.components.HistoryEmptyState
import com.droidnova.notificationhistory.presentation.components.HistoryLoadingState
import com.droidnova.notificationhistory.presentation.components.NotificationActionSheet
import com.droidnova.notificationhistory.presentation.components.NotificationDetailsDialog
import com.droidnova.notificationhistory.presentation.ui.theme.ScreenListContentPadding
import com.droidnova.notificationhistory.presentation.ui.theme.listItemPadding
import com.droidnova.notificationhistory.service.ScheduledMessage
import com.droidnova.notificationhistory.service.ScheduledMessages
import com.droidnova.notificationhistory.utils.about_utils.IntentUtil
import com.droidnova.notificationhistory.utils.MessageCard
import com.droidnova.notificationhistory.utils.PhotoShare
import com.droidnova.notificationhistory.utils.toReadableShareText
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.launch
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.PictureAsPdf
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledIconButton
import com.droidnova.notificationhistory.data.backup.ChatPdf
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

private const val LOAD_MORE_THRESHOLD = 5

@Composable
fun ConversationListContent(
    mainViewModel: MainViewModel,
    searchQuery: String,
    hasActiveFilters: Boolean,
    onConversationClick: (ConversationModel) -> Unit,
    /** Chats chosen by long press; while there are any, a tap chooses too. */
    selectedKeys: Set<String>,
    onToggleSelected: (String) -> Unit,
    modifier: Modifier = Modifier,
    onClearSearch: (() -> Unit)? = null,
    onClearFilters: (() -> Unit)? = null
) {
    val state by mainViewModel.conversationList.collectAsStateWithLifecycle()
    val listState = rememberLazyListState()
    val conversations = state.conversations
    val canLoadMore = !state.endReached && !state.isLoadingMore

    val currentCanLoadMore by rememberUpdatedState(canLoadMore)
    val currentSize by rememberUpdatedState(conversations.size)
    LaunchedEffect(listState) {
        snapshotFlow {
            val lastVisible = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index
            currentCanLoadMore && currentSize > 0 && lastVisible != null &&
                lastVisible >= currentSize - LOAD_MORE_THRESHOLD
        }
            .distinctUntilChanged()
            .filter { it }
            .collect { mainViewModel.loadMoreConversations() }
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        state = listState,
        contentPadding = ScreenListContentPadding
    ) {
        if (conversations.isEmpty()) {
            item(key = "conversation-state") {
                if (!state.hasLoaded) {
                    HistoryLoadingState(Modifier.fillParentMaxSize())
                } else {
                    when {
                        searchQuery.isNotBlank() -> EmptyState(
                            title = stringResource(R.string.conversations_empty_search),
                            modifier = Modifier.fillParentMaxSize(),
                            actionLabel = onClearSearch?.let {
                                stringResource(R.string.content_description_clear_search)
                            },
                            onAction = onClearSearch
                        )
                        hasActiveFilters -> EmptyState(
                            title = stringResource(R.string.conversations_empty_filters),
                            modifier = Modifier.fillParentMaxSize(),
                            actionLabel = onClearFilters?.let {
                                stringResource(R.string.history_clear_filters)
                            },
                            onAction = onClearFilters
                        )
                        else -> EmptyState(
                            title = stringResource(R.string.conversations_empty),
                            modifier = Modifier.fillParentMaxSize()
                        )
                    }
                }
            }
        } else {
            itemsIndexed(conversations, key = { _, item -> item.conversationKey }) { index, conversation ->
                ConversationRow(
                    modifier = Modifier.animateItem(),
                    conversation = conversation,
                    onClick = {
                        if (selectedKeys.isEmpty()) onConversationClick(conversation)
                        else onToggleSelected(conversation.conversationKey)
                    },
                    onLongClick = { onToggleSelected(conversation.conversationKey) },
                    selected = conversation.conversationKey in selectedKeys,
                    shape = groupedShape(index, conversations.size)
                )
            }
            if (state.isLoadingMore) {
                item(key = "conversation-loading") {
                    LoadingMoreIndicator()
                }
            }
        }
    }
}

/** Two lines: who + when, then the latest message and how many messages there are. */
@Composable
private fun ConversationRow(
    conversation: ConversationModel,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    selected: Boolean,
    shape: Shape,
    modifier: Modifier = Modifier
) {
    val yesterdayLabel = stringResource(R.string.date_yesterday)
    val time = remember(conversation.latestReceivedAtEpoch, yesterdayLabel) {
        formatConversationTime(conversation.latestReceivedAtEpoch, yesterdayLabel)
    }
    val interaction = remember { MutableInteractionSource() }
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = Dimens.ScreenHorizontal, vertical = GroupRowGap / 2)
            .pressScale(interaction, 0.98f)
            .clip(shape)
            .combinedClickable(
                interactionSource = interaction,
                indication = ripple(),
                onLongClick = onLongClick,
                onClick = onClick
            )
            .semantics { this.selected = selected },
        shape = shape,
        color = if (selected) MaterialTheme.colorScheme.primaryContainer else AppCardDefaults.containerColor()
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            AppIconTile(
                packageName = conversation.packageName,
                contentDescription = conversation.appName.ifBlank { conversation.packageName }
            )
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = conversation.title,
                        modifier = Modifier.weight(1f),
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = time,
                        modifier = Modifier.padding(start = 8.dp),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = conversation.latestMessage.replace('\n', ' '),
                        modifier = Modifier.weight(1f),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (conversation.messageCount > 1) {
                        CountPill(
                            count = conversation.messageCount,
                            modifier = Modifier.padding(start = 8.dp)
                        )
                    }
                }
            }
        }
    }
}

/** The app's launcher icon on a small rounded tile, like the rows in History. */
@Composable
private fun AppIconTile(
    packageName: String?,
    contentDescription: String?,
    size: Dp = 40.dp
) {
    Box(
        modifier = Modifier
            .size(size)
            .clip(RoundedCornerShape(Dimens.TileCornerRadius))
            .background(tileColor()),
        contentAlignment = Alignment.Center
    ) {
        HistoryAppIcon(
            packageName = packageName,
            size = size * 0.75f,
            contentDescription = contentDescription
        )
    }
}

/** A thin rounded progress line for "loading more", inset like the cards. */
@Composable
private fun LoadingMoreIndicator() {
    LinearProgressIndicator(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = Dimens.ScreenHorizontal + 24.dp, vertical = 14.dp)
            .clip(RoundedCornerShape(50)),
        trackColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)
    )
}

private const val PDF_TYPE = "application/pdf"
private val IMAGES_ONLY = PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)

/** Waits for a pause in typing before searching. */
private const val SEARCH_DELAY_MS = 200L

/** The chat's three-dot menu. */
@Composable
private fun ChatMenu(
    isPremium: Boolean,
    onSearch: () -> Unit,
    onSavePdf: () -> Unit,
    /** Whether this person gets the auto reply; null where there is none (groups, other apps). */
    autoReplyOn: Boolean?,
    onAutoReply: () -> Unit,
    onWallpaper: () -> Unit,
    onClear: () -> Unit
) {
    var open by remember { mutableStateOf(false) }

    @Composable
    fun Item(@StringRes label: Int, icon: ImageVector, trailing: (@Composable () -> Unit)? = null, onClick: () -> Unit) =
        DropdownMenuItem(
            text = { Text(stringResource(label)) },
            leadingIcon = { Icon(icon, contentDescription = null) },
            trailingIcon = trailing,
            onClick = {
                open = false
                onClick()
            }
        )

    val crown: (@Composable () -> Unit)? = if (isPremium) null else ({ CrownBadge(size = 28.dp) })
    Box {
        IconButton(onClick = { open = true }) {
            Icon(Icons.Filled.MoreVert, contentDescription = stringResource(R.string.content_description_menu))
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            Item(R.string.content_description_search, Icons.Outlined.Search, onClick = onSearch)
            if (autoReplyOn != null) {
                Item(
                    R.string.chat_auto_reply,
                    Icons.AutoMirrored.Outlined.Reply,
                    trailing = crown ?: {
                        Text(
                            stringResource(if (autoReplyOn) R.string.settings_value_on else R.string.settings_value_off),
                            color = if (autoReplyOn) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    },
                    onClick = onAutoReply
                )
            }
            Item(R.string.chat_pdf_save, Icons.Outlined.PictureAsPdf, trailing = crown, onClick = onSavePdf)
            Item(R.string.chat_wallpaper, Icons.Outlined.Wallpaper, onClick = onWallpaper)
            Item(R.string.chat_clear, Icons.Outlined.DeleteOutline, onClick = onClear)
        }
    }
}

private sealed interface TimelineRow {
    val key: String

    data class DateHeader(val date: LocalDate) : TimelineRow {
        override val key: String get() = "date-${date.toEpochDay()}"
    }

    data class Message(val notification: NotificationModel) : TimelineRow {
        override val key: String get() = "message-${notification.id}"
    }
}

/**
 * Builds rows for a reversed list (index 0 = newest at the bottom). Each date header follows the
 * oldest loaded message of its day so it renders above that day's messages.
 */
private fun buildTimelineRows(newestFirst: List<NotificationModel>, zoneId: ZoneId): List<TimelineRow> {
    val rows = ArrayList<TimelineRow>(newestFirst.size + 8)
    newestFirst.forEachIndexed { index, notification ->
        rows += TimelineRow.Message(notification)
        val date = notification.receivedAtEpoch.toLocalDate(zoneId)
        val older = newestFirst.getOrNull(index + 1)
        if (older == null || older.receivedAtEpoch.toLocalDate(zoneId) != date) {
            rows += TimelineRow.DateHeader(date)
        }
    }
    return rows
}

@Composable
fun ConversationDetailScreen(
    mainViewModel: MainViewModel,
    conversationKey: String,
    navController: NavController
) {
    val context = LocalContext.current
    val state by remember(conversationKey) {
        mainViewModel.conversationDetailState(conversationKey)
    }.collectAsStateWithLifecycle()
    DisposableEffect(conversationKey) {
        onDispose { mainViewModel.releaseConversationDetail(conversationKey) }
    }
    val listState = rememberLazyListState()
    val zoneId = remember { ZoneId.systemDefault() }
    val rows = remember(state.messages) { buildTimelineRows(state.messages, zoneId) }
    var selectedNotification by remember { mutableStateOf<NotificationModel?>(null) }
    var showDetailsDialog by remember { mutableStateOf<NotificationModel?>(null) }
    var showDeleteConfirmDialog by remember { mutableStateOf<NotificationModel?>(null) }

    val replyTarget by remember(conversationKey) {
        mainViewModel.conversationReplyTarget(conversationKey)
    }.collectAsStateWithLifecycle(initialValue = null)
    // While replying is locked, a crowned bar opens the Premium sheet instead.
    val isPremium by mainViewModel.isPremium.collectAsStateWithLifecycle()
    var showPremium by remember { mutableStateOf(false) }
    val replyUnlocked = isReplyUnlocked(isPremium)
    val canReply = replyTarget != null && replyUnlocked
    var replyText by rememberSaveable(conversationKey) { mutableStateOf("") }
    val pendingReplies by mainViewModel.pendingReplies.collectAsStateWithLifecycle()
    val pendingReply = pendingReplies[conversationKey]
    val savedQuickReplies by mainViewModel.quickReplies.collectAsStateWithLifecycle()
    val quickReplies = savedQuickReplies ?: stringArrayResource(R.array.quick_replies).toList()
    var editingQuickReplies by rememberSaveable { mutableStateOf(false) }
    val scheduled by remember(conversationKey) {
        ScheduledMessages.observe(context, conversationKey)
    }.collectAsStateWithLifecycle(initialValue = null)
    var pickingTime by rememberSaveable { mutableStateOf(false) }
    val outgoingTitle = stringResource(R.string.conversation_reply_you)
    // Anything typed since stays, after the text that comes back.
    val restoreTyped = { reply: PendingReply ->
        if (reply.typed) replyText = if (replyText.isBlank()) reply.text else reply.text + " " + replyText
    }
    val sendReply = { reply: PendingReply ->
        mainViewModel.queueConversationReply(conversationKey, reply) { restoreTyped(reply) }
        if (reply.typed) replyText = ""
    }
    // Saved, as the app may be closed while the photo picker is open.
    var photoAppPackage by rememberSaveable { mutableStateOf("") }
    // A quick double tap must not open two pickers and send the photo twice.
    var pickingPhoto by remember { mutableStateOf(false) }
    var photoProblem by rememberSaveable { mutableStateOf<PhotoUse?>(null) }
    val scope = rememberCoroutineScope()
    val photoPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { photo ->
        pickingPhoto = false
        if (photo == null) return@rememberLauncherForActivityResult
        scope.launch {
            when (PhotoShare.send(context, photo, photoAppPackage)) {
                PhotoShare.Result.OPENED ->
                    Toast.makeText(context, R.string.photo_choose_chat, Toast.LENGTH_LONG).show()
                PhotoShare.Result.PHOTO_UNREADABLE -> photoProblem = PhotoUse.SEND
                PhotoShare.Result.APP_NOT_OPENED ->
                    Toast.makeText(context, R.string.photo_send_failed, Toast.LENGTH_LONG).show()
            }
        }
    }
    val pickPhotoToSend = {
        if (!pickingPhoto) {
            photoAppPackage = state.packageName
            pickingPhoto = photoPicker.launchSafely(context, IMAGES_ONLY)
        }
    }
    // Null while the search field is closed.
    var searchQuery by rememberSaveable(conversationKey) { mutableStateOf<String?>(null) }
    val searchFocus = remember { FocusRequester() }
    val found by produceState<List<TimelineRow>?>(null, searchQuery, state.messages) {
        val query = searchQuery?.trim().orEmpty()
        if (query.isEmpty()) {
            value = null
        } else {
            delay(SEARCH_DELAY_MS)
            value = buildTimelineRows(mainViewModel.searchConversation(conversationKey, query), zoneId)
        }
    }
    BackHandler(enabled = searchQuery != null) { searchQuery = null }
    // Messages chosen by long press; while there are any, a tap chooses too.
    var selectedIds by remember(conversationKey) { mutableStateOf(emptySet<Long>()) }
    var askDeleteSelected by remember { mutableStateOf(false) }
    val toggleSelected = { id: Long -> selectedIds = if (id in selectedIds) selectedIds - id else selectedIds + id }
    BackHandler(enabled = selectedIds.isNotEmpty()) { selectedIds = emptySet() }
    var askClear by rememberSaveable { mutableStateOf(false) }
    val autoReply by mainViewModel.autoReply.collectAsStateWithLifecycle()
    val canAutoReply by produceState(false, conversationKey) { value = mainViewModel.canAutoReply(conversationKey) }
    val autoReplyOn = isPremium && autoReply?.let { it.enabled && it.allows(conversationKey) } == true
    val toggleAutoReply = {
        val turnOn = !autoReplyOn
        val name = state.title
        mainViewModel.setAutoReplyFor(conversationKey, name, turnOn) { enabled ->
            if (turnOn && !enabled) {
                // Off, with other people chosen: the user turns it on there, seeing who gets it.
                navController.navigate(Screens.AutoReply.route)
            } else {
                val message = if (turnOn) R.string.chat_auto_reply_on else R.string.chat_auto_reply_off
                Toast.makeText(context, context.getString(message, name), Toast.LENGTH_SHORT).show()
            }
        }
    }
    val pdfSaver = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(PDF_TYPE)) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        mainViewModel.exportChatPdf(uri, conversationKey, outgoingTitle) { result ->
            val message = if (result.isSuccess) R.string.chat_pdf_saved else R.string.transfer_failed
            Toast.makeText(context, message, Toast.LENGTH_LONG).show()
            // Shown right away when the phone has something to show it with.
            if (result.isSuccess) IntentUtil.viewDocument(context, uri, PDF_TYPE)
        }
    }
    var choosingWallpaper by rememberSaveable { mutableStateOf(false) }
    val chatLooks by mainViewModel.chatLooks.collectAsStateWithLifecycle()
    val look = chatLooks?.of(conversationKey, isPremium) ?: ChatLook()
    // The chat's key while it has its own look, so changes stay with it.
    val ownChat = conversationKey.takeIf { chatLooks?.hasOwn(it, isPremium) == true }
    val wallpaperPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { photo ->
        if (photo != null) {
            mainViewModel.setChatPhoto(photo, look, ownChat) { photoProblem = PhotoUse.WALLPAPER }
        }
    }
    val canSendPhoto = remember(state.packageName) { PhotoShare.canSendTo(context, state.packageName) }
    val newestIncomingId = state.messages.firstOrNull { it.title != outgoingTitle }?.id

    val timelineRow: @Composable (TimelineRow) -> Unit = { row ->
        when (row) {
            is TimelineRow.DateHeader -> TimelineDateHeader(row.date)
            is TimelineRow.Message -> TimelineMessage(
                notification = row.notification,
                conversationTitle = state.title,
                isOutgoing = row.notification.title == outgoingTitle,
                selected = row.notification.id in selectedIds,
                bubble = look.bubbleColor,
                onClick = {
                    if (selectedIds.isEmpty()) selectedNotification = row.notification else toggleSelected(row.notification.id)
                },
                onLongClick = { toggleSelected(row.notification.id) }
            )
        }
    }

    val canLoadOlder = !state.endReached && !state.isLoadingMore
    val currentCanLoadOlder by rememberUpdatedState(canLoadOlder)
    val currentRowCount by rememberUpdatedState(rows.size)
    LaunchedEffect(listState, conversationKey) {
        // Reversed layout: the highest visible index is the oldest message at the top.
        snapshotFlow {
            val topVisible = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index
            currentCanLoadOlder && currentRowCount > 0 && topVisible != null &&
                topVisible >= currentRowCount - LOAD_MORE_THRESHOLD
        }
            .distinctUntilChanged()
            .filter { it }
            .collect { mainViewModel.loadOlderConversationMessages(conversationKey) }
    }

    // Keep following new messages when the reader is already at the latest one.
    val newestId = state.messages.firstOrNull()?.id
    LaunchedEffect(newestId) {
        if (newestId != null && listState.firstVisibleItemIndex <= 1) {
            listState.scrollToItem(0)
        }
    }

    // Notes such as "No search results" stay on the plain background, where they can be read.
    val showWallpaper = look.wallpaper.isNotEmpty() && rows.isNotEmpty() && found?.isEmpty() != true
    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        // Behind the whole screen, so it doesn't move when the keyboard opens.
        if (showWallpaper) ChatBackground(look)
        Scaffold(
            topBar = {
                Column {
                    if (selectedIds.isNotEmpty()) SelectionTopBar(
                        count = selectedIds.size,
                        onCancel = { selectedIds = emptySet() },
                        onSelectAll = {
                            val results = found
                            if (results != null) {
                                selectedIds = results.filterIsInstance<TimelineRow.Message>().mapTo(HashSet()) { it.notification.id }
                            } else {
                                scope.launch { selectedIds = mainViewModel.conversationMessageIds(conversationKey) }
                            }
                        },
                        onDelete = { askDeleteSelected = true }
                    ) else ScreenTopBar(
                        title = state.title,
                        subtitle = state.appName.takeIf { it.isNotBlank() },
                        onBack = { if (searchQuery != null) searchQuery = null else navController.popBackStack() },
                        actions = {
                            AppIconTile(
                                packageName = state.packageName.ifBlank { null },
                                contentDescription = null,
                                size = 36.dp
                            )
                            if (state.messages.isEmpty()) {
                                Spacer(Modifier.width(12.dp))
                            } else {
                                ChatMenu(
                                    isPremium = isPremium,
                                    onSearch = { if (searchQuery == null) searchQuery = "" },
                                    onSavePdf = {
                                        if (!isPremium) {
                                            showPremium = true
                                        } else {
                                            runCatching { pdfSaver.launch(ChatPdf.fileName(state.title)) }.onFailure {
                                                Toast.makeText(context, R.string.transfer_failed, Toast.LENGTH_LONG).show()
                                            }
                                        }
                                    },
                                    autoReplyOn = autoReplyOn.takeIf { canAutoReply },
                                    onAutoReply = { if (isPremium) toggleAutoReply() else showPremium = true },
                                    onWallpaper = { choosingWallpaper = true },
                                    onClear = { askClear = true }
                                )
                            }
                        }
                    )
                    searchQuery?.let { query ->
                        InlineSearchField(
                            query = query,
                            hint = R.string.chat_search_hint,
                            focusRequester = searchFocus,
                            onQueryChange = { searchQuery = it },
                            onClear = { searchQuery = "" }
                        )
                        LaunchedEffect(Unit) { searchFocus.requestFocus() }
                    }
                }
            },
            bottomBar = {
                if (searchQuery != null) {
                    // Results need the room; replying waits until the search is closed.
                    Spacer(Modifier.imePadding().navigationBarsPadding())
                } else if (replyUnlocked) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(MaterialTheme.colorScheme.background)
                            .imePadding()
                            .navigationBarsPadding()
                    ) {
                        if (pendingReply != null) {
                            PendingReplyRow(
                                text = pendingReply.text,
                                onUndo = {
                                    mainViewModel.undoConversationReply(conversationKey)?.let(restoreTyped)
                                }
                            )
                        } else if (canReply) {
                            QuickReplyRow(
                                replies = quickReplies,
                                onReplyLater = newestIncomingId?.let { id ->
                                    { text -> sendReply(PendingReply(text, typed = false, remindId = id)) }
                                },
                                onReply = { sendReply(PendingReply(it, typed = false)) },
                                onEdit = { editingQuickReplies = true }
                            )
                        }
                        scheduled?.let { message ->
                            ScheduledRow(
                                text = message.text,
                                time = formatReminderTime(context, message.at),
                                onCancel = {
                                    ScheduledMessages.cancel(context, conversationKey)?.let {
                                        restoreTyped(PendingReply(it.text, typed = true))
                                    }
                                }
                            )
                        }
                        ReplyBar(
                            text = replyText,
                            onTextChange = { replyText = it },
                            enabled = canReply,
                            isSending = pendingReply != null,
                            onSend = { sendReply(PendingReply(replyText.trim(), typed = true)) },
                            // One waiting message per chat; the row above takes it back.
                            onSchedule = if (scheduled == null && state.packageName.isNotBlank()) {
                                { if (ScheduledMessages.canAdd(context, isPremium)) pickingTime = true else showPremium = true }
                            } else {
                                null
                            },
                            onPhoto = if (canSendPhoto) {
                                pickPhotoToSend
                            } else {
                                null
                            }
                        )
                    }
                } else {
                    LockedReplyBar(
                        onClick = {
                            logReplyLocked(context, REPLY_SOURCE_CHAT)
                            showPremium = true
                        }
                    )
                }
            },
            containerColor = if (showWallpaper) Color.Transparent else MaterialTheme.colorScheme.background,
            // Named, as a transparent container would turn the text black.
            contentColor = MaterialTheme.colorScheme.onBackground,
            contentWindowInsets = WindowInsets(bottom = 4.dp)
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .padding(innerPadding)
                    .fillMaxSize()
            ) {
                when {
                    !state.hasLoaded -> HistoryLoadingState(Modifier.fillMaxSize())
                    rows.isEmpty() -> HistoryEmptyState(
                        message = stringResource(R.string.conversation_empty_messages),
                        modifier = Modifier.fillMaxSize()
                    )
                    found?.isEmpty() == true -> HistoryEmptyState(
                        message = stringResource(R.string.history_empty_search),
                        modifier = Modifier.fillMaxSize()
                    )
                    found != null -> LazyColumn(modifier = Modifier.fillMaxSize(), reverseLayout = true) {
                        items(found.orEmpty(), key = { it.key }, contentType = { it::class }) { row -> timelineRow(row) }
                    }
                    else -> LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        state = listState,
                        reverseLayout = true
                    ) {
                        items(rows, key = { it.key }, contentType = { it::class }) { row -> timelineRow(row) }
                        if (state.isLoadingMore) {
                            item(key = "timeline-loading") {
                                LoadingMoreIndicator()
                            }
                        }
                    }
                }
            }
        }
    }

    PremiumUpsell(mainViewModel, visible = showPremium, onDismiss = { showPremium = false })

    if (pickingTime) {
        TimeSheet(
            title = stringResource(R.string.schedule_message),
            info = stringResource(R.string.schedule_info),
            offerLastTime = true,
            onPick = { at ->
                pickingTime = false
                val text = replyText.trim()
                if (text.isNotEmpty()) {
                    ScheduledMessages.set(
                        context, conversationKey, ScheduledMessage(text, at, state.packageName, state.title)
                    )
                    replyText = ""
                }
            },
            onDismiss = { pickingTime = false }
        )
    }

    if (choosingWallpaper) {
        ChatWallpaperSheet(
            look = look,
            onlyThisChat = ownChat != null,
            isPremium = isPremium,
            onLook = { mainViewModel.setChatLook(it, ownChat) },
            onPickPhoto = { wallpaperPicker.launchSafely(context, IMAGES_ONLY) },
            onOnlyThisChat = { only -> mainViewModel.setChatLook(look.takeIf { only }, conversationKey) },
            onPremium = {
                choosingWallpaper = false
                showPremium = true
            },
            onDismiss = { choosingWallpaper = false }
        )
    }

    photoProblem?.let { use ->
        PhotoProblemDialog(
            onChooseAnother = {
                photoProblem = null
                if (use == PhotoUse.SEND) pickPhotoToSend() else wallpaperPicker.launchSafely(context, IMAGES_ONLY)
            },
            onDismiss = { photoProblem = null }
        )
    }

    if (askDeleteSelected && selectedIds.isNotEmpty()) {
        DeleteConfirmationDialog(
            message = stringResource(R.string.chat_clear_text, state.appName),
            onConfirm = {
                mainViewModel.moveNotificationsToTrash(selectedIds)
                selectedIds = emptySet()
                askDeleteSelected = false
            },
            onDismiss = { askDeleteSelected = false }
        )
    }

    if (askClear) {
        DeleteConfirmationDialog(
            title = stringResource(R.string.chat_clear_question),
            message = stringResource(R.string.chat_clear_text, state.appName),
            onConfirm = {
                askClear = false
                mainViewModel.clearConversations(setOf(conversationKey))
                Toast.makeText(context, R.string.keyword_match_trashed, Toast.LENGTH_SHORT).show()
                navController.popBackStack()
            },
            onDismiss = { askClear = false }
        )
    }

    if (editingQuickReplies) {
        QuickReplyEditor(
            replies = quickReplies,
            onChange = mainViewModel::setQuickReplies,
            onDismiss = { editingQuickReplies = false }
        )
    }

    showDetailsDialog?.let { notification ->
        NotificationDetailsDialog(
            notification = notification,
            onDismiss = { showDetailsDialog = null },
            mainViewModel = mainViewModel
        )
    }

    showDeleteConfirmDialog?.let { notification ->
        DeleteConfirmationDialog(
            onConfirm = {
                mainViewModel.moveNotificationToTrash(notification)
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
            isArchived = notification.isArchived
        )
    }
}

@Composable
private fun TimelineDateHeader(date: LocalDate) {
    val today = LocalDate.now()
    val label = when (date) {
        today -> stringResource(R.string.date_today)
        today.minusDays(1) -> stringResource(R.string.date_yesterday)
        else -> remember(date) { date.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)) }
    }
    // A centered pill between days, like a messaging app.
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp)
            .semantics { heading() },
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            modifier = Modifier
                .clip(RoundedCornerShape(50))
                .background(tintedCardColor())
                .padding(horizontal = 12.dp, vertical = 4.dp),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1
        )
    }
}

@Composable
private fun TimelineMessage(
    notification: NotificationModel,
    conversationTitle: String,
    isOutgoing: Boolean,
    selected: Boolean,
    /** The user's color for received messages; null = the app's own. */
    bubble: BubbleColor?,
    onClick: () -> Unit,
    onLongClick: () -> Unit
) {
    val time = remember(notification.receivedAtEpoch) {
        Instant.ofEpochMilli(notification.receivedAtEpoch)
            .atZone(ZoneId.systemDefault())
            .format(DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT))
    }
    val subtitle = if (isOutgoing) null else senderLabel(notification.title, conversationTitle)
    // A chat bubble: as wide as its text needs, sender on top, time tucked in the corner.
    // Replies sent from here sit on the right with the corner mirrored, like a messaging app.
    val interaction = remember { MutableInteractionSource() }
    val bubbleShape = if (isOutgoing) {
        RoundedCornerShape(topStart = 20.dp, topEnd = 6.dp, bottomEnd = 20.dp, bottomStart = 20.dp)
    } else {
        RoundedCornerShape(topStart = 6.dp, topEnd = 20.dp, bottomEnd = 20.dp, bottomStart = 20.dp)
    }
    val bubbleColor = if (isOutgoing) MaterialTheme.colorScheme.primaryContainer else bubble?.color() ?: tintedCardColor()
    // Deleted messages look like any other here; only the Deleted messages screen marks them.
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.22f) else Color.Transparent)
            .padding(horizontal = Dimens.ScreenHorizontal, vertical = 3.dp)
            .appearIn(0),
        horizontalArrangement = if (isOutgoing) Arrangement.End else Arrangement.Start
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 320.dp)
                .pressScale(interaction, 0.97f)
                .clip(bubbleShape)
                .background(bubbleColor)
                .combinedClickable(
                    interactionSource = interaction,
                    indication = ripple(),
                    onLongClick = onLongClick,
                    onClick = onClick
                )
                .semantics { this.selected = selected }
                .padding(horizontal = 12.dp, vertical = 7.dp)
        ) {
            if (subtitle != null) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            MessageMedia(notification, Modifier.padding(top = 2.dp, bottom = 4.dp))
            Text(
                text = notification.text.ifBlank { notification.title },
                style = MaterialTheme.typography.bodyMedium,
                color = if (isOutgoing) MaterialTheme.colorScheme.onPrimaryContainer else Color.Unspecified
            )
            Text(
                text = if (notification.editedAtEpoch != null) {
                    stringResource(R.string.message_edited_time, time)
                } else {
                    time
                },
                modifier = Modifier.align(Alignment.End),
                style = MaterialTheme.typography.labelSmall,
                color = if (isOutgoing) {
                    MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.7f)
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                }
            )
        }
    }
}

/**
 * Types a reply that goes out through the chat notification's own "Reply" action. While no such
 * notification is shown there is nothing to send through, and the text can only be scheduled.
 */
@Composable
private fun ReplyBar(
    text: String,
    onTextChange: (String) -> Unit,
    enabled: Boolean,
    isSending: Boolean,
    onSend: () -> Unit,
    /** Null while a message is already waiting in this chat. */
    onSchedule: (() -> Unit)?,
    /** Works without a live notification too; null hides the button (the app takes no photos). */
    onPhoto: (() -> Unit)?
) {
    val canSend = enabled && !isSending && text.isNotBlank()
    TextField(
        value = text,
        onValueChange = onTextChange,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = Dimens.ScreenHorizontal, vertical = 8.dp),
        enabled = enabled || onSchedule != null,
        maxLines = 4,
        shape = RoundedCornerShape(24.dp),
        placeholder = {
            Text(
                text = stringResource(
                    when {
                        enabled -> R.string.conversation_reply_hint
                        onSchedule != null -> R.string.schedule_hint
                        else -> R.string.conversation_reply_unavailable
                    }
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        },
        keyboardOptions = KeyboardOptions(
            capitalization = KeyboardCapitalization.Sentences,
            imeAction = ImeAction.Send
        ),
        keyboardActions = KeyboardActions(onSend = { if (canSend) onSend() }),
        colors = TextFieldDefaults.colors(
            focusedContainerColor = tintedCardColor(),
            unfocusedContainerColor = tintedCardColor(),
            disabledContainerColor = tintedCardColor(),
            focusedIndicatorColor = Color.Transparent,
            unfocusedIndicatorColor = Color.Transparent,
            disabledIndicatorColor = Color.Transparent,
        ),
        leadingIcon = onPhoto?.let {
            {
                IconButton(onClick = it) {
                    Icon(
                        Icons.Outlined.Image,
                        contentDescription = stringResource(R.string.photo_send),
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
            }
        },
        trailingIcon = {
            Row {
                if (onSchedule != null) {
                    IconButton(onClick = onSchedule, enabled = !isSending && text.isNotBlank()) {
                        Icon(
                            Icons.Outlined.Schedule,
                            contentDescription = stringResource(R.string.schedule_message)
                        )
                    }
                }
                FilledIconButton(
                    onClick = onSend,
                    enabled = canSend,
                    modifier = Modifier.padding(end = 4.dp),
                    colors = IconButtonDefaults.filledIconButtonColors()
                ) {
                    Icon(
                        Icons.AutoMirrored.Filled.Send,
                        contentDescription = stringResource(R.string.conversation_reply_send)
                    )
                }
            }
        }
    )
}

/**
 * The reply bar for free users: same place and shape as [ReplyBar], but one tap target with a
 * crown that opens the Premium sheet instead of a text field.
 */
@Composable
private fun LockedReplyBar(onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.background)
            .navigationBarsPadding()
            .padding(horizontal = Dimens.ScreenHorizontal, vertical = 8.dp)
            .clip(RoundedCornerShape(24.dp))
            .background(tintedCardColor())
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        CrownBadge(size = 24.dp)
        Spacer(Modifier.width(10.dp))
        Text(
            text = stringResource(R.string.conversation_reply_premium),
            modifier = Modifier.weight(1f),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

private fun Long.toLocalDate(zoneId: ZoneId): LocalDate =
    Instant.ofEpochMilli(this).atZone(zoneId).toLocalDate()

/** Time for today's messages, [yesterdayLabel] for yesterday, otherwise a short date. */
private fun formatConversationTime(epochMillis: Long, yesterdayLabel: String): String {
    val zoneId = ZoneId.systemDefault()
    val dateTime = Instant.ofEpochMilli(epochMillis).atZone(zoneId)
    val today = LocalDate.now(zoneId)
    return when (dateTime.toLocalDate()) {
        today -> dateTime.format(DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT))
        today.minusDays(1) -> yesterdayLabel
        else -> dateTime.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.SHORT))
    }
}
