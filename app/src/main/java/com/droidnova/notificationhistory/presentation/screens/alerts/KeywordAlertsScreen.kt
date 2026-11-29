package com.droidnova.notificationhistory.presentation.screens.alerts

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.outlined.Bedtime
import androidx.compose.material.icons.outlined.ManageSearch
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.PriorityHigh
import androidx.compose.material.icons.outlined.Sell
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.droidnova.notificationhistory.MainViewModel
import com.droidnova.notificationhistory.R
import com.droidnova.notificationhistory.data.model.TimeOfDayRange
import com.droidnova.notificationhistory.presentation.components.AddWordField
import com.droidnova.notificationhistory.presentation.components.AlertsBlockedBanner
import com.droidnova.notificationhistory.presentation.components.EmptyState
import com.droidnova.notificationhistory.presentation.components.GroupRowGap
import com.droidnova.notificationhistory.presentation.components.IconBadge
import com.droidnova.notificationhistory.presentation.components.ListRow
import com.droidnova.notificationhistory.presentation.components.ScreenTopBar
import com.droidnova.notificationhistory.presentation.components.SectionHeader
import com.droidnova.notificationhistory.presentation.components.appearIn
import com.droidnova.notificationhistory.presentation.components.groupedShape
import com.droidnova.notificationhistory.presentation.navigation.Screens
import com.droidnova.notificationhistory.presentation.ui.theme.AccentColors
import com.droidnova.notificationhistory.presentation.ui.theme.Dimens
import com.droidnova.notificationhistory.service.KeywordRule
import com.droidnova.notificationhistory.service.comparisonKey
import com.droidnova.notificationhistory.service.normalizeKeywordEntry
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

private const val WEEK_MS = 7 * 24 * 60 * 60 * 1000L

