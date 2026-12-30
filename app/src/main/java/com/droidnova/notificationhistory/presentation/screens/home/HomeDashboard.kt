package com.droidnova.notificationhistory.presentation.screens.home

import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.StickyNote2
import androidx.compose.material.icons.filled.BatteryAlert
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.outlined.Autorenew
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.droidnova.notificationhistory.R
import com.droidnova.notificationhistory.data_shared.SettingState
import com.droidnova.notificationhistory.presentation.components.AnimatedText
import com.droidnova.notificationhistory.presentation.components.AppCard
import com.droidnova.notificationhistory.presentation.components.AppCardDefaults
import com.droidnova.notificationhistory.presentation.components.BUTTERFLY_REST
import com.droidnova.notificationhistory.presentation.components.ButterflyPerches
import com.droidnova.notificationhistory.presentation.components.CrownBadge
import com.droidnova.notificationhistory.presentation.components.IconBadge
import com.droidnova.notificationhistory.presentation.components.ListRow
import com.droidnova.notificationhistory.presentation.components.ProBadge
import androidx.compose.material.icons.outlined.DeleteForever
import androidx.compose.material.icons.outlined.PermMedia
import androidx.compose.material.icons.outlined.Sell
import androidx.compose.ui.res.pluralStringResource
import com.droidnova.notificationhistory.presentation.components.appearIn
import com.droidnova.notificationhistory.presentation.components.butterflyPerch
import com.droidnova.notificationhistory.presentation.components.fitToWidth
import com.droidnova.notificationhistory.presentation.components.pulsing
import com.droidnova.notificationhistory.presentation.ui.theme.AccentColors
import com.droidnova.notificationhistory.presentation.ui.theme.Dimens

/** What the status card says about capture right now. */
private enum class CaptureState { Recording, Paused, Reconnecting, AccessNeeded }

/**
 * Home, top to bottom, laid out like Secret Calculator's vault home: a status card with the
 * switch, any one-line warnings, a row of three tiles (Today, Apps, Notes wall), then the
 * rows for deleted messages, saved photos and keyword alerts. Saved notifications themselves live in History, not here.
 */
