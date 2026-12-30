package com.droidnova.notificationhistory.presentation.screens.deleted

import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Search
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.WorkspacePremium
import androidx.compose.material.icons.outlined.DeleteForever
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material3.IconButton
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.TextButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.droidnova.notificationhistory.MainViewModel
import com.droidnova.notificationhistory.R
import com.droidnova.notificationhistory.data.mapper.toReadableTime
import com.droidnova.notificationhistory.data.model.NotificationModel
import com.droidnova.notificationhistory.presentation.components.EmptyState
import com.droidnova.notificationhistory.presentation.components.GroupRowGap
import com.droidnova.notificationhistory.presentation.components.HistoryLoadingState
import com.droidnova.notificationhistory.presentation.components.MessageMedia
import com.droidnova.notificationhistory.presentation.components.NotificationDetailsDialog
import com.droidnova.notificationhistory.presentation.components.NotificationHistoryCard
import androidx.activity.compose.BackHandler
import androidx.compose.material.icons.automirrored.outlined.Undo
import androidx.compose.runtime.LaunchedEffect
import com.droidnova.notificationhistory.presentation.components.DeleteConfirmationDialog
import com.droidnova.notificationhistory.presentation.components.ScreenTopBar
import com.droidnova.notificationhistory.presentation.components.SelectionTopBar
import com.droidnova.notificationhistory.presentation.components.appearIn
import com.droidnova.notificationhistory.presentation.components.groupedShape
import com.droidnova.notificationhistory.presentation.components.tintedCardColor
import com.droidnova.notificationhistory.presentation.dialogs.PremiumUpsell
import com.droidnova.notificationhistory.presentation.ui.theme.Dimens

/**
 * Messages their senders deleted, recovered from the notification that showed them. Recovery
 * runs for everyone; without Premium the list shows who and when, but the text stays locked,
 * which is the strongest reason to upgrade. A search box and sender chips narrow the list.
 * A long press selects messages; deleting them clears this list only, never History or Photos,
 * and clearing those never empties this one.
 */
