package com.droidnova.notificationhistory.presentation.components

import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.SystemUpdate
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.droidnova.notificationhistory.R
import com.droidnova.notificationhistory.core.update.AppUpdate
import kotlinx.coroutines.launch

/** Tells the user a newer version is on Google Play and updates to it, or leaves it for later. */
@Composable
fun AppUpdateOffer() {
    val activity = LocalActivity.current ?: return
    val update = remember(activity) { AppUpdate(activity) }
    LifecycleResumeEffect(update) {
        update.check()
        onPauseOrDispose { }
    }
    if (update.available) AppUpdateSheet(onUpdate = update::update, onLater = update::later)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AppUpdateSheet(onUpdate: () -> Unit, onLater: () -> Unit) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    // Slide the sheet away first, then report, so it doesn't just vanish.
    val close: (() -> Unit) -> Unit = { report ->
        scope.launch { sheetState.hide() }.invokeOnCompletion { report() }
    }
    ModalBottomSheet(onDismissRequest = onLater, sheetState = sheetState) {
        Column(
            Modifier
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(start = 20.dp, end = 20.dp, bottom = 16.dp)
                .fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            HaloBadge(Icons.Outlined.SystemUpdate)
            Spacer(Modifier.height(16.dp))
            Text(
                text = stringResource(R.string.app_update_title),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = stringResource(R.string.app_update_message),
                style = MaterialTheme.typography.bodyMedium,
                textAlign = TextAlign.Center,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(24.dp))
            Button(
                onClick = { close(onUpdate) },
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 52.dp)
            ) {
                Text(
                    stringResource(R.string.app_update_button),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            }
            Spacer(Modifier.height(4.dp))
            TextButton(
                onClick = { close(onLater) },
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
            ) {
                Text(stringResource(R.string.app_update_later), color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}
