package com.droidnova.notificationhistory.service

import android.content.Context
import android.graphics.Bitmap
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.core.graphics.drawable.toBitmap
import com.droidnova.notificationhistory.R
import com.droidnova.notificationhistory.utils.CrashReporter

/**
 * The app's own look on every notification it posts: the status-bar glyph tinted in the brand
 * teal, and the full-colour launcher icon as the large icon, so an alert is recognisable at a
 * glance (the small icon is always a one-colour silhouette).
 */
internal object NotificationLook {

    /** The brand teal (theme primary), used to tint the small icon. */
    private const val BRAND_COLOR = 0xFF006A6A.toInt()

    @Volatile private var cachedIcon: Bitmap? = null

    fun NotificationCompat.Builder.withAppLook(context: Context): NotificationCompat.Builder {
        setSmallIcon(R.drawable.ic_nh_history)
        setColor(BRAND_COLOR)
        appIcon(context)?.let(::setLargeIcon)
        return this
    }

    private fun appIcon(context: Context): Bitmap? = cachedIcon ?: runCatching {
        val res = context.resources
        val width = res.getDimensionPixelSize(android.R.dimen.notification_large_icon_width)
        val height = res.getDimensionPixelSize(android.R.dimen.notification_large_icon_height)
        ContextCompat.getDrawable(context, R.mipmap.ic_launcher_round)
            ?.toBitmap(width, height, Bitmap.Config.ARGB_8888)
    }.onFailure(CrashReporter::record).getOrNull()?.also { cachedIcon = it }
}