@Composable
fun DeletedMessagesScreen(navController: NavController, mainViewModel: MainViewModel) {
    val deleted by mainViewModel.deletedMessages.collectAsState()
    val isPremium by mainViewModel.isPremium.collectAsState()
    var showPremium by remember { mutableStateOf(false) }
    var openedId by rememberSaveable { mutableStateOf<Long?>(null) }
    var notDeletedId by rememberSaveable { mutableStateOf<Long?>(null) }
    var confirmClearAll by rememberSaveable { mutableStateOf(false) }
    var selectedIds by remember { mutableStateOf(emptySet<Long>()) }
    var confirmDeleteSelected by remember { mutableStateOf(false) }
    val isSelecting = selectedIds.isNotEmpty()
    val lockedText = stringResource(R.string.deleted_locked_text)
    var query by rememberSaveable { mutableStateOf("") }
    var sender by rememberSaveable { mutableStateOf<String?>(null) }
    // Senders with the most deleted messages first, as filter chips.
    val senders = remember(deleted) {
        deleted.orEmpty().groupingBy { it.title }.eachCount().entries
            .filter { it.key.isNotBlank() }
            .sortedByDescending { it.value }
            .map { it.key }
            .take(12)
    }
    // Free users search by sender and app only: their message text is locked.
    val shownRows = remember(deleted, query, sender, isPremium) {
        val q = query.trim()
        deleted?.filter { row ->
            (sender == null || row.title == sender) &&
                (q.isEmpty() || row.title.contains(q, true) || row.appName.contains(q, true) ||
                    (isPremium && row.text.contains(q, true)))
        }
    }

    // Only messages on screen can be selected: a new search or sender drops the hidden ones.
    LaunchedEffect(shownRows) {
        val shownIds = shownRows.orEmpty().mapTo(HashSet()) { it.id }
        selectedIds = selectedIds.filterTo(HashSet()) { it in shownIds }
    }
    BackHandler(enabled = isSelecting) { selectedIds = emptySet() }

    Scaffold(
        topBar = {
            if (isSelecting) SelectionTopBar(
                count = selectedIds.size,
                onCancel = { selectedIds = emptySet() },
                onSelectAll = { selectedIds = shownRows.orEmpty().mapTo(HashSet()) { it.id } },
                onDelete = { confirmDeleteSelected = true },
                extraActions = {
                    // One message: the user can say its sender never deleted it.
                    selectedIds.singleOrNull()?.let { id ->
                        IconButton(onClick = { notDeletedId = id }) {
                            Icon(
                                Icons.AutoMirrored.Outlined.Undo,
                                contentDescription = stringResource(R.string.deleted_not_deleted_title)
                            )
                        }
                    }
                }
            ) else ScreenTopBar(
                title = stringResource(R.string.deleted_title),
                onBack = { navController.popBackStack() },
                actions = {
                    if (!deleted.isNullOrEmpty()) {
                        IconButton(onClick = { confirmClearAll = true }) {
                            Icon(Icons.Outlined.DeleteSweep, contentDescription = stringResource(R.string.deleted_clear_all_title))
                        }
                    }
                }
            )
        },
        containerColor = MaterialTheme.colorScheme.background
    ) { padding ->
        val rows = deleted
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(bottom = 16.dp)
        ) {
            item(key = "intro") {
                IntroCard(
                    showWrongHint = !rows.isNullOrEmpty(),
                    modifier = Modifier.padding(horizontal = Dimens.ScreenHorizontal).appearIn(0)
                )
            }
            if (!isPremium && !rows.isNullOrEmpty()) {
                item(key = "unlock") {
                    Button(
                        onClick = { showPremium = true },
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = Dimens.ScreenHorizontal, vertical = 10.dp)
                            .height(48.dp)
                    ) {
                        Icon(Icons.Filled.WorkspacePremium, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text(pluralStringResource(R.plurals.deleted_unlock_button, rows.size, rows.size))
                    }
                }
            }
            if (!rows.isNullOrEmpty()) {
                item(key = "search") {
                    SearchAndSenders(
                        query = query,
                        onQueryChange = { query = it },
                        senders = senders,
                        selected = sender,
                        onSelect = { sender = if (sender == it) null else it },
                        modifier = Modifier.padding(top = 10.dp, bottom = 6.dp)
                    )
                }
            }
            val visible = shownRows
            when {
                rows == null -> item(key = "loading") { HistoryLoadingState(Modifier.padding(vertical = 48.dp)) }
                rows.isEmpty() -> item(key = "empty") {
                    EmptyState(
                        title = stringResource(R.string.deleted_empty_title),
                        icon = Icons.Outlined.DeleteForever,
                        modifier = Modifier.padding(top = 32.dp),
                        garden = true
                    )
                }
                visible.isNullOrEmpty() -> item(key = "no-match") {
                    EmptyState(
                        title = stringResource(R.string.deleted_no_match),
                        modifier = Modifier.padding(top = 24.dp)
                    )
                }
                else -> itemsIndexed(visible, key = { _, row -> row.id }) { index, row ->
                    // A deleted photo or voice note shows itself, not its "📷 Photo" text.
                    val media = isPremium && row.mediaPath != null
                    val selected = row.id in selectedIds
                    val toggle = {
                        selectedIds = if (selected) selectedIds - row.id else selectedIds + row.id
                    }
                    val shown = when {
                        !isPremium -> row.copy(text = lockedText)
                        media -> row.copy(text = mediaCaption(row.text))
                        else -> row
                    }
                    NotificationHistoryCard(
                        extraContent = if (media) {
                            { MessageMedia(row, Modifier.padding(top = 4.dp, bottom = 2.dp)) }
                        } else null,
                        modifier = Modifier.animateItem(),
                        notification = shown,
                        searchQuery = "",
                        footerText = row.deletedAtEpoch?.let {
                            stringResource(
                                if (row.deletedGuess) R.string.deleted_possibly_at else R.string.deleted_at,
                                it.toReadableTime()
                            )
                        },
                        onClick = {
                            when {
                                isSelecting -> toggle()
                                isPremium -> openedId = row.id
                                else -> showPremium = true
                            }
                        },
                        onLongClick = toggle,
                        selected = selected,
                        shape = groupedShape(index, visible.size),
                        spacing = GroupRowGap
                    )
                }
            }
        }
    }

    val opened: NotificationModel? = deleted?.firstOrNull { it.id == openedId }
    if (opened != null && isPremium) {
        NotificationDetailsDialog(notification = opened, onDismiss = { openedId = null }, mainViewModel = mainViewModel)
    }
    PremiumUpsell(mainViewModel, visible = showPremium, onDismiss = { showPremium = false })

    if (confirmDeleteSelected && isSelecting) {
        DeleteConfirmationDialog(
            message = stringResource(R.string.deleted_clear_all_text),
            confirmLabel = stringResource(R.string.delete),
            onConfirm = {
                mainViewModel.removeFromDeletedMessages(selectedIds)
                selectedIds = emptySet()
                confirmDeleteSelected = false
            },
            onDismiss = { confirmDeleteSelected = false }
        )
    }

    // Clears this list only; History, Trash and Photos keep theirs.
    if (confirmClearAll) {
        AlertDialog(
            onDismissRequest = { confirmClearAll = false },
            title = { Text(stringResource(R.string.deleted_clear_all_title)) },
            text = { Text(stringResource(R.string.deleted_clear_all_text)) },
            confirmButton = {
                TextButton(onClick = {
                    deleted?.map { it.id }?.toSet()?.let(mainViewModel::removeFromDeletedMessages)
                    confirmClearAll = false
                }) { Text(stringResource(R.string.delete)) }
            },
            dismissButton = {
                TextButton(onClick = { confirmClearAll = false }) { Text(stringResource(R.string.cancel)) }
            }
        )
    }

    // The user says this one was never deleted (often a chat they only read).
    notDeletedId?.let { id ->
        AlertDialog(
            onDismissRequest = { notDeletedId = null },
            title = { Text(stringResource(R.string.deleted_not_deleted_title)) },
            text = { Text(stringResource(R.string.deleted_not_deleted_text)) },
            confirmButton = {
                TextButton(onClick = {
                    mainViewModel.markNotDeleted(id)
                    notDeletedId = null
                    selectedIds = emptySet()
                }) { Text(stringResource(R.string.deleted_not_deleted_confirm)) }
            },
            dismissButton = {
                TextButton(onClick = { notDeletedId = null }) { Text(stringResource(R.string.cancel)) }
            }
        )
    }
}