@Composable
internal fun HomeDashboard(
    modifier: Modifier,
    state: SettingState,
    hasPermission: Boolean,
    listenerConnected: Boolean,
    todaySummary: HomeTodaySummary,
    showBatteryWarning: Boolean,
    @StringRes oemStepText: Int?,
    deletedCount: Int,
    isPremium: Boolean,
    onDeletedMessages: () -> Unit,
    onTrackingChanged: (Boolean) -> Unit,
    onPermissionAction: () -> Unit,
    onReconnect: () -> Unit,
    onSeeAllHistory: () -> Unit,
    onManageApps: () -> Unit,
    onInsights: () -> Unit,
    onOpenSetup: () -> Unit,
    /** Saving has stopped and Auto-reconnect is off: the setup card shows. */
    showAutoReconnectOffer: Boolean = false,
    /** Saved photos and voice notes (Premium); the row below "Deleted messages". */
    savedMediaCount: Int = 0,
    onSavedMedia: () -> Unit = {},
    /** Keyword alerts (free); the row below saved photos. */
    keywordCount: Int = 0,
    onKeywordAlerts: () -> Unit = {},
    /** Sticky notes made from messages; the third tile. */
    noteCount: Int = 0,
    onNotes: () -> Unit = {},
    /** Filled with the places the Home butterfly may sit. */
    perches: ButterflyPerches = remember { ButterflyPerches() }
) {
    val side = Modifier.padding(horizontal = Dimens.ScreenHorizontal)
    val noAppsSelected = state.userToggleTracking && state.selectedAppsCount == 0

    LazyColumn(
        modifier = modifier,
        contentPadding = PaddingValues(top = 4.dp, bottom = 16.dp)
    ) {
        // Only once something was saved today; a day with nothing shows no line.
        if (todaySummary.total > 0) item(key = "greeting") {
            HomeGreeting(
                // 4 dp more so the line starts under the top bar title (16 dp inset).
                modifier = Modifier.animateItem().then(side).padding(start = 4.dp, bottom = 12.dp),
                savedToday = todaySummary.total
            )
        }
        item(key = "status") {
            CaptureStatusCard(
                modifier = side.butterflyPerch(perches, BUTTERFLY_REST, 0.82f).appearIn(0),
                trackingEnabled = state.userToggleTracking,
                hasPermission = hasPermission,
                listenerConnected = listenerConnected,
                onTrackingChanged = onTrackingChanged,
                onPermissionAction = onPermissionAction,
                onReconnect = onReconnect
            )
        }
        // One simple card for anything that can stop saving (battery, autostart, saving stopped
        // with Auto-reconnect off); Fix opens Keep capture running, where each is set up.
        if (showAutoReconnectOffer || oemStepText != null || showBatteryWarning) {
            item(key = "setup") {
                WarningRow(
                    modifier = Modifier.animateItem().then(side).padding(top = 8.dp),
                    icon = Icons.Default.BatteryAlert,
                    title = stringResource(R.string.home_setup_needed),
                    action = stringResource(R.string.fix),
                    onAction = onOpenSetup
                )
            }
        }
        if (noAppsSelected) {
            item(key = "no-apps") {
                WarningRow(
                    modifier = Modifier.animateItem().then(side).padding(top = 8.dp),
                    icon = Icons.Default.NotificationsOff,
                    title = stringResource(R.string.home_no_apps_selected_title),
                    action = stringResource(R.string.home_select_apps_action),
                    onAction = onManageApps
                )
            }
        }

        item(key = "shortcuts") {
            ShortcutTiles(
                modifier = side.padding(top = 12.dp).butterflyPerch(perches, "tiles", 0.94f),
                todayCount = todaySummary.total,
                selectedApps = state.selectedAppsCount,
                noteCount = noteCount,
                onToday = onInsights,
                onManageApps = onManageApps,
                onNotes = onNotes
            )
        }
        item(key = "deleted") {
            ListRow(
                modifier = side.padding(top = 8.dp).butterflyPerch(perches, "deleted", 0.88f).appearIn(8),
                title = stringResource(R.string.deleted_title),
                value = if (deletedCount > 0) {
                    pluralStringResource(R.plurals.home_deleted_count, deletedCount, deletedCount)
                } else {
                    stringResource(R.string.home_deleted_none)
                },
                leading = { IconBadge(Icons.Outlined.DeleteForever, accent = AccentColors.Purple, size = 38.dp) },
                trailing = if (isPremium) null else ({ ProBadge() }),
                onClick = onDeletedMessages
            )
        }
        item(key = "saved-media") {
            ListRow(
                modifier = side.padding(top = 8.dp).butterflyPerch(perches, "media", 0.90f).appearIn(9),
                title = stringResource(R.string.saved_media_title),
                value = if (savedMediaCount > 0) {
                    pluralStringResource(R.plurals.home_saved_media_count, savedMediaCount, savedMediaCount)
                } else {
                    stringResource(R.string.home_saved_media_none)
                },
                leading = {
                    // Free accounts see the Premium crown on the icon's corner, as elsewhere.
                    Box {
                        IconBadge(Icons.Outlined.PermMedia, accent = AccentColors.Teal, size = 38.dp)
                        if (!isPremium) {
                            CrownBadge(
                                Modifier
                                    .align(Alignment.TopEnd)
                                    .offset(x = 5.dp, y = (-5).dp),
                                size = 18.dp
                            )
                        }
                    }
                },
                onClick = onSavedMedia
            )
        }
        item(key = "keyword-alerts") {
            ListRow(
                modifier = side.padding(top = 8.dp).butterflyPerch(perches, "keywords", 0.72f).appearIn(10),
                title = stringResource(R.string.settings_keyword_alerts),
                value = if (keywordCount > 0) {
                    pluralStringResource(R.plurals.home_keyword_alerts_count, keywordCount, keywordCount)
                } else {
                    stringResource(R.string.home_keyword_alerts_none)
                },
                leading = { IconBadge(Icons.Outlined.Sell, accent = AccentColors.Amber, size = 38.dp) },
                onClick = onKeywordAlerts
            )
        }
    }
}

