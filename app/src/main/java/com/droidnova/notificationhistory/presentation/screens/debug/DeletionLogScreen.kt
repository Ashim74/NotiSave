package com.droidnova.notificationhistory.presentation.screens.debug

import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.droidnova.notificationhistory.presentation.components.ScreenTopBar
import com.droidnova.notificationhistory.presentation.components.tintedCardColor
import com.droidnova.notificationhistory.presentation.ui.theme.Dimens
import com.droidnova.notificationhistory.service.DeletionLog

/**
 * Debug builds only: every deleted-message decision, newest first, with why it was made.
 * English only on purpose; it is a developer tool, never shown in release builds.
 */
@Composable
fun DeletionLogScreen(navController: NavController) {
    val context = LocalContext.current
    LaunchedEffect(Unit) { DeletionLog.ensureLoaded(context) }
    val entries by DeletionLog.entries.collectAsState()
    val newestFirst = entries.asReversed()

    Scaffold(
        topBar = { ScreenTopBar(title = "Deletion log", onBack = { navController.popBackStack() }) },
        containerColor = MaterialTheme.colorScheme.background
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(horizontal = Dimens.ScreenHorizontal, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            item(key = "actions") {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(onClick = {
                        val send = Intent(Intent.ACTION_SEND)
                            .setType("text/plain")
                            .putExtra(Intent.EXTRA_TEXT, DeletionLog.asText())
                        context.startActivity(Intent.createChooser(send, "Share deletion log"))
                    }, enabled = entries.isNotEmpty()) { Text("Share") }
                    TextButton(onClick = { DeletionLog.clear(context) }, enabled = entries.isNotEmpty()) {
                        Text("Clear")
                    }
                }
            }
            if (newestFirst.isEmpty()) {
                item(key = "empty") {
                    Text(
                        "Nothing yet. WhatsApp deletions, removed chat notifications and " +
                            "\"Not deleted\" taps show up here.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            // No keys: two entries can share a time and text.
            items(newestFirst) { entry ->
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(tintedCardColor())
                        .padding(12.dp)
                ) {
                    Text(
                        DeletionLog.format(entry.at),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        entry.text,
                        style = MaterialTheme.typography.bodySmall,
                        fontFamily = FontFamily.Monospace,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }
    }
}