/**
 * Free: words that raise an alert when a newly saved notification contains one. Each
 * keyword opens its own settings; matches, quiet hours and ready-made words live here too.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun KeywordAlertsScreen(navController: NavController, mainViewModel: MainViewModel) {
    val rules by mainViewModel.keywordRules.collectAsState()
    val matches by mainViewModel.keywordMatches.collectAsState()
    val quietHours by mainViewModel.keywordQuietHours.collectAsState()
    var typed by remember { mutableStateOf("") }
    var showQuietHours by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { mainViewModel.refreshKeywordScan() }

    // Ready-made keywords, one tap to add; each disappears once added.
    val allSuggestions = stringArrayResource(R.array.keyword_suggestions)
    val suggestions = remember(rules, allSuggestions) {
        val added = rules.mapTo(HashSet()) { comparisonKey(it.entry) }
        allSuggestions.filter { comparisonKey(normalizeKeywordEntry(it)) !in added }
    }
    val weekCounts = remember(matches) {
        val since = System.currentTimeMillis() - WEEK_MS
        matches.orEmpty().filter { it.notification.receivedAtEpoch >= since }.groupingBy { it.entry }.eachCount()
    }
    // What the word being typed would have caught over the last week.
    val typedCount = remember(typed, matches) {
        if (typed.isBlank()) null else mainViewModel.testKeyword(KeywordRule(typed)).size
    }

    Scaffold(
        topBar = {
            ScreenTopBar(title = stringResource(R.string.settings_keyword_alerts), onBack = { navController.popBackStack() })
        },
        containerColor = MaterialTheme.colorScheme.background
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(bottom = 16.dp)
        ) {
            item(key = "blocked") {
                AlertsBlockedBanner(Modifier.padding(horizontal = Dimens.ScreenHorizontal, vertical = 4.dp))
            }
            item(key = "intro") {
                Text(
                    stringResource(R.string.keyword_intro),
                    modifier = Modifier
                        .padding(horizontal = Dimens.ScreenHorizontal + 4.dp, vertical = 6.dp)
                        .appearIn(0),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            item(key = "add") {
                AddWordField(
                    placeholder = stringResource(R.string.keyword_add_hint),
                    leadingIcon = Icons.Outlined.Sell,
                    onAdd = mainViewModel::addKeywordAlert,
                    onInputChange = { typed = it },
                    modifier = Modifier
                        .padding(horizontal = Dimens.ScreenHorizontal)
                        .padding(top = 10.dp)
                        .appearIn(1)
                )
                Text(
                    if (typedCount != null) {
                        pluralStringResource(R.plurals.keyword_test_count, typedCount, typedCount)
                    } else {
                        stringResource(R.string.keyword_group_hint)
                    },
                    modifier = Modifier.padding(horizontal = Dimens.ScreenHorizontal + 12.dp, vertical = 6.dp),
                    style = MaterialTheme.typography.bodySmall,
                    color = if (typedCount != null) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (suggestions.isNotEmpty()) {
                item(key = "suggestions") {
                    FlowRow(
                        modifier = Modifier
                            .padding(horizontal = Dimens.ScreenHorizontal)
                            .padding(bottom = 8.dp)
                            .appearIn(2),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        suggestions.forEach { suggestion ->
                            AssistChip(
                                onClick = { mainViewModel.addKeywordAlert(suggestion) },
                                label = { Text(suggestion) },
                                leadingIcon = {
                                    Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                }
                            )
                        }
                    }
                }
            }
            item(key = "tools") {
                Column(
                    Modifier
                        .padding(horizontal = Dimens.ScreenHorizontal)
                        .padding(top = 4.dp)
                        .appearIn(3)
                ) {
                    ListRow(
                        modifier = Modifier.padding(vertical = GroupRowGap / 2),
                        shape = groupedShape(0, 2),
                        title = stringResource(R.string.keyword_matches_title),
                        value = matches?.size?.let { pluralStringResource(R.plurals.keyword_matches_value, it, it) },
                        leading = { IconBadge(Icons.Outlined.ManageSearch, accent = AccentColors.Blue, size = 34.dp) },
                        onClick = { navController.navigate(Screens.KeywordMatches.route) }
                    )
                    ListRow(
                        modifier = Modifier.padding(vertical = GroupRowGap / 2),
                        shape = groupedShape(1, 2),
                        title = stringResource(R.string.keyword_quiet_hours),
                        value = quietHours?.let { formatRange(it) } ?: stringResource(R.string.keyword_quiet_hours_off),
                        leading = { IconBadge(Icons.Outlined.Bedtime, accent = AccentColors.Purple, size = 34.dp) },
                        onClick = { showQuietHours = true }
                    )
                }
            }
            if (rules.isEmpty()) {
                item(key = "empty") {
                    EmptyState(title = stringResource(R.string.keyword_empty), icon = Icons.Outlined.NotificationsActive)
                }
            } else {
                item(key = "list-header") {
                    SectionHeader(
                        stringResource(R.string.settings_keyword_alerts),
                        Modifier.padding(horizontal = Dimens.ScreenHorizontal).padding(top = 14.dp, bottom = 6.dp)
                    )
                }
                itemsIndexed(rules, key = { _, rule -> rule.entry }) { index, rule ->
                    KeywordRow(
                        rule = rule,
                        weekCount = weekCounts[rule.entry] ?: 0,
                        index = index,
                        count = rules.size,
                        onToggle = { on -> mainViewModel.setKeywordPaused(rule.entry, paused = !on) },
                        onOpen = { navController.navigate(Screens.KeywordRule.createRoute(rule.entry)) },
                        modifier = Modifier
                            .animateItem()
                            .padding(horizontal = Dimens.ScreenHorizontal, vertical = GroupRowGap / 2)
                    )
                }
            }
        }
    }

    if (showQuietHours) {
        QuietHoursDialog(
            initial = quietHours,
            onSave = {
                mainViewModel.setKeywordQuietHours(it)
                showQuietHours = false
            },
            onDismiss = { showQuietHours = false }
        )
    }
}

/** One keyword: its words, a one-line summary of its settings, and its on/off switch. */
@Composable
private fun KeywordRow(
    rule: KeywordRule,
    weekCount: Int,
    index: Int,
    count: Int,
    onToggle: (Boolean) -> Unit,
    onOpen: () -> Unit,
    modifier: Modifier = Modifier
) {
    val now = System.currentTimeMillis()
    val on = rule.isActive(now)
    val summary = buildList {
        when {
            rule.isPaused -> add(stringResource(R.string.keyword_paused))
            !on -> add(stringResource(R.string.keyword_muted_until, formatTime(rule.pausedUntil)))
        }
        add(pluralStringResource(R.plurals.keyword_week_count, weekCount, weekCount))
        if (rule.apps.isNotEmpty()) add(pluralStringResource(R.plurals.keyword_apps_count, rule.apps.size, rule.apps.size))
        if (rule.senders.isNotEmpty()) add(rule.senders.joinToString(", "))
        if (rule.important) add(stringResource(R.string.keyword_important))
    }.joinToString(stringResource(R.string.separator_dot))
    ListRow(
        modifier = modifier,
        shape = groupedShape(index, count),
        title = rule.entry,
        value = summary,
        leading = {
            IconBadge(
                if (rule.important) Icons.Outlined.PriorityHigh else Icons.Outlined.Sell,
                accent = if (on) AccentColors.Amber else MaterialTheme.colorScheme.outline,
                size = 34.dp
            )
        },
        trailing = { Switch(checked = on, onCheckedChange = onToggle) },
        onClick = onOpen
    )
}

