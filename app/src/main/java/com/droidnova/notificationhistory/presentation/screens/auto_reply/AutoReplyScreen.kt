package com.droidnova.notificationhistory.presentation.screens.auto_reply

import com.droidnova.notificationhistory.presentation.components.CrownBadge
import android.app.TimePickerDialog
import android.text.format.DateFormat
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Reply
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Lightbulb
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.People
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Repeat
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.droidnova.notificationhistory.MainViewModel
import com.droidnova.notificationhistory.R
import com.droidnova.notificationhistory.data.model.TimeOfDayRange
import com.droidnova.notificationhistory.presentation.components.AppCardDefaults
import com.droidnova.notificationhistory.presentation.components.IconBadge
import com.droidnova.notificationhistory.presentation.components.ListRow
import com.droidnova.notificationhistory.presentation.components.ScreenTopBar
import com.droidnova.notificationhistory.presentation.dialogs.PremiumUpsell
import com.droidnova.notificationhistory.presentation.screens.alerts.formatMinute
import com.droidnova.notificationhistory.presentation.screens.alerts.formatRange
import com.droidnova.notificationhistory.presentation.ui.theme.AccentColors
import com.droidnova.notificationhistory.presentation.ui.theme.Dimens
import com.droidnova.notificationhistory.service.AutoReply
import com.droidnova.notificationhistory.service.AutoReplyRepeat
import com.droidnova.notificationhistory.service.AutoReplySettings
import com.droidnova.notificationhistory.service.AutoReplyWhen
import com.droidnova.notificationhistory.utils.about_utils.IntentUtil

