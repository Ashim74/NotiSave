package com.droidnova.notificationhistory.presentation.components

import android.content.Context
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.automirrored.outlined.Reply
import androidx.compose.material.icons.automirrored.outlined.StickyNote2
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.Alarm
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.droidnova.notificationhistory.R
import com.droidnova.notificationhistory.data.model.NotificationModel
import com.droidnova.notificationhistory.presentation.ui.theme.Dimens
import com.droidnova.notificationhistory.service.NotificationReminders

/**
 * A compact sheet for one notification: a header line (app icon, sender · message, time,
 * close), the actions as a grid of soft tiles four to a row with Reply filled in the accent,
 * and Remind me and Move to Trash as wide buttons at the bottom.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NotificationActionSheet(
    onViewDetails: () -> Unit,
    onOpenApp: () -> Unit,
    onCopy: () -> Unit,
    onShare: () -> Unit,
    onDelete: () -> Unit,
    onDismiss: () -> Unit,
    /** Shown in the header; null leaves the header out. */
    notification: NotificationModel? = null,
    /** Opens the chat to reply from; null hides the action (not a chat message, or already there). */
    onReply: (() -> Unit)? = null,
    /** Shows a crown on Reply; [onReply] then opens the Premium sheet. */
    replyLocked: Boolean = false,
    /** Important on / off; null hides the action. */
    onToggleArchive: (() -> Unit)? = null,
    isArchived: Boolean = false,
    /** Pin / Unpin to the top of History; null hides the action. */
    onTogglePin: (() -> Unit)? = null,
    isPinned: Boolean = false,
    /** Shares the message as a picture (MessageCard); null hides the action. */
    onShareImage: (() -> Unit)? = null,
    /** Turns the message into a sticky note; null hides the action. */
    onMakeNote: (() -> Unit)? = null,
) {
    val haptic = rememberSoftHaptic()
    val context = LocalContext.current
    var pickingReminder by remember { mutableStateOf(false) }
    if (pickingReminder && notification != null) {
        ReminderSheet(notificationId = notification.id, onDismiss = onDismiss)
        return
    }
    val tiles = buildList {
        if (onReply != null) {
            add(SheetTile(Icons.AutoMirrored.Outlined.Reply, stringResource(R.string.hist_action_reply), onReply, primary = true, premiumLocked = replyLocked))
        }
        add(SheetTile(Icons.AutoMirrored.Outlined.OpenInNew, stringResource(R.string.hist_action_open), onOpenApp))
        add(SheetTile(Icons.Outlined.ContentCopy, stringResource(R.string.content_description_copy), onCopy))
        add(SheetTile(Icons.Outlined.Share, stringResource(R.string.content_description_share), onShare))
        if (onTogglePin != null) {
            add(
                SheetTile(
                    if (isPinned) Icons.Filled.PushPin else Icons.Outlined.PushPin,
                    stringResource(if (isPinned) R.string.hist_action_unpin else R.string.hist_action_pin),
                    onTogglePin
                )
            )
        }
        if (onToggleArchive != null) {
            // "Important" with a filled star once marked: short enough for a tile in every language.
            add(
                SheetTile(
                    if (isArchived) Icons.Filled.Star else Icons.Outlined.StarOutline,
                    stringResource(R.string.history_filter_archived),
                    {
                        haptic()
                        if (!isArchived) GardenEffects.flyButterfly()
                        onToggleArchive()
                    },
                    iconTint = if (isArchived) Color(0xFFB7862C) else null
                )
            )
        }
        if (onShareImage != null) {
            add(SheetTile(Icons.Outlined.Image, stringResource(R.string.hist_action_image), onShareImage))
        }
        add(SheetTile(Icons.Outlined.Info, stringResource(R.string.hist_action_details), onViewDetails))
    }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        // Taller than half the screen: partly open would cut off the last button.
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLowest
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 16.dp, bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (notification != null) {
                SheetHeader(notification, onClose = onDismiss)
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
            }
            tiles.chunked(PER_ROW).forEachIndexed { rowIndex, row ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    row.forEachIndexed { index, tile ->
                        GridTile(tile, Modifier.weight(1f).appearIn(rowIndex * PER_ROW + index))
                    }
                    // Keep a short last row's tiles the same width as the row above.
                    repeat(PER_ROW - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
            if (notification != null) {
                val reminderAt = remember(notification.id) { NotificationReminders.timeOf(context, notification.id) }
                WideButton(
                    icon = Icons.Outlined.Alarm,
                    label = if (reminderAt == null) stringResource(R.string.notif_reminder_action)
                    else stringResource(R.string.notif_reminder_set_for, formatReminderTime(context, reminderAt)),
                    container = MaterialTheme.colorScheme.surfaceContainerLow,
                    content = MaterialTheme.colorScheme.primary,
                    onClick = { pickingReminder = true },
                    modifier = Modifier.appearIn(tiles.size)
                )
            }
            if (onMakeNote != null) {
                if (rememberNoteTip()) {
                    Text(
                        text = stringResource(R.string.note_tip),
                        modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary,
                        textAlign = TextAlign.Center
                    )
                }
                WideButton(
                    icon = Icons.AutoMirrored.Outlined.StickyNote2,
                    label = stringResource(R.string.note_make),
                    container = MaterialTheme.colorScheme.surfaceContainerLow,
                    content = MaterialTheme.colorScheme.primary,
                    onClick = onMakeNote,
                    modifier = Modifier.appearIn(tiles.size)
                )
            }
            WideButton(
                icon = Icons.Outlined.DeleteOutline,
                label = stringResource(R.string.move_to_trash),
                container = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.7f),
                content = MaterialTheme.colorScheme.error,
                onClick = { haptic(); onDelete() },
                modifier = Modifier.appearIn(tiles.size)
            )
        }
    }
}

