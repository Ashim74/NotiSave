package com.droidnova.notificationhistory.presentation.screens.alerts

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.ManageSearch
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.droidnova.notificationhistory.MainViewModel
import com.droidnova.notificationhistory.R
import com.droidnova.notificationhistory.data.model.NotificationModel
import com.droidnova.notificationhistory.presentation.components.DeleteConfirmationDialog
import com.droidnova.notificationhistory.presentation.components.EmptyState
import com.droidnova.notificationhistory.presentation.components.HeaderButton
import androidx.compose.ui.res.pluralStringResource
import com.droidnova.notificationhistory.presentation.components.GroupRowGap
import com.droidnova.notificationhistory.presentation.components.HistoryAppIcon
import com.droidnova.notificationhistory.presentation.components.appCardBackground
import com.droidnova.notificationhistory.presentation.components.ListRow
import com.droidnova.notificationhistory.presentation.components.NotificationDetailsDialog
import com.droidnova.notificationhistory.presentation.components.ScreenTopBar
import com.droidnova.notificationhistory.presentation.components.groupedShape
import com.droidnova.notificationhistory.presentation.ui.theme.Dimens
import kotlinx.coroutines.launch

/**
 * Every saved message of the last 30 days that matches a keyword, filterable by keyword.
 * Swipe a message to move it to Trash (with Undo); hold a keyword chip to delete the keyword.
 */
