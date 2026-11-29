package com.droidnova.notificationhistory.presentation.screens.alerts

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ManageSearch
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.droidnova.notificationhistory.MainViewModel
import com.droidnova.notificationhistory.R
import com.droidnova.notificationhistory.data.model.NotificationModel
import com.droidnova.notificationhistory.presentation.components.EmptyState
import com.droidnova.notificationhistory.presentation.components.GroupRowGap
import com.droidnova.notificationhistory.presentation.components.HistoryAppIcon
import com.droidnova.notificationhistory.presentation.components.ListRow
import com.droidnova.notificationhistory.presentation.components.NotificationDetailsDialog
import com.droidnova.notificationhistory.presentation.components.ScreenTopBar
import com.droidnova.notificationhistory.presentation.components.groupedShape
import com.droidnova.notificationhistory.presentation.ui.theme.Dimens

/** Every saved message of the last 30 days that matches a keyword, filterable by keyword. */
@Composable
fun KeywordMatchesScreen(navController: NavController, mainViewModel: MainViewModel) {
    val matches by mainViewModel.keywordMatches.collectAsState()
    val rules by mainViewModel.keywordRules.collectAsState()
    var filter by rememberSaveable { mutableStateOf<String?>(null) }
    var opened by remember { mutableStateOf<NotificationModel?>(null) }
    LaunchedEffect(Unit) { mainViewModel.refreshKeywordScan() }

    val shown = remember(matches, filter) {
        matches.orEmpty().filter { filter == null || it.entry == filter }
    }

    Scaffold(
        topBar = {
            ScreenTopBar(title = stringResource(R.string.keyword_matches_title), onBack = { navController.popBackStack() })
        },
        containerColor = MaterialTheme.colorScheme.background
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(start = Dimens.ScreenHorizontal, end = Dimens.ScreenHorizontal, bottom = 16.dp)
        ) {
            if (rules.size > 1) {
                item(key = "filters") {
                    Row(
                        modifier = Modifier
                            .horizontalScroll(rememberScrollState())
                            .padding(vertical = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilterChip(
                            selected = filter == null,
                            onClick = { filter = null },
                            label = { Text(stringResource(R.string.keyword_matches_all)) }
                        )
                        rules.forEach { rule ->
                            FilterChip(
                                selected = filter == rule.entry,
                                onClick = { filter = rule.entry },
                                label = { Text(rule.entry) }
                            )
                        }
                    }
                }
            }
            if (matches != null && shown.isEmpty()) {
                item(key = "empty") {
                    EmptyState(title = stringResource(R.string.keyword_matches_empty), icon = Icons.Outlined.ManageSearch)
                }
            }
            itemsIndexed(shown, key = { _, item -> item.notification.id }) { index, item ->
                val n = item.notification
                ListRow(
                    modifier = Modifier.padding(vertical = GroupRowGap / 2),
                    shape = groupedShape(index, shown.size),
                    title = n.title.ifBlank { n.appName },
                    value = listOf(item.word, n.receivedAt, n.text).filter { it.isNotBlank() }
                        .joinToString(stringResource(R.string.separator_dot)),
                    leading = { HistoryAppIcon(n.packageName, size = 34.dp) },
                    onClick = { opened = n }
                )
            }
        }
    }

    opened?.let { notification ->
        NotificationDetailsDialog(notification = notification, onDismiss = { opened = null }, mainViewModel = mainViewModel)
    }
}