private val MEDIA_EMOJI = Regex("^\\s*(📷|📸|🎤|🎙️?|🎵|🎧)\\s*")
private val MEDIA_PLACEHOLDERS = setOf("photo", "image", "voice message", "audio", "फ़ोटो", "फोटो", "वॉइस मैसेज", "ऑडियो")

/**
 * What to show beside a message's own photo or voice note: its caption, without the chat app's
 * "📷 Photo" / "🎤 Voice message" label (the media shows itself), or nothing when that is all.
 */
private fun mediaCaption(text: String): String {
    val rest = text.replace(MEDIA_EMOJI, "").trim()
    if (rest.isEmpty() || rest.lowercase() in MEDIA_PLACEHOLDERS) return ""
    // Voice notes carry only their length, such as "Voice message (0:07)".
    val lower = rest.lowercase()
    if (lower.startsWith("voice message") || lower.startsWith("sent a voice") || lower.startsWith("sent an audio")) return ""
    // Some WhatsApp versions say "Sent a photo" instead of "Photo".
    if (lower == "sent a photo" || lower == "sent an image" || lower == "sent a picture") return ""
    return rest
}

@Composable
private fun IntroCard(showWrongHint: Boolean, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(top = 4.dp)
            .clip(RoundedCornerShape(Dimens.CardCornerRadius))
            .background(tintedCardColor())
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(Icons.Outlined.Info, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.width(12.dp))
        Text(
            if (showWrongHint) {
                stringResource(R.string.deleted_intro) + "\n" + stringResource(R.string.deleted_wrong_hint)
            } else {
                stringResource(R.string.deleted_intro)
            },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

/** A rounded search box, then the senders as chips (tap again to clear) when there is more than one. */
@Composable
private fun SearchAndSenders(
    query: String,
    onQueryChange: (String) -> Unit,
    senders: List<String>,
    selected: String?,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier.fillMaxWidth()) {
        OutlinedTextField(
            value = query,
            onValueChange = onQueryChange,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = Dimens.ScreenHorizontal),
            placeholder = { Text(stringResource(R.string.deleted_search_hint)) },
            leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
            trailingIcon = {
                if (query.isNotEmpty()) {
                    IconButton(onClick = { onQueryChange("") }) {
                        Icon(Icons.Outlined.Close, contentDescription = stringResource(R.string.close))
                    }
                }
            },
            singleLine = true,
            shape = RoundedCornerShape(28.dp)
        )
        if (senders.size > 1) {
            LazyRow(
                modifier = Modifier.padding(top = 8.dp),
                contentPadding = PaddingValues(horizontal = Dimens.ScreenHorizontal),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(senders, key = { it }) { name ->
                    FilterChip(
                        selected = name == selected,
                        onClick = { onSelect(name) },
                        label = { Text(name, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                    )
                }
            }
        }
    }
}
