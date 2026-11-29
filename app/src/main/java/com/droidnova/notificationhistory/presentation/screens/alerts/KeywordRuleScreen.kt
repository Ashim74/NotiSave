package com.droidnova.notificationhistory.presentation.screens.alerts

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.Apps
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Forum
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.InputChip
import androidx.compose.material3.InputChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.droidnova.notificationhistory.MainViewModel
import com.droidnova.notificationhistory.R
import com.droidnova.notificationhistory.core.apps.AppInfoCache
import com.droidnova.notificationhistory.data.model.NotificationModel
import com.droidnova.notificationhistory.presentation.components.CrownBadge
import com.droidnova.notificationhistory.presentation.components.GroupRowGap
import com.droidnova.notificationhistory.presentation.dialogs.PremiumUpsell
import com.droidnova.notificationhistory.presentation.components.HistoryAppIcon
import com.droidnova.notificationhistory.presentation.components.appCardBackground
import com.droidnova.notificationhistory.presentation.components.ListRow
import com.droidnova.notificationhistory.presentation.components.NotificationDetailsDialog
import com.droidnova.notificationhistory.presentation.components.ScreenTopBar
import com.droidnova.notificationhistory.presentation.components.groupedShape
import com.droidnova.notificationhistory.presentation.navigation.Screens
import com.droidnova.notificationhistory.presentation.ui.theme.AccentColors
import com.droidnova.notificationhistory.presentation.ui.theme.Dimens

private const val PREVIEW_COUNT = 5
private const val WEEK_MS = 7 * 24 * 60 * 60 * 1000L

