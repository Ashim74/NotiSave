package com.droidnova.notificationhistory.widget

import android.content.Context
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.state.updateAppWidgetState
import com.droidnova.notificationhistory.utils.CrashReporter
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Refreshes placed widgets after the history changes. Chat apps post in bursts, so requests are
 * debounced; nothing runs when no widget is on the home screen.
 *
 * A running Glance session keeps its composition, so bumping [VERSION_KEY] in the widget's state
 * is what makes it load fresh rows (see [RecentNotificationsWidget]).
 */
object WidgetUpdater {

    internal val VERSION_KEY = longPreferencesKey("data_version")

    private const val DEBOUNCE_MS = 1_500L

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var pending: Job? = null

    fun request(context: Context) {
        val appContext = context.applicationContext
        synchronized(this) {
            pending?.cancel()
            pending = scope.launch {
                delay(DEBOUNCE_MS)
                refresh(appContext)
            }
        }
    }

    private suspend fun refresh(context: Context) {
        runCatching {
            val ids = GlanceAppWidgetManager(context)
                .getGlanceIds(RecentNotificationsWidget::class.java)
            if (ids.isEmpty()) return
            val widget = RecentNotificationsWidget()
            val version = System.currentTimeMillis()
            ids.forEach { id ->
                updateAppWidgetState(context, id) { it[VERSION_KEY] = version }
                widget.update(context, id)
            }
        }.onFailure(CrashReporter::record)
    }
}
