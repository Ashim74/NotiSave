package com.droidnova.notificationhistory.presentation.screens.media

import android.text.format.Formatter
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.WorkspacePremium
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.PauseCircle
import androidx.compose.material.icons.outlined.PermMedia
import androidx.compose.material.icons.outlined.PlayCircle
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.droidnova.notificationhistory.MainViewModel
import com.droidnova.notificationhistory.R
import com.droidnova.notificationhistory.presentation.components.EmptyState
import com.droidnova.notificationhistory.presentation.components.HeaderButton
import com.droidnova.notificationhistory.presentation.components.HistoryLoadingState
import com.droidnova.notificationhistory.presentation.components.IconBadge
import com.droidnova.notificationhistory.presentation.components.MediaThumbnail
import com.droidnova.notificationhistory.presentation.components.NotificationDetailsDialog
import com.droidnova.notificationhistory.presentation.components.ScreenTopBar
import com.droidnova.notificationhistory.presentation.components.tintedCardColor
import com.droidnova.notificationhistory.presentation.dialogs.PremiumUpsell
import com.droidnova.notificationhistory.presentation.ui.theme.Dimens
import kotlinx.coroutines.launch

/**
 * Every saved photo and voice note (Premium) in one grid, newest first. A tile opens its
 * message, where the photo shows full size and a voice note plays. Without Premium nothing new
 * is saved, so the screen leads with the unlock button.
 *
 * A long press starts selecting tiles to delete; the top bar menu deletes them all. Deleting
 * removes only the photo or voice note, never its message.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun SavedMediaScreen(navController: NavController, mainViewModel: MainViewModel) {
    val media by mainViewModel.savedMedia.collectAsState()
    val isPremium by mainViewModel.isPremium.collectAsState()
    val saveMediaEnabled by mainViewModel.saveMediaEnabled.collectAsState()
    var showPremium by remember { mutableStateOf(false) }
    var openedId by rememberSaveable { mutableStateOf<Long?>(null) }
    var selectedIds by rememberSaveable { mutableStateOf(emptySet<Long>()) }
    var showMenu by remember { mutableStateOf(false) }
    var confirmDeleteAll by remember { mutableStateOf(false) }
    var confirmDeleteSelected by remember { mutableStateOf(false) }
    val snackbarHostState = remember { SnackbarHostState() }
    val coroutineScope = rememberCoroutineScope()
    val context = LocalContext.current

    val rows = media
    val isSelecting = selectedIds.isNotEmpty()
    // Tiles deleted elsewhere (or by the sweep) drop out of the selection.
    LaunchedEffect(rows) {
        if (rows != null && selectedIds.isNotEmpty()) {
            val present = rows.mapTo(HashSet()) { it.id }
            selectedIds = selectedIds.filterTo(HashSet()) { it in present }
        }
    }
    BackHandler(enabled = isSelecting) { selectedIds = emptySet() }

    val showFreed: (Long) -> Unit = { freed ->
        coroutineScope.launch {
            snackbarHostState.showSnackbar(
                context.getString(R.string.saved_media_deleted, Formatter.formatShortFileSize(context, freed))
            )
        }
    }

    Scaffold(
        topBar = {
            if (isSelecting) {
                TopAppBar(
                    title = {
                        Text(
                            pluralStringResource(R.plurals.history_selected_count, selectedIds.size, selectedIds.size),
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold
                        )
                    },
                    navigationIcon = {
                        IconButton(onClick = { selectedIds = emptySet() }) {
                            Icon(
                                Icons.Filled.Close,
                                contentDescription = stringResource(R.string.content_description_cancel_selection)
                            )
                        }
                    },
                    actions = {
                        TextButton(onClick = { selectedIds = rows.orEmpty().mapTo(HashSet()) { it.id } }) {
                            Text(stringResource(R.string.history_select_all))
                        }
                        HeaderButton(
                            icon = Icons.Outlined.DeleteOutline,
                            contentDescription = stringResource(R.string.delete),
                            onClick = { confirmDeleteSelected = true },
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.padding(end = 8.dp)
                        )
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.background
                    )
                )
            } else {
                ScreenTopBar(
                    title = stringResource(R.string.saved_media_title),
                    onBack = { navController.popBackStack() },
                    actions = {
                        // Saving is Premium only; without it the menu is just for deleting.
                        if (isPremium || !rows.isNullOrEmpty()) {
                            Box {
                                IconButton(onClick = { showMenu = true }) {
                                    Icon(
                                        Icons.Filled.MoreVert,
                                        contentDescription = stringResource(R.string.content_description_more_options)
                                    )
                                }
                                DropdownMenu(expanded = showMenu, onDismissRequest = { showMenu = false }) {
                                    if (isPremium) {
                                        // The same switch as Settings > Save photos & voice notes.
                                        DropdownMenuItem(
                                            text = {
                                                Text(
                                                    stringResource(
                                                        if (saveMediaEnabled) R.string.saved_media_stop_saving
                                                        else R.string.saved_media_start_saving
                                                    )
                                                )
                                            },
                                            leadingIcon = {
                                                Icon(
                                                    if (saveMediaEnabled) Icons.Outlined.PauseCircle
                                                    else Icons.Outlined.PlayCircle,
                                                    contentDescription = null
                                                )
                                            },
                                            onClick = {
                                                showMenu = false
                                                val enable = !saveMediaEnabled
                                                mainViewModel.setSaveMediaEnabled(enable)
                                                coroutineScope.launch {
                                                    snackbarHostState.showSnackbar(
                                                        context.getString(
                                                            if (enable) R.string.saved_media_saving_started
                                                            else R.string.saved_media_saving_stopped
                                                        )
                                                    )
                                                }
                                            }
                                        )
                                    }
                                    if (!rows.isNullOrEmpty()) DropdownMenuItem(
                                        text = { Text(stringResource(R.string.saved_media_delete_all)) },
                                        leadingIcon = {
                                            Icon(Icons.Outlined.DeleteOutline, contentDescription = null)
                                        },
                                        onClick = {
                                            showMenu = false
                                            confirmDeleteAll = true
                                        }
                                    )
                                }
                            }
                        }
                    }
                )
            }
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
        containerColor = MaterialTheme.colorScheme.background
    ) { padding ->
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
                IntroCard(
                    when {
                        !isPremium -> R.string.saved_media_locked
                        !saveMediaEnabled -> R.string.saved_media_off_intro
                        else -> R.string.saved_media_intro
                    }
                )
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
                    val selected = row.id in selectedIds
                    val toggle = {
                        selectedIds = if (selected) selectedIds - row.id else selectedIds + row.id
                    }
                    Column(
                        Modifier
                            .clip(RoundedCornerShape(Dimens.TileCornerRadius))
                            .combinedClickable(
                                onClick = { if (isSelecting) toggle() else openedId = row.id },
                                onLongClick = toggle
                            )
                    ) {
                        Box {
                            MediaThumbnail(
                                row,
                                Modifier
                                    .fillMaxWidth()
                                    .then(
                                        if (selected) {
                                            Modifier.border(
                                                3.dp,
                                                MaterialTheme.colorScheme.primary,
                                                RoundedCornerShape(Dimens.TileCornerRadius)
                                            )
                                        } else {
                                            Modifier
                                        }
                                    )
                            )
                            if (selected) {
                                Icon(
                                    Icons.Filled.CheckCircle,
                                    contentDescription = stringResource(R.string.content_description_selected),
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .padding(6.dp)
                                        .size(24.dp)
                                        .background(MaterialTheme.colorScheme.surface, CircleShape)
                                )
                            }
                        }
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

    if (confirmDeleteAll) {
        DeleteMediaDialog(
            title = stringResource(R.string.saved_media_delete_all_title),
            message = stringResource(R.string.saved_media_delete_all_message),
            onConfirm = {
                confirmDeleteAll = false
                selectedIds = emptySet()
                mainViewModel.deleteSavedMedia(showFreed)
            },
            onDismiss = { confirmDeleteAll = false }
        )
    }
    if (confirmDeleteSelected) {
        DeleteMediaDialog(
            title = pluralStringResource(
                R.plurals.saved_media_delete_selected_title,
                selectedIds.size,
                selectedIds.size
            ),
            message = stringResource(R.string.saved_media_delete_selected_message),
            onConfirm = {
                confirmDeleteSelected = false
                val chosen = selectedIds
                selectedIds = emptySet()
                mainViewModel.deleteMediaFor(chosen, showFreed)
            },
            onDismiss = { confirmDeleteSelected = false }
        )
    }

    media?.firstOrNull { it.id == openedId }?.let { opened ->
        NotificationDetailsDialog(notification = opened, onDismiss = { openedId = null }, mainViewModel = mainViewModel)
    }
    PremiumUpsell(mainViewModel, visible = showPremium, onDismiss = { showPremium = false })
}

@Composable
private fun DeleteMediaDialog(title: String, message: String, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    val colors = MaterialTheme.colorScheme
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
            ) { Text(stringResource(R.string.delete)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
        }
    )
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