/**
 * One keyword, kept simple: the word and this week's count, the Important switch, the
 * messages it caught, the apps it is limited to (with Add apps), and what adding apps does.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun KeywordRuleScreen(entry: String, navController: NavController, mainViewModel: MainViewModel) {
    val context = LocalContext.current
    val rules by mainViewModel.keywordRules.collectAsState()
    val savedApps by mainViewModel.savedApps.collectAsState()
    val matches by mainViewModel.keywordMatches.collectAsState()
    var opened by remember { mutableStateOf<NotificationModel?>(null) }
    var pickingApps by remember { mutableStateOf(false) }
    // Add apps and the full Matches list are Premium.
    val isPremium by mainViewModel.isPremium.collectAsState()
    var showPremium by remember { mutableStateOf(false) }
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
    // This keyword's messages over the scanned 30 days, newest first.
    // (Matched on its own, so a message another keyword also caught still shows here.)
    val messages = remember(matches, rule) { rule?.let(mainViewModel::keywordMessages).orEmpty() }
    val weekCount = remember(messages) {
        val since = System.currentTimeMillis() - WEEK_MS
        messages.count { it.receivedAtEpoch >= since }
    }
    val accent = keywordAccentFor(rules, entry)

    Scaffold(
        topBar = { ScreenTopBar(title = entry, onBack = { navController.popBackStack() }) },
        containerColor = MaterialTheme.colorScheme.background
    ) { padding ->
        if (rule == null) return@Scaffold
        val now = System.currentTimeMillis()
        val on = rule.isActive(now)
        LazyColumn(
            // No stretch past the ends: on some phones it slid the whole list and left a gap.
            overscrollEffect = null,
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(start = Dimens.ScreenHorizontal, end = Dimens.ScreenHorizontal, bottom = 24.dp)
        ) {
            // Messages this word caught; the full list is on the Matches screen.
            item(key = "messages-title") {
                // The top bar already names the keyword; this week's count (or paused) sits here.
                SectionTitle(
                    Icons.Outlined.Forum, accent, stringResource(R.string.keyword_messages_title),
                    hint = when {
                        rule.isPaused -> stringResource(R.string.keyword_paused)
                        !on -> stringResource(R.string.keyword_muted_until, formatTime(rule.pausedUntil))
                        else -> pluralStringResource(R.plurals.keyword_week_count, weekCount, weekCount)
                    },
                    first = true
                )
                if (matches != null && messages.isEmpty()) {
                    Text(
                        stringResource(R.string.keyword_messages_empty),
                        modifier = Modifier.padding(start = 40.dp),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            val preview = messages.take(PREVIEW_COUNT)
            itemsIndexed(preview, key = { _, n -> "message:${n.id}" }) { index, n ->
                val shape = groupedShape(index, preview.size)
                // Same look as History: the app's own color, not the theme's.
                ListRow(
                    modifier = Modifier
                        .padding(vertical = GroupRowGap / 2)
                        .appCardBackground(n.packageName, shape),
                    shape = shape,
                    containerColor = Color.Transparent,
                    valueColor = MaterialTheme.colorScheme.onSurface,
                    title = n.title.ifBlank { n.appName },
                    value = listOf(shortWhen(n.receivedAtEpoch), n.text).filter { it.isNotBlank() }
                        .joinToString(stringResource(R.string.separator_dot)),
                    leading = { HistoryAppIcon(n.packageName, size = 32.dp) },
                    onClick = { opened = n }
                )
            }
            if (messages.size > PREVIEW_COUNT) {
                item(key = "messages-all") {
                    TextButton(onClick = {
                        if (isPremium) navController.navigate(Screens.KeywordMatches.route) else showPremium = true
                    }) {
                        Text(
                            stringResource(R.string.keyword_see_all, messages.size),
                            color = AccentColors.Blue,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }

            // Apps this keyword is limited to: chips to remove, and Add apps.
            item(key = "apps") {
                SectionTitle(
                    Icons.Outlined.Apps, AccentColors.Green, stringResource(R.string.keyword_apps_title),
                    hint = if (rule.apps.isEmpty()) stringResource(R.string.keyword_apps_hint) else null
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    apps.filter { it.key in rule.apps }.forEach { app ->
                        InputChip(
                            selected = true,
                            onClick = { mainViewModel.setKeywordApps(entry, rule.apps - app.key) },
                            label = { Text(app.value, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            leadingIcon = { HistoryAppIcon(app.key, size = 18.dp) },
                            trailingIcon = {
                                Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.remove), modifier = Modifier.size(16.dp))
                            },
                            shape = RoundedCornerShape(50),
                            border = null,
                            colors = InputChipDefaults.inputChipColors(
                                selectedContainerColor = AccentColors.Green.copy(alpha = 0.16f),
                                selectedLabelColor = MaterialTheme.colorScheme.onSurface,
                                selectedTrailingIconColor = AccentColors.Green
                            )
                        )
                    }
                    AssistChip(
                        onClick = { if (isPremium) pickingApps = true else showPremium = true },
                        label = { Text(stringResource(R.string.keyword_add_apps), fontWeight = FontWeight.SemiBold) },
                        leadingIcon = {
                            if (isPremium) {
                                Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                            } else {
                                CrownBadge(size = 18.dp)
                            }
                        },
                        shape = RoundedCornerShape(50),
                        border = null,
                        colors = AssistChipDefaults.assistChipColors(
                            containerColor = AccentColors.Green,
                            labelColor = Color.White,
                            leadingIconContentColor = Color.White
                        )
                    )
                }
            }

            // Names added on an older screen: still shown so they can be removed.
            if (rule.senders.isNotEmpty()) {
                item(key = "senders") {
                    SectionTitle(Icons.Outlined.Person, AccentColors.Teal, stringResource(R.string.keyword_senders_title))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        rule.senders.forEach { name ->
                            InputChip(
                                selected = true,
                                onClick = { mainViewModel.setKeywordSenders(entry, rule.senders - name) },
                                label = { Text(name) },
                                trailingIcon = {
                                    Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.remove), modifier = Modifier.size(16.dp))
                                },
                                shape = RoundedCornerShape(50),
                                border = null,
                                colors = InputChipDefaults.inputChipColors(
                                    selectedContainerColor = AccentColors.Teal.copy(alpha = 0.16f),
                                    selectedLabelColor = MaterialTheme.colorScheme.onSurface,
                                    selectedTrailingIconColor = AccentColors.Teal
                                )
                            )
                        }
                    }
                }
            }

            // What adding apps does, in plain words.
            item(key = "explain") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 24.dp)
                        .clip(RoundedCornerShape(20.dp))
                        .background(AccentColors.Blue.copy(alpha = 0.10f))
                        .padding(14.dp)
                ) {
                    Icon(Icons.Outlined.Info, contentDescription = null, tint = AccentColors.Blue, modifier = Modifier.size(20.dp))
                    Text(
                        stringResource(R.string.keyword_apps_explain),
                        modifier = Modifier.padding(start = 10.dp),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }

            item(key = "delete") {
                OutlinedButton(
                    onClick = {
                        mainViewModel.removeKeywordAlert(entry)
                        navController.popBackStack()
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 20.dp),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error)
                ) {
                    Icon(Icons.Outlined.Delete, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.keyword_delete))
                }
            }
        }

        if (pickingApps) {
            AppPickerSheet(
                apps = apps,
                chosen = rule.apps,
                onToggle = { pkg ->
                    mainViewModel.setKeywordApps(entry, if (pkg in rule.apps) rule.apps - pkg else rule.apps + pkg)
                },
                onDismiss = { pickingApps = false }
            )
        }
    }

    opened?.let { notification ->
        NotificationDetailsDialog(notification = notification, onDismiss = { opened = null }, mainViewModel = mainViewModel)
    }
    PremiumUpsell(mainViewModel, visible = showPremium, onDismiss = { showPremium = false })
}

/** Every saved app with a checkbox and a search box; ticks apply right away. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AppPickerSheet(
    apps: List<Map.Entry<String, String>>,
    chosen: Set<String>,
    onToggle: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var query by remember { mutableStateOf("") }
    val shown = remember(apps, query) {
        if (query.isBlank()) apps else apps.filter { it.value.contains(query.trim(), ignoreCase = true) }
    }
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Text(
            stringResource(R.string.keyword_apps_choose),
            modifier = Modifier.padding(horizontal = 20.dp),
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.SemiBold
        )
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            placeholder = { Text(stringResource(R.string.search_apps_hint)) },
            leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
            singleLine = true,
            shape = RoundedCornerShape(50)
        )
        LazyColumn(
            // No stretch past the ends: on some phones it slid the whole list and left a gap.
            overscrollEffect = null,
            modifier = Modifier.heightIn(max = 520.dp),
            contentPadding = PaddingValues(bottom = 24.dp)
        ) {
            items(shown, key = { it.key }) { app ->
                val checked = app.key in chosen
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onToggle(app.key) }
                        .padding(horizontal = 20.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    HistoryAppIcon(app.key, size = 32.dp)
                    Text(
                        app.value,
                        modifier = Modifier.padding(start = 14.dp).weight(1f),
                        style = MaterialTheme.typography.bodyLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Checkbox(checked = checked, onCheckedChange = { onToggle(app.key) })
                }
            }
        }
    }
}

/** A section's colored icon and title, with an optional one-line explanation under it. */
@Composable
private fun SectionTitle(icon: ImageVector, accent: Color, title: String, hint: String? = null, first: Boolean = false) {
    Column(Modifier.padding(top = if (first) 8.dp else 22.dp, bottom = 8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Surface(shape = CircleShape, color = accent.copy(alpha = 0.16f)) {
                Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.padding(6.dp).size(18.dp))
            }
            Text(
                title,
                modifier = Modifier.padding(start = 10.dp),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )
        }
        if (hint != null) {
            Text(
                hint,
                modifier = Modifier.padding(start = 40.dp, top = 2.dp),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
