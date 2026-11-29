package com.droidnova.notificationhistory.presentation.screens.alerts

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.PriorityHigh
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.droidnova.notificationhistory.MainViewModel
import com.droidnova.notificationhistory.R
import com.droidnova.notificationhistory.core.apps.AppInfoCache
import com.droidnova.notificationhistory.data.mapper.convertEntityToModel
import com.droidnova.notificationhistory.data.model.NotificationModel
import com.droidnova.notificationhistory.presentation.components.AddWordField
import com.droidnova.notificationhistory.presentation.components.GroupRowGap
import com.droidnova.notificationhistory.presentation.components.HistoryAppIcon
import com.droidnova.notificationhistory.presentation.components.IconBadge
import com.droidnova.notificationhistory.presentation.components.ListRow
import com.droidnova.notificationhistory.presentation.components.NotificationDetailsDialog
import com.droidnova.notificationhistory.presentation.components.ScreenTopBar
import com.droidnova.notificationhistory.presentation.components.SectionHeader
import com.droidnova.notificationhistory.presentation.components.groupedShape
import com.droidnova.notificationhistory.presentation.ui.theme.AccentColors
import com.droidnova.notificationhistory.presentation.ui.theme.Dimens

private const val PREVIEW_COUNT = 5

/**
 * One keyword's own settings: on/off, important, which apps and senders it listens to, and
 * what it caught over the last week with these settings. Delete is in the top bar.
 */
