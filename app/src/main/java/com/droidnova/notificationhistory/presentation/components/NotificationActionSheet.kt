package com.droidnova.notificationhistory.presentation.components

import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material.icons.filled.Star
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.automirrored.outlined.Reply
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.outlined.Archive
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Unarchive
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.droidnova.notificationhistory.R
import com.droidnova.notificationhistory.presentation.ui.theme.AccentColors

/**
 * Round actions, Secret Calculator style: icon on top, a one-word label under it. Up to five
 * fit one row; more split into two even rows so the labels never get squeezed.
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
    /** Opens the chat to reply from; null hides the action (not a chat message, or already there). */
    onReply: (() -> Unit)? = null,
    /** Reply is Premium: free users see a crown on it, and [onReply] opens the Premium sheet. */
    replyLocked: Boolean = false,
    /** Archive / Unarchive; null hides the action. */
    onToggleArchive: (() -> Unit)? = null,
    isArchived: Boolean = false,
    /** Pin / Unpin to the top of History; null hides the action. */
    onTogglePin: (() -> Unit)? = null,
    isPinned: Boolean = false,
    /** Shares the message as a picture (MessageCard); null hides the action. */
    onShareImage: (() -> Unit)? = null,
) {
    val tiles = buildList {
        if (onReply != null) {
            add(
                SheetTile(
                    Icons.AutoMirrored.Outlined.Reply, stringResource(R.string.hist_action_reply),
                    onReply, AccentColors.Teal, premiumLocked = replyLocked
                )
            )
        }
        if (onTogglePin != null) {
            add(
                SheetTile(
                    if (isPinned) Icons.Filled.PushPin else Icons.Outlined.PushPin,
                    stringResource(if (isPinned) R.string.hist_action_unpin else R.string.hist_action_pin),
                    onTogglePin, AccentColors.Blue
                )
            )
        }
        if (onToggleArchive != null) {
            add(
                SheetTile(
                    if (isArchived) Icons.Filled.Star else Icons.Outlined.StarOutline,
                    stringResource(if (isArchived) R.string.hist_action_unarchive else R.string.hist_action_archive),
                    onToggleArchive, AccentColors.Amber
                )
            )
        }
        add(SheetTile(Icons.Outlined.Info, stringResource(R.string.hist_action_details), onViewDetails, AccentColors.Blue))
        add(SheetTile(Icons.AutoMirrored.Outlined.OpenInNew, stringResource(R.string.hist_action_open), onOpenApp, AccentColors.Teal))
        add(SheetTile(Icons.Outlined.ContentCopy, stringResource(R.string.content_description_copy), onCopy, AccentColors.Purple))
        add(SheetTile(Icons.Outlined.Share, stringResource(R.string.content_description_share), onShare, AccentColors.Green))
        if (onShareImage != null) {
            add(SheetTile(Icons.Outlined.Image, stringResource(R.string.hist_action_image), onShareImage, AccentColors.Rose))
        }
        add(SheetTile(Icons.Outlined.DeleteOutline, stringResource(R.string.hist_action_trash), onDelete, null, destructive = true))
    }
    val perRow = if (tiles.size <= MAX_PER_ROW) tiles.size else (tiles.size + 1) / 2
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, end = 12.dp, bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            tiles.chunked(perRow).forEachIndexed { rowIndex, row ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    row.forEachIndexed { index, tile ->
                        ActionTile(
                            icon = tile.icon,
                            label = tile.label,
                            onClick = tile.onClick,
                            accent = tile.accent,
                            destructive = tile.destructive,
                            premiumLocked = tile.premiumLocked,
                            modifier = Modifier
                                .weight(1f)
                                .appearIn(rowIndex * perRow + index)
                        )
                    }
                    // Keep a short last row's tiles the same width as the row above.
                    repeat(perRow - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}

private class SheetTile(
    val icon: ImageVector,
    val label: String,
    val onClick: () -> Unit,
    val accent: Color?,
    val destructive: Boolean = false,
    val premiumLocked: Boolean = false
)

private const val MAX_PER_ROW = 5
