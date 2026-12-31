package com.droidnova.notificationhistory.presentation.screens.conversations

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BrokenImage
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.droidnova.notificationhistory.R

/** What a photo from the gallery was picked for. */
internal enum class PhotoUse { SEND, WALLPAPER }

/** The picked photo can't be read: deleted, damaged, or still in the cloud without internet. */
@Composable
internal fun PhotoProblemDialog(onChooseAnother: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Outlined.BrokenImage, contentDescription = null) },
        title = { Text(stringResource(R.string.chat_wallpaper_failed)) },
        text = { Text(stringResource(R.string.photo_problem_text)) },
        confirmButton = {
            TextButton(onClick = onChooseAnother) { Text(stringResource(R.string.photo_problem_another)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.close)) } }
    )
}