@Composable
fun KeywordRuleScreen(entry: String, navController: NavController, mainViewModel: MainViewModel) {
    val context = LocalContext.current
    val rules by mainViewModel.keywordRules.collectAsState()
    val savedApps by mainViewModel.savedApps.collectAsState()
    val scanReady by mainViewModel.keywordMatches.collectAsState()
    var opened by remember { mutableStateOf<NotificationModel?>(null) }
    LaunchedEffect(Unit) { mainViewModel.refreshKeywordScan() }

    val rule = rules.firstOrNull { it.entry == entry }
    // Deleted (here or from a backup restore): nothing left to show.
    LaunchedEffect(rule == null, rules.isEmpty()) {
        if (rule == null && rules.isNotEmpty()) navController.popBackStack()
    }

    val apps = remember(savedApps, rule?.apps) {
        (savedApps + rule?.apps.orEmpty())
            .associateWith { AppInfoCache.label(context.packageManager, it) }
            .entries.sortedBy { it.value.lowercase() }
    }
    val lastWeek = remember(rule, scanReady) { rule?.let(mainViewModel::testKeyword).orEmpty() }

    Scaffold(
        topBar = {
            ScreenTopBar(
                title = entry,
                onBack = { navController.popBackStack() },
                actions = {
                    IconButton(onClick = {
                        mainViewModel.removeKeywordAlert(entry)
                        navController.popBackStack()
                    }) {
                        Icon(Icons.Outlined.Delete, contentDescription = stringResource(R.string.keyword_delete))
                    }
                }
            )
        },
        containerColor = MaterialTheme.colorScheme.background
    ) { padding ->
        if (rule == null) return@Scaffold
        val now = System.currentTimeMillis()
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(start = Dimens.ScreenHorizontal, end = Dimens.ScreenHorizontal, bottom = 16.dp)
        ) {
            item(key = "switches") {
                ListRow(
                    modifier = Modifier.padding(top = 4.dp, bottom = GroupRowGap / 2),
                    shape = groupedShape(0, 2),
                    title = stringResource(R.string.keyword_on),
                    value = when {
                        rule.isPaused -> stringResource(R.string.keyword_paused)
                        !rule.isActive(now) -> stringResource(R.string.keyword_muted_until, formatTime(rule.pausedUntil))
                        else -> null
                    },
                    leading = { IconBadge(Icons.Outlined.NotificationsActive, accent = AccentColors.Amber, size = 34.dp) },
                    trailing = {
                        Switch(
                            checked = rule.isActive(now),
                            onCheckedChange = { mainViewModel.setKeywordPaused(entry, paused = !it) }
                        )
                    }
                )
                ListRow(
                    modifier = Modifier.padding(vertical = GroupRowGap / 2),
                    shape = groupedShape(1, 2),
                    title = stringResource(R.string.keyword_important),
                    value = stringResource(R.string.keyword_important_hint),
                    leading = { IconBadge(Icons.Outlined.PriorityHigh, accent = AccentColors.Rose, size = 34.dp) },
                    trailing = {
                        Switch(
                            checked = rule.important,
                            onCheckedChange = { mainViewModel.setKeywordImportant(entry, it) }
                        )
                    }
                )
            }

            item(key = "last-week-header") {
                SectionHeader(stringResource(R.string.keyword_last_week), Modifier.padding(top = 14.dp, bottom = 6.dp))
                Text(
                    pluralStringResource(R.plurals.keyword_test_count, lastWeek.size, lastWeek.size),
                    modifier = Modifier.padding(start = 4.dp, bottom = 6.dp),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            val preview = lastWeek.take(PREVIEW_COUNT)
            itemsIndexed(preview, key = { _, row -> "match:${row.id}" }) { index, row ->
                ListRow(
                    modifier = Modifier.padding(vertical = GroupRowGap / 2),
                    shape = groupedShape(index, preview.size),
                    title = row.title.ifBlank { AppInfoCache.label(context.packageManager, row.packageName) },
                    value = row.message,
                    leading = { HistoryAppIcon(row.packageName, size = 30.dp) },
                    onClick = { opened = convertEntityToModel(context, row) }
                )
            }

            item(key = "senders-header") {
                SectionHeader(stringResource(R.string.keyword_senders_title), Modifier.padding(top = 14.dp, bottom = 6.dp))
                Text(
                    stringResource(R.string.keyword_senders_any),
                    modifier = Modifier.padding(start = 4.dp, bottom = 6.dp),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                AddWordField(
                    placeholder = stringResource(R.string.keyword_senders_hint),
                    leadingIcon = Icons.Outlined.Person,
                    onAdd = { name -> mainViewModel.setKeywordSenders(entry, rule.senders + name.trim()) },
                    modifier = Modifier.padding(bottom = 6.dp)
                )
            }
            val senders = rule.senders.toList()
            itemsIndexed(senders, key = { _, name -> "sender:$name" }) { index, name ->
                ListRow(
                    modifier = Modifier.padding(vertical = GroupRowGap / 2),
                    shape = groupedShape(index, senders.size),
                    title = name,
                    leading = { IconBadge(Icons.Outlined.Person, accent = AccentColors.Teal, size = 30.dp) },
                    trailing = {
                        IconButton(onClick = { mainViewModel.setKeywordSenders(entry, rule.senders - name) }) {
                            Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.remove))
                        }
                    }
                )
            }

            item(key = "apps-header") {
                SectionHeader(stringResource(R.string.keyword_apps_title), Modifier.padding(top = 14.dp, bottom = 6.dp))
                Text(
                    stringResource(R.string.keyword_apps_hint),
                    modifier = Modifier.padding(start = 4.dp, bottom = 6.dp),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            itemsIndexed(apps, key = { _, app -> "app:${app.key}" }) { index, app ->
                val checked = app.key in rule.apps
                val toggle = {
                    mainViewModel.setKeywordApps(entry, if (checked) rule.apps - app.key else rule.apps + app.key)
                }
                ListRow(
                    modifier = Modifier.padding(vertical = GroupRowGap / 2),
                    shape = groupedShape(index, apps.size),
                    title = app.value,
                    leading = { HistoryAppIcon(app.key, size = 30.dp) },
                    trailing = { Checkbox(checked = checked, onCheckedChange = { toggle() }) },
                    onClick = toggle
                )
            }
        }
    }

    opened?.let { notification ->
        NotificationDetailsDialog(notification = notification, onDismiss = { opened = null }, mainViewModel = mainViewModel)
    }
}
