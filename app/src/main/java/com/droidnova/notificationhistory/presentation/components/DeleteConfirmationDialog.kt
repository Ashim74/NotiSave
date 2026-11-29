package com.droidnova.notificationhistory.presentation.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.ui.Alignment
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.window.Dialog
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.droidnova.notificationhistory.R

/**
 * Asks before moving to Trash. [compact] is a smaller version (narrow, small icon and type)
 * for quick actions like a swipe.
 */
@Composable
fun DeleteConfirmationDialog(
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    message: String = stringResource(R.string.delete_confirmation_message),
    compact: Boolean = false,
    title: String = stringResource(R.string.delete_confirmation_title),
    confirmLabel: String = stringResource(R.string.move_to_trash)
) {
    val colors = MaterialTheme.colorScheme
    if (compact) {
        // A small card: bin and title on one line, one short line, two buttons.
        Dialog(onDismissRequest = onDismiss) {
            Surface(
                modifier = Modifier.width(280.dp),
                shape = RoundedCornerShape(24.dp),
                color = colors.surfaceContainerHigh
            ) {
                Column(Modifier.padding(start = 20.dp, end = 12.dp, top = 18.dp, bottom = 8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconBadge(
                            Icons.Outlined.DeleteOutline,
                            containerColor = colors.errorContainer.copy(alpha = 0.5f),
                            contentColor = colors.error,
                            size = 32.dp
                        )
                        Text(
                            title,
                            modifier = Modifier.padding(start = 10.dp),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    Text(
                        message,
                        modifier = Modifier.padding(top = 8.dp, end = 8.dp),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                        horizontalArrangement = Arrangement.End
                    ) {
                        TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
                        TextButton(
                            onClick = onConfirm,
                            colors = ButtonDefaults.textButtonColors(contentColor = colors.error)
                        ) { Text(confirmLabel) }
                    }
                }
            }
        }
        return
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            IconBadge(
                Icons.Outlined.DeleteOutline,
                containerColor = colors.errorContainer.copy(alpha = 0.5f),
                contentColor = colors.error,
                size = 52.dp
            )
        },
        title = { Text(title, textAlign = TextAlign.Center) },
        text = { Text(message, textAlign = TextAlign.Center) },
        confirmButton = {
            TextButton(
                onClick = onConfirm,
                colors = ButtonDefaults.textButtonColors(contentColor = colors.error)
            ) { Text(confirmLabel) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
        }
    )
}
