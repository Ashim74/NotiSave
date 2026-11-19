package com.droidnova.notificationhistory.widget

import android.content.Context
import android.os.Build
import android.content.Intent
import android.text.format.DateUtils
import androidx.annotation.DrawableRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.datastore.preferences.core.Preferences
import androidx.glance.ColorFilter
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalContext
import androidx.glance.action.Action
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.lazy.LazyColumn
import androidx.glance.appwidget.lazy.items
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.state.getAppWidgetState
import androidx.glance.background
import androidx.glance.currentState
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.state.PreferencesGlanceStateDefinition
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextAlign
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import com.droidnova.notificationhistory.MainActivity
import com.droidnova.notificationhistory.R
import com.droidnova.notificationhistory.presentation.navigation.LaunchAction
import com.droidnova.notificationhistory.utils.Analytics
import java.text.DateFormat

/**
 * Premium home-screen widget: the newest saved notifications. Free users get an unlock prompt,
 * and while app lock is on it shows no content at all.
 */
class RecentNotificationsWidget : GlanceAppWidget() {

    override val stateDefinition = PreferencesGlanceStateDefinition

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val startVersion = getAppWidgetState<Preferences>(context, stateDefinition, id)[WidgetUpdater.VERSION_KEY]
        val initial = WidgetDataLoader.load(context)
        provideContent {
            // WidgetUpdater bumps the version on every history change; reload when it moves.
            val version = currentState(WidgetUpdater.VERSION_KEY)
            var data by remember { mutableStateOf(initial) }
            LaunchedEffect(version) {
                if (version != startVersion) data = WidgetDataLoader.load(context)
            }
            GlanceTheme { WidgetContent(data) }
        }
    }
}

class RecentNotificationsWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = RecentNotificationsWidget()

    override fun onEnabled(context: Context) {
        super.onEnabled(context)
        // The context-taking overload: the app's UI may never have run in this process.
        Analytics.log(context, Analytics.WIDGET_ADDED)
    }
}

/**
 * Opens the app on [open]. CLEAR_TOP without SINGLE_TOP recreates a running activity, so the
 * launch action is honored even when the app is already open.
 */
private fun openApp(context: Context, open: String): Action = actionStartActivity(
    Intent(context, MainActivity::class.java).apply {
        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        putExtra(LaunchAction.EXTRA_OPEN, open)
    }
)

@Composable
private fun WidgetContent(data: WidgetData) {
    val context = LocalContext.current
    val openHistory = openApp(context, LaunchAction.OPEN_HISTORY)
    Column(
        modifier = GlanceModifier
            .fillMaxSize()
            .roundedBackground(GlanceTheme.colors.widgetBackground, 20.dp, R.drawable.widget_round_20)
            .padding(horizontal = 12.dp, vertical = 10.dp)
    ) {
        Header(onClick = openHistory)
        Spacer(GlanceModifier.height(6.dp))
        when (data) {
            WidgetData.NotPremium -> Message(
                text = context.getString(R.string.widget_premium_message),
                action = context.getString(R.string.widget_premium_action),
                onClick = openApp(context, LaunchAction.OPEN_PREMIUM)
            )
            WidgetData.Locked -> Message(
                text = context.getString(R.string.widget_locked_message),
                action = context.getString(R.string.widget_open_app),
                onClick = openHistory
            )
            is WidgetData.Recent -> if (data.rows.isEmpty()) {
                Message(
                    text = context.getString(R.string.widget_empty_message),
                    action = null,
                    onClick = openHistory
                )
            } else {
                LazyColumn(modifier = GlanceModifier.fillMaxSize()) {
                    items(data.rows, itemId = { it.id }) { row ->
                        NotificationRow(row, onClick = openHistory)
                    }
                }
            }
        }
    }
}

@Composable
private fun Header(onClick: Action) {
    val context = LocalContext.current
    Row(
        modifier = GlanceModifier.fillMaxWidth().clickable(onClick),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Image(
            provider = ImageProvider(R.drawable.ic_nh_history),
            contentDescription = null,
            colorFilter = ColorFilter.tint(GlanceTheme.colors.primary),
            modifier = GlanceModifier.size(18.dp)
        )
        Spacer(GlanceModifier.width(8.dp))
        Text(
            text = context.getString(R.string.widget_title),
            style = TextStyle(
                color = GlanceTheme.colors.onSurface,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold
            ),
            maxLines = 1
        )
    }
}

@Composable
private fun NotificationRow(row: WidgetRow, onClick: Action) {
    Column(modifier = GlanceModifier.fillMaxWidth().padding(vertical = 3.dp)) {
        Row(
            modifier = GlanceModifier
                .fillMaxWidth()
                .roundedBackground(GlanceTheme.colors.secondaryContainer, 14.dp, R.drawable.widget_round_14)
                .padding(horizontal = 10.dp, vertical = 8.dp)
                .clickable(onClick),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Image(
                provider = row.icon?.let(::ImageProvider) ?: ImageProvider(R.drawable.ic_nh_history),
                contentDescription = row.appName,
                modifier = GlanceModifier.size(30.dp)
            )
            Spacer(GlanceModifier.width(10.dp))
            Column(modifier = GlanceModifier.defaultWeight()) {
                Row(modifier = GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = row.title,
                        style = TextStyle(
                            color = GlanceTheme.colors.onSecondaryContainer,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium
                        ),
                        maxLines = 1,
                        modifier = GlanceModifier.defaultWeight()
                    )
                    Spacer(GlanceModifier.width(6.dp))
                    Text(
                        text = formatWidgetTime(row.receivedAt),
                        style = TextStyle(color = GlanceTheme.colors.onSurfaceVariant, fontSize = 12.sp),
                        maxLines = 1
                    )
                }
                if (row.message.isNotBlank()) {
                    Text(
                        text = row.message,
                        style = TextStyle(color = GlanceTheme.colors.onSurfaceVariant, fontSize = 13.sp),
                        maxLines = 2
                    )
                }
            }
        }
    }
}

/** A centered note with an optional action label, for the non-list states. */
@Composable
private fun Message(text: String, action: String?, onClick: Action) {
    Box(
        modifier = GlanceModifier.fillMaxSize().clickable(onClick),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = text,
                style = TextStyle(
                    color = GlanceTheme.colors.onSurfaceVariant,
                    fontSize = 13.sp,
                    textAlign = TextAlign.Center
                )
            )
            if (action != null) {
                Spacer(GlanceModifier.height(8.dp))
                Text(
                    text = action,
                    modifier = GlanceModifier
                        .roundedBackground(GlanceTheme.colors.primary, 50.dp, R.drawable.widget_round_50)
                        .padding(horizontal = 14.dp, vertical = 6.dp),
                    style = TextStyle(
                        color = GlanceTheme.colors.onPrimary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium
                    )
                )
            }
        }
    }
}

/** Time for today's rows ("2:14 PM"), the date for older ones ("6 Nov"). */
private fun formatWidgetTime(receivedAt: Long): String =
    DateUtils.formatSameDayTime(receivedAt, System.currentTimeMillis(), DateFormat.SHORT, DateFormat.SHORT)
        .toString()

/**
 * A rounded [color] background. Glance can only round corners from Android 12 (API 31); before
 * that the white rounded [shape] drawable is drawn tinted in [color] instead.
 */
private fun GlanceModifier.roundedBackground(
    color: ColorProvider,
    radius: Dp,
    @DrawableRes shape: Int
): GlanceModifier =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        background(color).cornerRadius(radius)
    } else {
        background(ImageProvider(shape), colorFilter = ColorFilter.tint(color))
    }
