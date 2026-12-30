package com.droidnova.notificationhistory.presentation.components

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.content.Context
import android.text.format.DateFormat
import android.text.format.DateUtils
import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AlarmOff
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.LightMode
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.droidnova.notificationhistory.R
import com.droidnova.notificationhistory.service.NotificationReminders
import com.droidnova.notificationhistory.service.LastPickedTime
import com.droidnova.notificationhistory.service.reminderTimes
import java.time.LocalDateTime
import java.time.ZoneId

/** Picks when to be reminded of one saved notification; a reminder already set can be removed. */
@Composable
fun ReminderSheet(notificationId: Long, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val haptic = rememberSoftHaptic()
    val current = remember(notificationId) { NotificationReminders.timeOf(context, notificationId) }

    TimeSheet(
        title = stringResource(R.string.notif_reminder_action),
        onPick = { at ->
            haptic()
            NotificationReminders.set(context, notificationId, at)
            GardenEffects.bloomFlowerOnce(context)
            Toast.makeText(
                context, context.getString(R.string.notif_reminder_set_for, formatReminderTime(context, at)), Toast.LENGTH_SHORT
            ).show()
            onDismiss()
        },
        onDismiss = onDismiss
    ) {
        if (current != null) {
            ReminderRow(
                Icons.Outlined.AlarmOff,
                stringResource(R.string.notif_reminder_remove),
                formatReminderTime(context, current),
                tint = MaterialTheme.colorScheme.error
            ) {
                NotificationReminders.cancel(context, notificationId)
                onDismiss()
            }
        }
    }
}

/**
 * Ready-made times plus a date and time picker; [onPick] only gets times still ahead.
 * [info] stays behind an icon beside the title. With [offerLastTime], the time the user last
 * picked by hand takes the place of "In 1 hour".
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun TimeSheet(
    title: String,
    onPick: (Long) -> Unit,
    onDismiss: () -> Unit,
    info: String? = null,
    offerLastTime: Boolean = false,
    footer: @Composable () -> Unit = {}
) {
    val context = LocalContext.current
    val times = remember { reminderTimes(LocalDateTime.now()) }
    val lastPicked = remember {
        // Not when a ready-made row already offers the same moment.
        if (offerLastTime) {
            LastPickedTime.next(context, LocalDateTime.now())?.takeIf { it != times.evening && it != times.tomorrow }
        } else null
    }
    var showInfo by rememberSaveable { mutableStateOf(false) }

    fun set(at: Long): Boolean {
        val ahead = at > System.currentTimeMillis()
        if (ahead) onPick(at) else Toast.makeText(context, R.string.notif_reminder_past, Toast.LENGTH_SHORT).show()
        return ahead
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLowest
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 8.dp, end = 8.dp, bottom = 12.dp)
        ) {
            Row(
                modifier = Modifier.padding(start = 16.dp, end = 4.dp, bottom = if (info == null) 8.dp else 0.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = title,
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                if (info != null) {
                    IconButton(onClick = { showInfo = !showInfo }) {
                        Icon(
                            Icons.Outlined.Info,
                            contentDescription = info,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
            if (info != null && showInfo) {
                Text(
                    text = info,
                    modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 8.dp),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            // It comes as a notification: say so while this app may not post any.
            AlertsBlockedBanner()
            if (lastPicked != null) {
                ReminderRow(Icons.Outlined.Schedule, lastPicked.label(context), null) { set(lastPicked.toEpochMs()) }
            } else {
                ReminderRow(Icons.Outlined.Schedule, stringResource(R.string.notif_reminder_hour), times.inAnHour.label(context)) {
                    set(System.currentTimeMillis() + DateUtils.HOUR_IN_MILLIS)
                }
            }
            times.evening?.let { evening ->
                ReminderRow(Icons.Outlined.DarkMode, stringResource(R.string.notif_reminder_evening), evening.label(context)) {
                    set(evening.toEpochMs())
                }
            }
            ReminderRow(Icons.Outlined.LightMode, stringResource(R.string.notif_reminder_tomorrow), // The label already says the day.
                DateUtils.formatDateTime(context, times.tomorrow.toEpochMs(), DateUtils.FORMAT_SHOW_TIME)) {
                set(times.tomorrow.toEpochMs())
            }
            ReminderRow(Icons.Outlined.CalendarMonth, stringResource(R.string.notif_reminder_pick), null) {
                pickDateTime(context) {
                    if (set(it.toEpochMs()) && offerLastTime) LastPickedTime.save(context, it)
                }
            }
            footer()
        }
    }
}

@Composable
private fun ReminderRow(
    icon: ImageVector,
    label: String,
    time: String?,
    tint: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .heightIn(min = 48.dp)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(22.dp))
        Spacer(Modifier.width(14.dp))
        Text(
            text = label,
            modifier = Modifier.weight(1f),
            style = MaterialTheme.typography.bodyLarge
        )
        if (time != null) {
            Spacer(Modifier.width(8.dp))
            Text(
                text = time,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

private fun pickDateTime(context: Context, onPicked: (LocalDateTime) -> Unit) {
    val start = LocalDateTime.now().plusHours(1)
    DatePickerDialog(
        context,
        { _, year, month, day ->
            TimePickerDialog(
                context,
                { _, hour, minute -> onPicked(LocalDateTime.of(year, month + 1, day, hour, minute)) },
                start.hour,
                start.minute,
                DateFormat.is24HourFormat(context)
            ).show()
        },
        start.year,
        start.monthValue - 1,
        start.dayOfMonth
    ).apply { datePicker.minDate = System.currentTimeMillis() - 1_000L }.show()
}

private fun LocalDateTime.toEpochMs(): Long = atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()

private fun LocalDateTime.label(context: Context): String = formatReminderTime(context, toEpochMs())

/** "7:00 PM" today, "Sat, Dec 20, 9:00 AM" on another day. */
internal fun formatReminderTime(context: Context, at: Long): String {
    val day = if (DateUtils.isToday(at)) 0 else {
        DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_SHOW_WEEKDAY or DateUtils.FORMAT_ABBREV_ALL
    }
    return DateUtils.formatDateTime(context, at, DateUtils.FORMAT_SHOW_TIME or day)
}
