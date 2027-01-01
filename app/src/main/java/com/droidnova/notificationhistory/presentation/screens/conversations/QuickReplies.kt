package com.droidnova.notificationhistory.presentation.screens.conversations

import com.droidnova.notificationhistory.presentation.components.tintedCardColor
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.background
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.Alarm
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material3.AssistChip
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.droidnova.notificationhistory.R
import com.droidnova.notificationhistory.presentation.ui.theme.Dimens

internal const val MAX_QUICK_REPLIES = 10
internal const val MAX_QUICK_REPLY_LENGTH = 100

/** A reply waiting out its Undo time before it is really sent. */
data class PendingReply(
    val text: String,
    /** Typed by hand, so Undo puts it back in the text field. */
    val typed: Boolean,
    /** Row to be reminded of once the reply is sent; null for a plain reply. */
    val remindId: Long? = null
)

/** [current] with [reply] added at the end; unchanged when it is blank, already there or the list is full. */
internal fun addQuickReply(current: List<String>, reply: String): List<String> {
    val clean = reply.replace('\n', ' ').trim().take(MAX_QUICK_REPLY_LENGTH)
    return if (clean.isEmpty() || clean in current || current.size >= MAX_QUICK_REPLIES) current else current + clean
}

/** One-tap replies above the reply bar: "later" with a reminder, the user's own, then Edit. */
@Composable
internal fun QuickReplyRow(
    replies: List<String>,
    /** Null when there is no message to be reminded of. */
    onReplyLater: ((String) -> Unit)?,
    onReply: (String) -> Unit,
    onEdit: () -> Unit
) {
    // Filled, as the chat's wallpaper shows behind them.
    val chipColors = AssistChipDefaults.assistChipColors(containerColor = tintedCardColor())
    // Not a LazyRow: it would keep its place when "later" appears in front, and hide it.
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = Dimens.ScreenHorizontal),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        if (onReplyLater != null) {
            val text = stringResource(R.string.quick_reply_later)
            AssistChip(
                onClick = { onReplyLater(text) },
                colors = chipColors,
                label = { ChipText(text) },
                leadingIcon = {
                    Icon(
                        Icons.Outlined.Alarm,
                        contentDescription = stringResource(R.string.notif_reminder_action),
                        modifier = Modifier.size(18.dp)
                    )
                }
            )
        }
        replies.forEach { reply ->
            AssistChip(onClick = { onReply(reply) }, colors = chipColors, label = { ChipText(reply) })
        }
        AssistChip(
            onClick = onEdit,
            colors = chipColors,
            label = { ChipText(stringResource(R.string.quick_reply_edit)) },
            leadingIcon = {
                Icon(Icons.Outlined.Edit, contentDescription = null, modifier = Modifier.size(18.dp))
            }
        )
    }
}

@Composable
private fun ChipText(text: String) {
    Text(text, modifier = Modifier.widthIn(max = 220.dp), maxLines = 1, overflow = TextOverflow.Ellipsis)
}

/** A filled pill, so the text can be read over any wallpaper. */
@Composable
private fun Modifier.onWallpaper(): Modifier = this
    .padding(horizontal = Dimens.ScreenHorizontal, vertical = 4.dp)
    .clip(RoundedCornerShape(24.dp))
    .background(tintedCardColor())

/** Takes the quick replies' place while a reply can still be taken back. */
@Composable
internal fun PendingReplyRow(text: String, onUndo: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .onWallpaper()
            .heightIn(min = 48.dp)
            .padding(start = 16.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = stringResource(R.string.quick_reply_sending, text),
            modifier = Modifier
                .weight(1f)
                .semantics { liveRegion = LiveRegionMode.Polite },
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        TextButton(onClick = onUndo) {
            Text(stringResource(R.string.keyword_undo), fontWeight = FontWeight.SemiBold)
        }
    }
}

/** The message waiting for its time in this chat; the cross takes it back. */
@Composable
internal fun ScheduledRow(text: String, time: String, onCancel: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .onWallpaper()
            .padding(start = 16.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            Icons.Outlined.Schedule,
            contentDescription = null,
            modifier = Modifier.size(18.dp),
            tint = MaterialTheme.colorScheme.primary
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = stringResource(R.string.schedule_row, time, text),
            modifier = Modifier.weight(1f),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        IconButton(onClick = onCancel) {
            Icon(Icons.Default.Close, contentDescription = stringResource(R.string.schedule_cancel))
        }
    }
}

/** Adds and removes the user's quick replies; every change is saved right away. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun QuickReplyEditor(
    replies: List<String>,
    onChange: (List<String>) -> Unit,
    onDismiss: () -> Unit
) {
    var draft by rememberSaveable { mutableStateOf("") }
    val updated = addQuickReply(replies, draft)
    val canAdd = updated != replies
    val add = {
        if (canAdd) {
            onChange(updated)
            draft = ""
        }
    }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .imePadding()
                .padding(start = 24.dp, end = 12.dp, bottom = 16.dp)
        ) {
            Text(
                text = stringResource(R.string.quick_reply_title),
                modifier = Modifier.padding(bottom = 8.dp),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            LazyColumn(modifier = Modifier.weight(1f, fill = false)) {
                items(replies, key = { it }) { reply ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = reply,
                            modifier = Modifier.weight(1f),
                            style = MaterialTheme.typography.bodyLarge,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        IconButton(onClick = { onChange(replies - reply) }) {
                            Icon(
                                Icons.Default.Close,
                                contentDescription = stringResource(R.string.quick_reply_remove, reply)
                            )
                        }
                    }
                }
            }
            if (replies.size < MAX_QUICK_REPLIES) {
                Row(
                    modifier = Modifier.padding(top = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = draft,
                        onValueChange = { draft = it.take(MAX_QUICK_REPLY_LENGTH) },
                        modifier = Modifier.weight(1f),
                        singleLine = true,
                        placeholder = { Text(stringResource(R.string.quick_reply_new)) },
                        keyboardOptions = KeyboardOptions(
                            capitalization = KeyboardCapitalization.Sentences,
                            imeAction = ImeAction.Done
                        ),
                        keyboardActions = KeyboardActions(onDone = { add() })
                    )
                    Spacer(Modifier.width(4.dp))
                    TextButton(onClick = add, enabled = canAdd) { Text(stringResource(R.string.btn_add)) }
                }
            }
        }
    }
}
