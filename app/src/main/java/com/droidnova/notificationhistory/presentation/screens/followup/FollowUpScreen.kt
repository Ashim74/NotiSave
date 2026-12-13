package com.droidnova.notificationhistory.presentation.screens.followup

import android.content.Context
import android.content.Intent
import android.text.format.DateUtils
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.TaskAlt
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.navigation.NavController
import com.droidnova.notificationhistory.R
import com.droidnova.notificationhistory.presentation.components.EmptyState
import com.droidnova.notificationhistory.presentation.components.GroupRowGap
import com.droidnova.notificationhistory.presentation.components.HistoryAppIcon
import com.droidnova.notificationhistory.presentation.components.ListRow
import com.droidnova.notificationhistory.presentation.components.ScreenTopBar
import com.droidnova.notificationhistory.presentation.components.groupedShape
import com.droidnova.notificationhistory.presentation.ui.theme.Dimens
import com.droidnova.notificationhistory.service.FollowUps
import com.droidnova.notificationhistory.utils.CrashReporter

/**
 * Follow up: chats and missed calls swiped away unopened. A tap opens the app it came from and
 * takes the row off; Clear empties the list.
 */
@Composable
fun FollowUpScreen(navController: NavController) {
    val context = LocalContext.current
    var items by remember { mutableStateOf(FollowUps.items(context)) }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) items = FollowUps.items(context)
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    Scaffold(
        topBar = {
            ScreenTopBar(
                title = stringResource(R.string.follow_up_title),
                onBack = { navController.popBackStack() },
                actions = {
                    if (items.isNotEmpty()) {
                        TextButton(onClick = {
                            FollowUps.clear(context)
                            items = emptyList()
                        }) { Text(stringResource(R.string.follow_up_clear)) }
                    }
                }
            )
        },
        containerColor = MaterialTheme.colorScheme.background
    ) { padding ->
        if (items.isEmpty()) {
            EmptyState(
                title = stringResource(R.string.follow_up_empty),
                icon = Icons.Outlined.TaskAlt,
                modifier = Modifier.padding(padding).padding(top = 48.dp)
            )
            return@Scaffold
        }
        val missedCall = stringResource(R.string.follow_up_missed_call)
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(horizontal = Dimens.ScreenHorizontal, vertical = 8.dp)
        ) {
            itemsIndexed(items, key = { _, it -> "${it.packageName}|${it.title}" }) { index, item ->
                val time = DateUtils.getRelativeTimeSpanString(
                    item.at, System.currentTimeMillis(), DateUtils.MINUTE_IN_MILLIS
                ).toString()
                ListRow(
                    title = item.title,
                    value = "${if (item.call) missedCall else item.text} · $time",
                    leading = { HistoryAppIcon(packageName = item.packageName, size = 30.dp) },
                    shape = groupedShape(index, items.size),
                    modifier = Modifier.padding(bottom = GroupRowGap),
                    onClick = {
                        openApp(context, item.packageName)
                        FollowUps.remove(context, item.packageName, item.title)
                        items = FollowUps.items(context)
                    }
                )
            }
        }
    }
}

private fun openApp(context: Context, packageName: String) {
    runCatching {
        val intent = context.packageManager.getLaunchIntentForPackage(packageName) ?: return
        context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }.onFailure(CrashReporter::record)
}
