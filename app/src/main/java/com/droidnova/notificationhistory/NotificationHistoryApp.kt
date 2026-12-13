package com.droidnova.notificationhistory

import android.app.Application
import android.content.Context
import com.droidnova.notificationhistory.debug.SampleNotifications
import com.droidnova.notificationhistory.utils.AppLanguage
import com.droidnova.notificationhistory.service.DailyReminder
import com.droidnova.notificationhistory.service.FollowUps
import com.droidnova.notificationhistory.service.ListenerReconnector
import com.droidnova.notificationhistory.service.ListenerWatchdog
import com.droidnova.notificationhistory.utils.Analytics

class NotificationHistoryApp : Application() {

    override fun attachBaseContext(base: Context) = super.attachBaseContext(AppLanguage.wrap(base))

    override fun onCreate() {
        super.onCreate()
        // Before Android 13: alerts, the reminder and the widget read the app's own resources.
        AppLanguage.applyToApp(this)
        Analytics.init(this)
        // A listener left disabled by an interrupted reconnect is never bound again; undo that.
        ListenerReconnector.restoreListenerComponent(this)
        // Background recovery is opt-in. Every process start lines the watchdog and the boot
        // receiver up with the Settings switch, and cancels them while it is off.
        ListenerWatchdog.sync(this)
        // Evening reminder (on by default): one short job a day, cancelled while switched off.
        DailyReminder.sync(this)
        // Follow up (Premium): a 7 PM list of chats and missed calls swiped away unopened.
        FollowUps.sync(this)
        // Debug builds only: sample History rows on a fresh install (release stub does nothing).
        SampleNotifications.seedOnce(this)
    }
}
