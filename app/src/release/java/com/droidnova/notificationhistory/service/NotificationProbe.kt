package com.droidnova.notificationhistory.service

import android.service.notification.StatusBarNotification

/** Release stub: the notification probe exists only in debug builds (see src/debug). */
object NotificationProbe {
    @Suppress("UNUSED_PARAMETER")
    fun posted(sbn: StatusBarNotification) = Unit

    @Suppress("UNUSED_PARAMETER")
    fun removed(sbn: StatusBarNotification, reason: Int) = Unit
}
