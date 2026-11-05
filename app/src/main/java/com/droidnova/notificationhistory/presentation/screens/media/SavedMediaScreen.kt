package com.droidnova.notificationhistory.presentation.screens.media

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.WorkspacePremium
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.PermMedia
import androidx.compose.material3.Button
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.droidnova.notificationhistory.MainViewModel
import com.droidnova.notificationhistory.R
import com.droidnova.notificationhistory.presentation.components.EmptyState
import com.droidnova.notificationhistory.presentation.components.HistoryLoadingState
import com.droidnova.notificationhistory.presentation.components.MediaThumbnail
import com.droidnova.notificationhistory.presentation.components.NotificationDetailsDialog
import com.droidnova.notificationhistory.presentation.components.ScreenTopBar
import com.droidnova.notificationhistory.presentation.components.tintedCardColor
import com.droidnova.notificationhistory.presentation.dialogs.PremiumUpsell
import com.droidnova.notificationhistory.presentation.ui.theme.Dimens

/**
 * Every saved photo and voice note (Premium) in one grid, newest first. A tile opens its
 * message, where the photo shows full size and a voice note plays. Without Premium nothing new
 * is saved, so the screen leads with the unlock button.
 */
@Composable
fun SavedMediaScreen(navController: NavController, mainViewModel: MainViewModel) {
    val media by mainViewModel.savedMedia.collectAsState()
    val isPremium by mainViewModel.isPremium.collectAsState()
    var showPremium by remember { mutableStateOf(false) }
    var openedId by rememberSaveable { mutableStateOf<Long?>(null) }

    Scaffold(
        topBar = {
            ScreenTopBar(title = stringResource(R.string.saved_media_title), onBack = { navController.popBackStack() })
        },
        containerColor = MaterialTheme.colorScheme.background
    ) { padding ->
        val rows = media
        LazyVerticalGrid(
            columns = GridCells.Adaptive(minSize = 104.dp),
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(
                start = Dimens.ScreenHorizontal,
                end = Dimens.ScreenHorizontal,
                bottom = 16.dp
            ),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item(key = "intro", span = { GridItemSpan(maxLineSpan) }) {
                IntroCard(if (isPremium) R.string.saved_media_intro else R.string.saved_media_locked)
            }
            if (!isPremium) {
                item(key = "unlock", span = { GridItemSpan(maxLineSpan) }) {
                    Button(
                        onClick = { showPremium = true },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                    ) {
                        Icon(Icons.Filled.WorkspacePremium, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.premium_sheet_benefit_media))
                    }
                }
            }
            when {
                rows == null -> item(key = "loading", span = { GridItemSpan(maxLineSpan) }) {
                    HistoryLoadingState(Modifier.padding(vertical = 48.dp))
                }
                rows.isEmpty() -> item(key = "empty", span = { GridItemSpan(maxLineSpan) }) {
                    EmptyState(
                        title = stringResource(R.string.saved_media_empty_title),
                        icon = Icons.Outlined.PermMedia,
                        modifier = Modifier.padding(top = 32.dp)
                    )
                }
                else -> items(rows, key = { it.id }) { row ->
                    Column(
                        Modifier
                            .clip(RoundedCornerShape(Dimens.TileCornerRadius))
                            .clickable { openedId = row.id }
                    ) {
                        MediaThumbnail(row, Modifier.fillMaxWidth())
                        Text(
                            text = row.title.ifBlank { row.appName },
                            style = MaterialTheme.typography.labelMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(top = 4.dp, start = 2.dp, end = 2.dp)
                        )
                        Text(
                            text = row.receivedAt,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 2.dp)
                        )
                    }
                }
            }
        }
    }

    media?.firstOrNull { it.id == openedId }?.let { opened ->
        NotificationDetailsDialog(notification = opened, onDismiss = { openedId = null }, mainViewModel = mainViewModel)
    }
    PremiumUpsell(mainViewModel, visible = showPremium, onDismiss = { showPremium = false })
}

@Composable
private fun IntroCard(text: Int) {
    Row(
        modifier = Modifier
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
            stringResource(text),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