/**
 * The hero of Home: one card that says whether notifications are being saved, with the switch
 * right there. Its tone (teal / grey / blue / red) and icon carry most of the meaning; while
 * recording, the badge breathes so the screen feels alive.
 */
@Composable
private fun CaptureStatusCard(
    modifier: Modifier,
    trackingEnabled: Boolean,
    hasPermission: Boolean,
    listenerConnected: Boolean,
    onTrackingChanged: (Boolean) -> Unit,
    onPermissionAction: () -> Unit,
    onReconnect: () -> Unit
) {
    val captureState = when {
        !hasPermission -> CaptureState.AccessNeeded
        !trackingEnabled -> CaptureState.Paused
        !listenerConnected -> CaptureState.Reconnecting
        else -> CaptureState.Recording
    }
    val title = when (captureState) {
        CaptureState.Recording -> stringResource(R.string.home_status_recording)
        CaptureState.Paused -> stringResource(R.string.home_status_paused)
        CaptureState.Reconnecting -> stringResource(R.string.home_status_reconnecting)
        CaptureState.AccessNeeded -> stringResource(R.string.home_status_access_needed)
    }
    val icon = when (captureState) {
        CaptureState.Recording -> ImageVector.vectorResource(R.drawable.ic_nh_recording)
        CaptureState.Paused -> ImageVector.vectorResource(R.drawable.ic_nh_paused)
        CaptureState.Reconnecting -> Icons.Default.Sync
        CaptureState.AccessNeeded -> Icons.Default.Warning
    }
    val scheme = MaterialTheme.colorScheme
    val accent by animateColorAsState(
        when (captureState) {
            CaptureState.Recording -> scheme.primary
            CaptureState.Paused -> scheme.outline
            CaptureState.Reconnecting -> scheme.tertiary
            CaptureState.AccessNeeded -> scheme.error
        },
        label = "statusAccent"
    )
    val container by animateColorAsState(
        when (captureState) {
            CaptureState.AccessNeeded -> scheme.errorContainer.copy(alpha = 0.55f)
            else -> accent.copy(alpha = 0.14f)
        },
        label = "statusContainer"
    )

    AppCard(
        modifier = modifier.fillMaxWidth(),
        onClick = when (captureState) {
            CaptureState.Reconnecting -> onReconnect
            CaptureState.AccessNeeded -> onPermissionAction
            else -> null
        },
        colors = AppCardDefaults.colors(containerColor = container)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(contentAlignment = Alignment.Center) {
                // A soft halo behind the badge pulses while recording
                if (captureState == CaptureState.Recording) {
                    Box(
                        Modifier
                            .size(52.dp)
                            .pulsing(minScale = 0.78f, breaths = 5)
                            .clip(CircleShape)
                            .background(accent.copy(alpha = 0.18f))
                    )
                }
                AnimatedContent(
                    targetState = icon,
                    transitionSpec = { (fadeIn() + scaleIn(initialScale = 0.6f)) togetherWith fadeOut() },
                    label = "statusIcon"
                ) { target ->
                    IconBadge(target, accent = accent, containerColor = accent.copy(alpha = 0.22f), size = 44.dp)
                }
            }
            Spacer(Modifier.width(14.dp))
            AnimatedText(
                text = title,
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = scheme.onSurface
            )
            if (captureState == CaptureState.AccessNeeded) {
                Button(onClick = onPermissionAction) {
                    Text(stringResource(R.string.home_status_allow))
                }
            } else {
                Switch(
                    checked = trackingEnabled && hasPermission,
                    onCheckedChange = onTrackingChanged
                )
            }
        }
    }
}