/** Start and end of keyword quiet hours; Turn off clears them. */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
private fun QuietHoursDialog(initial: TimeOfDayRange?, onSave: (TimeOfDayRange?) -> Unit, onDismiss: () -> Unit) {
    var from by remember { mutableStateOf(initial?.startMinute ?: 22 * 60) }
    var to by remember { mutableStateOf(initial?.endMinute ?: 7 * 60) }
    var picking by remember { mutableStateOf<Boolean?>(null) } // true = from, false = to

    val editing = picking
    if (editing != null) {
        val context = LocalContext.current
        val start = if (editing) from else to
        val state = rememberTimePickerState(
            initialHour = start / 60,
            initialMinute = start % 60,
            is24Hour = android.text.format.DateFormat.is24HourFormat(context)
        )
        AlertDialog(
            onDismissRequest = { picking = null },
            title = { Text(stringResource(if (editing) R.string.keyword_quiet_from else R.string.keyword_quiet_to)) },
            text = { TimePicker(state = state) },
            confirmButton = {
                TextButton(onClick = {
                    val minute = state.hour * 60 + state.minute
                    if (editing) from = minute else to = minute
                    picking = null
                }) { Text(stringResource(R.string.reminder_time_save)) }
            },
            dismissButton = { TextButton(onClick = { picking = null }) { Text(stringResource(R.string.cancel)) } }
        )
        return
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Outlined.Bedtime, contentDescription = null) },
        title = { Text(stringResource(R.string.keyword_quiet_hours)) },
        text = {
            Column {
                Text(
                    stringResource(R.string.keyword_quiet_hours_hint),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                TimeRow(stringResource(R.string.keyword_quiet_from), from) { picking = true }
                TimeRow(stringResource(R.string.keyword_quiet_to), to) { picking = false }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onSave(if (from == to) null else TimeOfDayRange(from, to)) }
            ) { Text(stringResource(R.string.reminder_time_save)) }
        },
        dismissButton = {
            if (initial != null) {
                TextButton(onClick = { onSave(null) }) { Text(stringResource(R.string.keyword_turn_off)) }
            } else {
                TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
            }
        }
    )
}

@Composable
private fun TimeRow(label: String, minute: Int, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(top = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, modifier = Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
        TextButton(onClick = onClick) {
            Text(formatMinute(minute), style = MaterialTheme.typography.titleMedium)
        }
    }
}

private val shortTime: DateTimeFormatter = DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT)

private fun formatMinute(minute: Int): String = LocalTime.of(minute / 60, minute % 60).format(shortTime)

private fun formatRange(range: TimeOfDayRange): String =
    "${formatMinute(range.startMinute)} – ${formatMinute(range.endMinute)}"

internal fun formatTime(epochMillis: Long): String =
    java.time.Instant.ofEpochMilli(epochMillis).atZone(java.time.ZoneId.systemDefault()).toLocalTime().format(shortTime)