/** WhatsApp auto reply: a switch, the message, and three rows (who gets it, when, and when again). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AutoReplyScreen(navController: NavController, mainViewModel: MainViewModel) {
    val context = LocalContext.current
    val loaded by mainViewModel.autoReply.collectAsState()
    val allowedApps by mainViewModel.allowedApps.collectAsState()
    val installed = remember {
        AutoReply.WHATSAPP_PACKAGES.filter { pkg ->
            runCatching { context.packageManager.getPackageInfo(pkg, 0) }.isSuccess
        }
    }

    val isPremium by mainViewModel.isPremium.collectAsState()
    var showPremium by remember { mutableStateOf(false) }
    var choosingWho by rememberSaveable { mutableStateOf(false) }
    // Once shown, the row stays for this visit, so its switch can be turned back off.
    var offeredSaving by rememberSaveable { mutableStateOf(false) }
    var choosingWhen by rememberSaveable { mutableStateOf(false) }
    var choosingRepeat by rememberSaveable { mutableStateOf(false) }

    Scaffold(
        topBar = {
            ScreenTopBar(
                title = stringResource(R.string.auto_reply_title),
                onBack = { navController.popBackStack() },
                actions = { AutoReplyMenu() }
            )
        },
        containerColor = MaterialTheme.colorScheme.background
    ) { padding ->
        val settings = loaded?.forPlan(isPremium) ?: return@Scaffold
        val readyMade = stringResource(R.string.auto_reply_default)
        // What is typed counts only once Save is tapped; "Saved" then stays until the next change.
        var savedMessage by rememberSaveable { mutableStateOf(settings.message.ifBlank { readyMade }) }
        var message by rememberSaveable { mutableStateOf(savedMessage) }
        var justSaved by rememberSaveable { mutableStateOf(false) }
        val focusManager = LocalFocusManager.current
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = Dimens.ScreenHorizontal, vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            ListRow(
                title = stringResource(R.string.auto_reply_switch),
                leading = {
                    IconBadge(
                        Icons.AutoMirrored.Outlined.Reply,
                        accent = AccentColors.Green,
                        modifier = Modifier.size(38.dp)
                    )
                },
                trailing = { if (isPremium) Switch(checked = settings.enabled, onCheckedChange = null) else CrownBadge(size = 28.dp) },
                onClick = {
                    if (!isPremium) {
                        showPremium = true
                        return@ListRow
                    }
                    mainViewModel.setAutoReplyEnabled(!settings.enabled)
                    // Nothing is sent until someone is chosen.
                    if (!settings.enabled && settings.chosen.isEmpty()) choosingWho = true
                }
            )
            // Only messages the app saves can be answered.
            val notSaved = allowedApps?.let { allowed -> installed.filterNot { it in allowed } }.orEmpty()
            val offerSaving = settings.enabled && notSaved.isNotEmpty()
            LaunchedEffect(offerSaving) { if (offerSaving) offeredSaving = true }
            if (settings.enabled && (offerSaving || offeredSaving)) {
                ListRow(
                    title = stringResource(R.string.auto_reply_save_whatsapp),
                    leading = {
                        IconBadge(
                            Icons.Outlined.NotificationsActive,
                            accent = AccentColors.Amber,
                            modifier = Modifier.size(38.dp)
                        )
                    },
                    trailing = { Switch(checked = notSaved.isEmpty(), onCheckedChange = null) },
                    onClick = {
                        if (notSaved.isEmpty()) installed.forEach { mainViewModel.addToAllowedApps(it, false) }
                        else notSaved.forEach { mainViewModel.addToAllowedApps(it, true) }
                    }
                )
            }
            OutlinedTextField(
                value = message,
                onValueChange = {
                    message = it.take(AutoReply.MAX_MESSAGE_LENGTH)
                    if (message != savedMessage) justSaved = false
                },
                modifier = Modifier.fillMaxWidth(),
                label = { Text(stringResource(R.string.auto_reply_message)) },
                placeholder = { Text(readyMade) },
                minLines = 2,
                maxLines = 5,
                shape = MaterialTheme.shapes.medium,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences)
            )
            if (message != savedMessage) {
                Button(
                    onClick = {
                        message = message.trim().ifEmpty { readyMade }
                        savedMessage = message
                        justSaved = true
                        // The ready-made message is stored as empty, so it follows the app's language.
                        mainViewModel.setAutoReplyMessage(if (message == readyMade) "" else message)
                        focusManager.clearFocus()
                    },
                    modifier = Modifier.align(Alignment.End)
                ) {
                    Text(stringResource(R.string.btn_save))
                }
            } else if (justSaved) {
                Row(
                    modifier = Modifier
                        .align(Alignment.End)
                        .padding(horizontal = 4.dp)
                        .semantics { liveRegion = LiveRegionMode.Polite },
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        Icons.Filled.CheckCircle,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp),
                        tint = AccentColors.Green
                    )
                    Text(
                        stringResource(R.string.auto_reply_saved),
                        style = MaterialTheme.typography.titleSmall,
                        color = AccentColors.Green
                    )
                }
            }
            ListRow(
                title = stringResource(R.string.auto_reply_who_title),
                value = settings.chosen.values.sortedBy { it.lowercase() }.joinToString()
                    .ifEmpty { stringResource(R.string.auto_reply_choose) },
                leading = {
                    IconBadge(Icons.Outlined.People, accent = AccentColors.Blue, modifier = Modifier.size(38.dp))
                },
                onClick = { choosingWho = true }
            )
            ListRow(
                title = stringResource(R.string.auto_reply_when_title),
                value = if (settings.answerWhen == AutoReplyWhen.SET_TIME) formatRange(settings.hours)
                else stringResource(settings.answerWhen.label()),
                leading = {
                    IconBadge(Icons.Outlined.Schedule, accent = AccentColors.Amber, modifier = Modifier.size(38.dp))
                },
                onClick = { choosingWhen = true }
            )
            ListRow(
                title = stringResource(R.string.auto_reply_repeat_title),
                value = stringResource(settings.repeat.label()),
                leading = {
                    IconBadge(Icons.Outlined.Repeat, accent = AccentColors.Purple, modifier = Modifier.size(38.dp))
                },
                onClick = { choosingRepeat = true }
            )
            Text(
                stringResource(R.string.auto_reply_note),
                modifier = Modifier.padding(horizontal = 4.dp),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        if (choosingWho) {
            WhoSheet(
                chosen = settings.chosen.keys,
                load = mainViewModel::autoReplyPeople,
                onToggle = mainViewModel::toggleAutoReplyChosen,
                onDismiss = { choosingWho = false }
            )
        }
        if (choosingWhen) {
            WhenSheet(
                settings = settings,
                onSelect = mainViewModel::setAutoReplyWhen,
                onHours = mainViewModel::setAutoReplyHours,
                onDismiss = { choosingWhen = false }
            )
        }
        if (choosingRepeat) {
            ModalBottomSheet(onDismissRequest = { choosingRepeat = false }) {
                SheetTitle(R.string.auto_reply_repeat_title)
                AutoReplyRepeat.entries.forEach { repeat ->
                    Choice(repeat.label(), selected = repeat == settings.repeat) {
                        mainViewModel.setAutoReplyRepeat(repeat)
                        choosingRepeat = false
                    }
                }
                Spacer(Modifier.height(24.dp))
            }
        }
    }
    PremiumUpsell(mainViewModel, visible = showPremium, onDismiss = { showPremium = false })
}

@StringRes
private fun AutoReplyRepeat.label(): Int = when (this) {
    AutoReplyRepeat.AFTER_HOUR -> R.string.auto_reply_repeat_hour
    AutoReplyRepeat.AFTER_DAY -> R.string.auto_reply_repeat_day
    AutoReplyRepeat.NEVER -> R.string.auto_reply_repeat_never
}

@StringRes
private fun AutoReplyWhen.label(): Int = when (this) {
    AutoReplyWhen.ALWAYS -> R.string.auto_reply_when_always
    AutoReplyWhen.PHONE_LOCKED -> R.string.auto_reply_when_locked
    AutoReplyWhen.SET_TIME -> R.string.auto_reply_when_set_time
}

/** Always, only while the phone is locked, or between two times; those show once Set time is on. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun WhenSheet(
    settings: AutoReplySettings,
    onSelect: (AutoReplyWhen) -> Unit,
    onHours: (TimeOfDayRange) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val hours = settings.hours
    fun pick(minute: Int, onPicked: (Int) -> Unit) = TimePickerDialog(
        context,
        { _, hour, min -> onPicked(hour * 60 + min) },
        minute / 60,
        minute % 60,
        DateFormat.is24HourFormat(context)
    ).show()

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ) {
        SheetTitle(R.string.auto_reply_when_title)
        AutoReplyWhen.entries.forEach { option ->
            Choice(option.label(), selected = option == settings.answerWhen) {
                onSelect(option)
                if (option != AutoReplyWhen.SET_TIME) onDismiss()
            }
        }
        if (settings.answerWhen == AutoReplyWhen.SET_TIME) {
            Row(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // The same time twice is no window, so it is not taken.
                ListRow(
                    title = formatMinute(hours.startMinute),
                    value = stringResource(R.string.keyword_quiet_from),
                    modifier = Modifier.weight(1f),
                    onClick = {
                        pick(hours.startMinute) { if (it != hours.endMinute) onHours(hours.copy(startMinute = it)) }
                    }
                )
                ListRow(
                    title = formatMinute(hours.endMinute),
                    value = stringResource(R.string.keyword_quiet_to),
                    modifier = Modifier.weight(1f),
                    onClick = {
                        pick(hours.endMinute) { if (it != hours.startMinute) onHours(hours.copy(endMinute = it)) }
                    }
                )
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}

/** Suggestions by email to our support address (device details filled in), and how auto reply works. */
@Composable
private fun AutoReplyMenu() {
    val context = LocalContext.current
    var open by remember { mutableStateOf(false) }
    var showHow by rememberSaveable { mutableStateOf(false) }
    Box {
        IconButton(onClick = { open = true }) {
            Icon(Icons.Filled.MoreVert, contentDescription = stringResource(R.string.content_description_menu))
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            DropdownMenuItem(
                text = { Text(stringResource(R.string.menu_send_suggestions)) },
                leadingIcon = { Icon(Icons.Outlined.Lightbulb, contentDescription = null) },
                onClick = {
                    open = false
                    IntentUtil.sendSupportMail(context, isBug = false)
                }
            )
            DropdownMenuItem(
                text = { Text(stringResource(R.string.auto_reply_how_title)) },
                leadingIcon = { Icon(Icons.Outlined.Info, contentDescription = null) },
                onClick = {
                    open = false
                    showHow = true
                }
            )
        }
    }
    if (showHow) HowItWorksSheet(onDismiss = { showHow = false })
}

