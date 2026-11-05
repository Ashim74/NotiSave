package com.droidnova.notificationhistory

import android.app.Application
import com.droidnova.notificationhistory.service.DailyReminder
import com.droidnova.notificationhistory.service.ListenerReconnector
import com.droidnova.notificationhistory.service.ListenerWatchdog
import com.droidnova.notificationhistory.utils.Analytics

class NotificationHistoryApp : Application() {

    override fun onCreate() {
        super.onCreate()
        Analytics.init(this)
        // A listener left disabled by an interrupted reconnect is never bound again; undo that.
        ListenerReconnector.restoreListenerComponent(this)
        // Background recovery is opt-in. Every process start lines the watchdog and the boot
        // receiver up with the Settings switch, and cancels them while it is off.
        ListenerWatchdog.sync(this)
        // Evening reminder (on by default): one short job a day, cancelled while switched off.
        DailyReminder.sync(this)
    }
}