/** True while the first sheet with a "Make sticky note" button is open, never again after it. */
@Composable
private fun rememberNoteTip(): Boolean {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("notes", Context.MODE_PRIVATE) }
    val show = rememberSaveable { !prefs.getBoolean("tip_shown", false) }
    LaunchedEffect(Unit) { if (show) prefs.edit().putBoolean("tip_shown", true).apply() }
    return show
}

@Composable
private fun SheetHeader(notification: NotificationModel, onClose: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val appName = notification.appName.ifBlank { notification.packageName }
    val title = notification.title.ifBlank { appName }
    val body = notification.text.replace('\n', ' ')
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(RoundedCornerShape(Dimens.TileCornerRadius))
                .background(tileColor()),
            contentAlignment = Alignment.Center
        ) {
            HistoryAppIcon(packageName = notification.packageName, size = 30.dp, contentDescription = appName)
        }
        Spacer(Modifier.width(12.dp))
        Text(
            text = buildAnnotatedString {
                withStyle(SpanStyle(fontWeight = FontWeight.SemiBold, fontSize = 17.sp, color = colors.onSurface)) { append(title) }
                if (body.isNotBlank()) {
                    withStyle(SpanStyle(color = colors.onSurfaceVariant, fontSize = 14.sp)) { append(" · $body") }
                }
            },
            modifier = Modifier.weight(1f),
            style = MaterialTheme.typography.bodyMedium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = notification.receivedAt.substringAfter(", "),
            modifier = Modifier.padding(horizontal = 8.dp),
            style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
            fontWeight = FontWeight.Normal,
            color = colors.onSurfaceVariant,
            maxLines = 1
        )
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(CircleShape)
                .background(colors.surfaceContainerLow)
                .border(1.dp, colors.outlineVariant.copy(alpha = 0.6f), CircleShape)
                .clickable(role = Role.Button, onClick = onClose),
            contentAlignment = Alignment.Center
        ) {
            Icon(Icons.Default.Close, contentDescription = stringResource(R.string.close), tint = colors.onSurfaceVariant, modifier = Modifier.size(18.dp))
        }
    }
}

@Composable
private fun GridTile(tile: SheetTile, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    val container = if (tile.primary) colors.primary else colors.surfaceContainerLow
    val content = if (tile.primary) colors.onPrimary else colors.onSurface
    val interaction = remember { MutableInteractionSource() }
    val shape = RoundedCornerShape(16.dp)
    Box(modifier = modifier) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .height(72.dp)
                .pressScale(interaction, 0.95f)
                .clip(shape)
                .clickable(
                    interactionSource = interaction,
                    indication = ripple(),
                    role = Role.Button,
                    onClick = tile.onClick
                ),
            shape = shape,
            color = container,
            border = if (tile.primary) null else BorderStroke(1.dp, colors.outlineVariant.copy(alpha = 0.6f))
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 4.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Icon(tile.icon, contentDescription = null, tint = tile.iconTint ?: content, modifier = Modifier.size(22.dp))
                Spacer(Modifier.height(6.dp))
                Text(
                    text = tile.label,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = content,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis,
                    autoSize = fitToWidth(MaterialTheme.typography.labelLarge.fontSize)
                )
            }
        }
        if (tile.premiumLocked) {
            CrownBadge(modifier = Modifier.align(Alignment.TopEnd).padding(4.dp), size = 18.dp)
        }
    }
}

@Composable
private fun WideButton(
    icon: ImageVector,
    label: String,
    container: Color,
    content: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val interaction = remember { MutableInteractionSource() }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(52.dp)
            .pressScale(interaction, 0.98f)
            .clip(RoundedCornerShape(16.dp))
            .background(container)
            .clickable(interactionSource = interaction, indication = ripple(), role = Role.Button, onClick = onClick)
            .padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = null, tint = content, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(8.dp))
        Text(
            text = label,
            modifier = Modifier.weight(1f, fill = false),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            style = MaterialTheme.typography.labelLarge.copy(fontSize = 15.sp),
            fontWeight = FontWeight.SemiBold,
            color = content
        )
    }
}

private class SheetTile(
    val icon: ImageVector,
    val label: String,
    val onClick: () -> Unit,
    val primary: Boolean = false,
    val premiumLocked: Boolean = false,
    val iconTint: Color? = null
)

private const val PER_ROW = 4