private val HOW_STEPS = listOf(
    R.string.auto_reply_how_1,
    R.string.auto_reply_how_2,
    R.string.auto_reply_how_3,
    R.string.auto_reply_how_4
)

/** When the message goes out, in four numbered steps. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun HowItWorksSheet(onDismiss: () -> Unit) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ) {
        Column(Modifier.verticalScroll(rememberScrollState())) {
            SheetTitle(R.string.auto_reply_how_title)
            HOW_STEPS.forEachIndexed { index, step ->
                Row(
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Text(
                        "${index + 1}.",
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(stringResource(step), style = MaterialTheme.typography.bodyLarge)
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun SheetTitle(@StringRes title: Int) {
    Text(
        stringResource(title),
        modifier = Modifier.padding(start = 20.dp, end = 20.dp, bottom = 6.dp),
        style = MaterialTheme.typography.titleLarge,
        fontWeight = FontWeight.SemiBold
    )
}

@Composable
private fun Choice(@StringRes label: Int, selected: Boolean, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .selectable(selected, role = Role.RadioButton, onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        RadioButton(selected = selected, onClick = null)
        Text(stringResource(label), modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
    }
}

/** Everyone who wrote one-to-one; only the ticked get the reply. Ticks apply right away. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun WhoSheet(
    chosen: Set<String>,
    load: suspend () -> List<Pair<String, String>>,
    onToggle: (String, String) -> Unit,
    onDismiss: () -> Unit
) {
    val people by produceState<List<Pair<String, String>>?>(null) { value = load() }
    var query by remember { mutableStateOf("") }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ) {
        SheetTitle(R.string.auto_reply_who_title)
        val all = people ?: return@ModalBottomSheet
        if (all.isEmpty()) {
            Text(
                stringResource(R.string.auto_reply_people_empty),
                modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 32.dp),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            return@ModalBottomSheet
        }
        // A short list needs no search box.
        if (all.size > 8) {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                placeholder = { Text(stringResource(R.string.content_description_search)) },
                leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                singleLine = true,
                shape = RoundedCornerShape(50)
            )
        }
        LazyColumn(
            // No stretch past the ends, as in the app picker of keyword alerts.
            overscrollEffect = null,
            modifier = Modifier.heightIn(max = 480.dp),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(all.filter { it.second.contains(query.trim(), ignoreCase = true) }, key = { it.first }) { (key, name) ->
                PersonCard(name, checked = key in chosen) { onToggle(key, name) }
            }
        }
    }
}

/** A name as a card; tapping anywhere on it ticks its box. */
@Composable
private fun PersonCard(name: String, checked: Boolean, onToggle: () -> Unit) {
    ListRow(
        title = name,
        modifier = Modifier.semantics {
            role = Role.Checkbox
            toggleableState = ToggleableState(checked)
        },
        leading = { IconBadge(Icons.Outlined.Person, accent = AccentColors.Green) },
        trailing = { Checkbox(checked = checked, onCheckedChange = null) },
        onClick = onToggle,
        containerColor = if (checked) MaterialTheme.colorScheme.primaryContainer else AppCardDefaults.containerColor()
    )
}