/** Amber one-liner with its fix as a button; the button text says what happens. */
@Composable
private fun WarningRow(
    modifier: Modifier,
    icon: ImageVector,
    title: String,
    action: String,
    onAction: () -> Unit
) {
    AppCard(
        modifier = modifier.fillMaxWidth(),
        onClick = onAction,
        colors = AppCardDefaults.colors(
            containerColor = AccentColors.Amber.copy(alpha = 0.16f)
        )
    ) {
        Row(
            modifier = Modifier.padding(start = 12.dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconBadge(icon, accent = AccentColors.Amber, size = 34.dp)
            Spacer(Modifier.width(12.dp))
            Text(
                text = title,
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.titleSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            FilledTonalButton(onClick = onAction) { Text(action) }
        }
    }
}

/**
 * Today, Apps and Notes wall as one row of colored tiles (Trash lives in History). Today's count rides on the bell like an
 * app-icon badge and opens Insights for the breakdown.
 */
@Composable
private fun ShortcutTiles(
    modifier: Modifier,
    todayCount: Int,
    selectedApps: Int,
    noteCount: Int,
    onToday: () -> Unit,
    onManageApps: () -> Unit,
    onNotes: () -> Unit
) {
    Row(modifier = modifier, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        ShortcutTile(
            Modifier.weight(1f).appearIn(3),
            Icons.Outlined.Notifications,
            stringResource(R.string.date_today),
            AccentColors.Blue,
            onToday,
            badge = todayCount
        )
        ShortcutTile(
            Modifier.weight(1f).appearIn(4),
            ImageVector.vectorResource(R.drawable.ic_nh_apps_saved),
            stringResource(R.string.home_stat_apps),
            AccentColors.Green,
            onManageApps,
            badge = selectedApps
        )
        ShortcutTile(
            Modifier.weight(1f).appearIn(5),
            Icons.AutoMirrored.Outlined.StickyNote2,
            stringResource(R.string.notes_wall_title),
            AccentColors.Amber,
            onNotes,
            badge = noteCount
        )
    }
}

@Composable
private fun ShortcutTile(
    modifier: Modifier,
    icon: ImageVector,
    label: String,
    accent: Color,
    onClick: () -> Unit,
    badge: Int? = null
) {
    AppCard(modifier = modifier, onClick = onClick) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Box {
                IconBadge(icon, accent = accent, size = 40.dp)
                // A solid count on the badge's corner, like an app-icon badge
                if (badge != null) {
                    AnimatedText(
                        text = badge.toString(),
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .offset(x = 12.dp, y = (-4).dp)
                            .clip(RoundedCornerShape(50))
                            .background(accent)
                            .padding(horizontal = 5.dp),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                }
            }
            Text(
                label,
                style = MaterialTheme.typography.labelLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                autoSize = fitToWidth(MaterialTheme.typography.labelLarge.fontSize)
            )
        }
    }
}

/** The greeting's line for this hour: morning 5–11, afternoon 12–16, evening 17–21, night otherwise. */
@StringRes
internal fun greetingFor(hour: Int): Int = when (hour) {
    in 5..11 -> R.string.home_greeting_morning
    in 12..16 -> R.string.home_greeting_afternoon
    in 17..21 -> R.string.home_greeting_evening
    else -> R.string.home_greeting_night
}

/**
 * Under the greeting title: how many notifications were kept safe
 * today.
 */
@Composable
private fun HomeGreeting(modifier: Modifier, savedToday: Int) {
    Column(modifier = modifier.fillMaxWidth()) {
        AnimatedContent(
            targetState = savedToday,
            transitionSpec = { fadeIn() togetherWith fadeOut() },
            label = "greeting-count"
        ) { count ->
            Text(
                text = pluralStringResource(R.plurals.home_greeting_saved_today, count, count),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
