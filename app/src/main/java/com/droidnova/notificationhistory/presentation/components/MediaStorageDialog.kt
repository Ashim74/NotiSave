package com.droidnova.notificationhistory.presentation.components

import android.text.format.Formatter
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.PermMedia
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.droidnova.notificationhistory.R

/**
 * Shown when saved photos and voice notes pass another 500 MB. Two plain choices: free the
 * space (messages stay) or keep saving (asked again at the next 500 MB).
 */
@Composable
fun MediaStorageDialog(
    usedBytes: Long,
    onDelete: () -> Unit,
    onKeepSaving: () -> Unit
) {
    val context = LocalContext.current
    val size = Formatter.formatShortFileSize(context, usedBytes)
    AlertDialog(
        // Tapping outside means "not now": same as keep saving, so it doesn't nag again soon.
        onDismissRequest = onKeepSaving,
        icon = { Icon(Icons.Outlined.PermMedia, contentDescription = null) },
        title = { Text(stringResource(R.string.media_storage_title, size)) },
        text = { Text(stringResource(R.string.media_storage_message)) },
        confirmButton = {
            TextButton(onClick = onDelete) {
                Text(
                    stringResource(R.string.media_storage_delete),
                    color = MaterialTheme.colorScheme.error
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onKeepSaving) { Text(stringResource(R.string.media_storage_keep)) }
        }
    )
}