@Composable
fun KeywordMatchesScreen(navController: NavController, mainViewModel: MainViewModel) {
    val matches by mainViewModel.keywordMatches.collectAsState()
    val rules by mainViewModel.keywordRules.collectAsState()
    var filter by rememberSaveable { mutableStateOf<String?>(null) }
    var opened by remember { mutableStateOf<NotificationModel?>(null) }
    var deleting by remember { mutableStateOf<String?>(null) }
    var askTrash by remember { mutableStateOf<NotificationModel?>(null) }
    var askTrashAll by remember { mutableStateOf(false) }
    // Swiped rows hide at once, before the matches are read again.
    var hidden by remember { mutableStateOf(emptySet<Long>()) }
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val trashedText = stringResource(R.string.keyword_match_trashed)
    val undoText = stringResource(R.string.keyword_undo)
    LaunchedEffect(Unit) { mainViewModel.refreshKeywordScan() }

    // A deleted keyword can't stay the filter.
    if (filter != null && rules.none { it.entry == filter }) filter = null

    val shown = remember(matches, filter, hidden) {
        matches.orEmpty().filter { (filter == null || it.entry == filter) && it.notification.id !in hidden }
    }

    Scaffold(
        topBar = {
            ScreenTopBar(
                title = stringResource(R.string.keyword_matches_title),
                onBack = { navController.popBackStack() },
                actions = {
                    // Moves every message shown (all, or the chosen keyword's) to Trash, after asking.
                    if (shown.isNotEmpty()) {
                        HeaderButton(
                            icon = Icons.Outlined.DeleteOutline,
                            contentDescription = stringResource(R.string.delete),
                            onClick = { askTrashAll = true },
                            tint = MaterialTheme.colorScheme.error
                        )
                        Spacer(Modifier.width(12.dp))
                    }
                }
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
        containerColor = MaterialTheme.colorScheme.background
    ) { padding ->
        LazyColumn(
            // No stretch past the ends: on some phones it slid the whole list and left a gap.
            overscrollEffect = null,
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(start = Dimens.ScreenHorizontal, end = Dimens.ScreenHorizontal, bottom = 16.dp)
        ) {
            if (rules.size > 1) {
                item(key = "filters") {
                    Row(
                        modifier = Modifier
                            .horizontalScroll(rememberScrollState())
                            .padding(vertical = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        MatchFilterChip(
                            label = stringResource(R.string.keyword_matches_all),
                            accent = MaterialTheme.colorScheme.primary,
                            selected = filter == null,
                            onClick = { filter = null }
                        )
                        rules.forEach { rule ->
                            MatchFilterChip(
                                label = rule.entry,
                                accent = keywordAccentFor(rules, rule.entry),
                                selected = filter == rule.entry,
                                onClick = { filter = rule.entry },
                                onLongClick = { deleting = rule.entry }
                            )
                        }
                    }
                }
            }
            if (shown.isNotEmpty() || rules.size > 1) {
                item(key = "hint") {
                    Text(
                        if (rules.size > 1) {
                            stringResource(R.string.keyword_matches_hint_both)
                        } else {
                            stringResource(R.string.keyword_matches_hint_swipe)
                        },
                        modifier = Modifier.padding(start = 4.dp, top = 2.dp, bottom = 8.dp),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            if (matches != null && shown.isEmpty()) {
                item(key = "empty") {
                    EmptyState(title = stringResource(R.string.keyword_matches_empty), icon = Icons.Outlined.ManageSearch)
                }
            }
            itemsIndexed(shown, key = { _, item -> item.notification.id }) { index, item ->
                val n = item.notification
                val accent = keywordAccentFor(rules, item.entry)
                val shape = groupedShape(index, shown.size)
                SwipeToTrash(
                    modifier = Modifier
                        .animateItem()
                        .padding(vertical = GroupRowGap / 2)
                        .clip(shape),
                    onTrash = { askTrash = n }
                ) {
                    // Same look as History: the app's own color, not the theme's.
                    ListRow(
                        modifier = Modifier.appCardBackground(n.packageName, shape),
                        shape = shape,
                        containerColor = Color.Transparent,
                        valueColor = MaterialTheme.colorScheme.onSurface,
                        title = n.title.ifBlank { n.appName },
                        // Short time first (today: "8:16 PM", older: "27/11"), then the message.
                        value = listOf(shortWhen(n.receivedAtEpoch), n.text).filter { it.isNotBlank() }
                            .joinToString(stringResource(R.string.separator_dot)),
                        leading = { HistoryAppIcon(n.packageName, size = 34.dp) },
                        // The word that matched, in its keyword's color.
                        trailing = {
                            Text(
                                item.word,
                                modifier = Modifier
                                    .padding(start = 8.dp)
                                    .clip(RoundedCornerShape(50))
                                    .background(accent.copy(alpha = 0.22f))
                                    .padding(horizontal = 10.dp, vertical = 4.dp),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1
                            )
                        },
                        onClick = { opened = n }
                    )
                }
            }
        }
    }

    opened?.let { notification ->
        NotificationDetailsDialog(notification = notification, onDismiss = { opened = null }, mainViewModel = mainViewModel)
    }

    // A swipe only asks; the message goes to Trash once confirmed (and can still be undone).
    askTrash?.let { n ->
        DeleteConfirmationDialog(
            onConfirm = {
                askTrash = null
                hidden = hidden + n.id
                mainViewModel.trashKeywordMatch(n)
                scope.launch {
                    snackbar.currentSnackbarData?.dismiss()
                    val result = snackbar.showSnackbar(trashedText, actionLabel = undoText, withDismissAction = true)
                    if (result == SnackbarResult.ActionPerformed) {
                        mainViewModel.restoreKeywordMatch(n)
                        hidden = hidden - n.id
                    }
                }
            },
            onDismiss = { askTrash = null },
            compact = true
        )
    }

    if (askTrashAll) {
        val ids = shown.mapTo(HashSet()) { it.notification.id }
        DeleteConfirmationDialog(
            onConfirm = {
                askTrashAll = false
                hidden = hidden + ids
                mainViewModel.trashKeywordMatches(ids)
                scope.launch {
                    snackbar.currentSnackbarData?.dismiss()
                    snackbar.showSnackbar(trashedText, withDismissAction = true)
                }
            },
            onDismiss = { askTrashAll = false },
            message = pluralStringResource(R.plurals.delete_selected_confirmation_message, ids.size, ids.size),
            compact = true,
            title = stringResource(R.string.keyword_delete_all_title),
            confirmLabel = stringResource(R.string.keyword_delete_all)
        )
    }

    deleting?.let { entry ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text(stringResource(R.string.keyword_delete_title, entry)) },
            text = { Text(stringResource(R.string.keyword_delete_text)) },
            confirmButton = {
                TextButton(onClick = {
                    mainViewModel.removeKeywordAlert(entry)
                    deleting = null
                }) { Text(stringResource(R.string.delete), color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { deleting = null }) { Text(stringResource(R.string.cancel)) } }
        )
    }
}

/**
 * A row that asks to go to Trash when swiped either way, over a red background with a bin.
 * It springs back; [onTrash] shows the question.
 */
@Composable
private fun SwipeToTrash(onTrash: () -> Unit, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val state = rememberSwipeToDismissBoxState(
        confirmValueChange = { value ->
            if (value != SwipeToDismissBoxValue.Settled) onTrash()
            false
        }
    )
    SwipeToDismissBox(
        state = state,
        modifier = modifier,
        backgroundContent = {
            val toStart = state.dismissDirection == SwipeToDismissBoxValue.EndToStart
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.errorContainer)
                    .padding(horizontal = 20.dp),
                horizontalArrangement = if (toStart) Arrangement.End else Arrangement.Start,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    Icons.Outlined.DeleteOutline,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onErrorContainer,
                    modifier = Modifier.size(22.dp)
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    stringResource(R.string.delete),
                    color = MaterialTheme.colorScheme.onErrorContainer,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    ) {
        content()
    }
}

/** Today's time, or a short date for older messages. */
internal fun shortWhen(epochMillis: Long): String {
    val zone = java.time.ZoneId.systemDefault()
    val at = java.time.Instant.ofEpochMilli(epochMillis).atZone(zone)
    return if (at.toLocalDate() == java.time.LocalDate.now(zone)) {
        formatTime(epochMillis)
    } else {
        at.format(java.time.format.DateTimeFormatter.ofLocalizedDate(java.time.format.FormatStyle.SHORT))
    }
}

/**
 * A keyword chip: filled with [accent] when selected, tinted with it otherwise. Holding it
 * ([onLongClick]) asks to delete that keyword.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun MatchFilterChip(
    label: String,
    accent: Color,
    selected: Boolean,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null
) {
    Text(
        label,
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(if (selected) accent.copy(alpha = 0.45f) else accent.copy(alpha = 0.14f))
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        style = MaterialTheme.typography.labelLarge,
        fontWeight = FontWeight.SemiBold,
        // Black text on every chip; the keyword color stays in the background.
        color = MaterialTheme.colorScheme.onSurface,
        maxLines = 1
    )
}
