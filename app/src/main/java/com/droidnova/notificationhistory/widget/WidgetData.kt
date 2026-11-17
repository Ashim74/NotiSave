package com.droidnova.notificationhistory.widget

import android.content.Context
import android.graphics.Bitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import com.droidnova.notificationhistory.core.apps.AppInfoCache
import com.droidnova.notificationhistory.core.lock.AppLock
import com.droidnova.notificationhistory.data.datastore.UserPreferences
import com.droidnova.notificationhistory.data.db.AppDatabase
import com.droidnova.notificationhistory.utils.CrashReporter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext

/** What the recent-notifications widget shows. */
sealed interface WidgetData {
    /** The widget is a Premium feature; free users see an unlock prompt. */
    data object NotPremium : WidgetData

    /** App lock is on: nothing from the history may show on the home screen. */
    data object Locked : WidgetData

    data class Recent(val rows: List<WidgetRow>) : WidgetData
}

data class WidgetRow(
    val id: Long,
    val appName: String,
    val title: String,
    val message: String,
    val receivedAt: Long,
    val icon: Bitmap?
)

internal object WidgetDataLoader {

    /** Enough to fill a tall widget; RemoteViews carry every row's icon, so keep it bounded. */
    private const val MAX_ROWS = 15

    suspend fun load(context: Context): WidgetData = withContext(Dispatchers.IO) {
        runCatching { loadOrThrow(context.applicationContext) }
            .onFailure(CrashReporter::record)
            // On a failing read show nothing rather than stale or partial content.
            .getOrDefault(WidgetData.Recent(emptyList()))
    }

    private suspend fun loadOrThrow(context: Context): WidgetData {
        val prefs = UserPreferences(context)
        if (!prefs.isPremium.first()) return WidgetData.NotPremium
        // Checked on every refresh, so turning the lock on hides the content at once.
        if (AppLock.get(context).isEnabled.first()) return WidgetData.Locked

        val dao = AppDatabase.getInstance(context).notificationDao()
        val entities = dao.getHistoryPage(
            packageName = null,
            // Hidden apps stay hidden here too.
            excludedPackages = prefs.hiddenApps.first().toList(),
            searchQuery = "",
            startInclusive = Long.MIN_VALUE,
            endExclusive = Long.MAX_VALUE,
            cursorReceivedAt = null,
            cursorId = null,
            limit = MAX_ROWS,
            archived = false,
            pinned = null
        )
        val pm = context.packageManager
        return WidgetData.Recent(
            entities.map { entity ->
                val appName = AppInfoCache.label(pm, entity.packageName)
                WidgetRow(
                    id = entity.id,
                    appName = appName,
                    title = entity.title.ifBlank { appName },
                    message = entity.message,
                    receivedAt = entity.receivedAt,
                    icon = AppInfoCache.loadIcon(pm, entity.packageName)?.asAndroidBitmap()
                )
            }
        )
    }
}
