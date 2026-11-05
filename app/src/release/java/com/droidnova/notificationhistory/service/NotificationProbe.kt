package com.droidnova.notificationhistory.service

import android.content.Context
import android.service.notification.StatusBarNotification

/** Release stub: the notification probe exists only in debug builds (see src/debug). */
object NotificationProbe {
    @Suppress("UNUSED_PARAMETER")
    fun posted(context: Context, sbn: StatusBarNotification) = Unit

    @Suppress("UNUSED_PARAMETER")
    fun removed(sbn: StatusBarNotification) = Unit
}
