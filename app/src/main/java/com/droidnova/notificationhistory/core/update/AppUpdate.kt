package com.droidnova.notificationhistory.core.update

import android.app.Activity
import android.content.Context
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.droidnova.notificationhistory.core.lock.AppLock
import com.droidnova.notificationhistory.utils.about_utils.IntentUtil
import com.google.android.play.core.appupdate.AppUpdateInfo
import com.google.android.play.core.appupdate.AppUpdateManager
import com.google.android.play.core.appupdate.AppUpdateManagerFactory
import com.google.android.play.core.appupdate.AppUpdateOptions
import com.google.android.play.core.install.model.AppUpdateType
import com.google.android.play.core.install.model.UpdateAvailability
import java.util.concurrent.TimeUnit

/** When the update sheet may show: not again for a few days once the user has seen it. */
object UpdatePolicy {
    const val QUIET_DAYS = 3L

    /** [lastAskedAt] is 0 before the first time; a clock set back since then doesn't silence it. */
    fun shouldAsk(lastAskedAt: Long, now: Long): Boolean =
        lastAskedAt == 0L || now < lastAskedAt || now - lastAskedAt >= TimeUnit.DAYS.toMillis(QUIET_DAYS)
}

/**
 * Asks Google Play whether a newer version is out ([available]) and updates to it inside the app:
 * Play shows its own screen, installs, and starts the app again. Play only answers for a copy
 * installed from it, so a build installed by hand never sees an update.
 */
class AppUpdate(
    private val activity: Activity,
    private val manager: AppUpdateManager = AppUpdateManagerFactory.create(activity)
) {
    private val prefs = activity.getSharedPreferences("app_update", Context.MODE_PRIVATE)
    private var info: AppUpdateInfo? = null

    /** A newer version is out, and it is time to say so. */
    var available by mutableStateOf(false)
        private set

    /** Call whenever the app comes to the front. */
    fun check() {
        manager.appUpdateInfo
            .addOnSuccessListener(activity) { found ->
                info = found
                when (found.updateAvailability()) {
                    UpdateAvailability.UPDATE_AVAILABLE ->
                        if (UpdatePolicy.shouldAsk(prefs.getLong(ASKED_AT, 0L), System.currentTimeMillis())) available = true
                    // Started earlier and left halfway: Play wants the app to bring its screen back.
                    UpdateAvailability.DEVELOPER_TRIGGERED_UPDATE_IN_PROGRESS -> start(found)
                    else -> available = false
                }
            }
            .addOnFailureListener(activity) { Log.d(TAG, "No update info: ${it.message}") }
    }

    fun later() = asked()

    fun update() {
        asked()
        val found = info
        if (found != null && found.isUpdateTypeAllowed(AppUpdateType.IMMEDIATE)) start(found)
        else IntentUtil.openPlayStore(activity, activity.packageName)
    }

    private fun asked() {
        available = false
        prefs.edit().putLong(ASKED_AT, System.currentTimeMillis()).apply()
    }

    private fun start(found: AppUpdateInfo) {
        val lock = AppLock.get(activity.applicationContext).controller
        // Play's screen is part of the app's own flow: coming back from it must not ask for the PIN.
        lock.beginHandoff()
        // An info starts one update only; the next check brings a new one.
        info = null
        runCatching {
            manager.startUpdateFlow(found, activity, AppUpdateOptions.defaultOptions(AppUpdateType.IMMEDIATE))
        }.onFailure {
            Log.w(TAG, "Couldn't start the update", it)
            lock.onAppResumed()
            IntentUtil.openPlayStore(activity, activity.packageName)
        }
    }

    private companion object {
        const val TAG = "AppUpdate"
        const val ASKED_AT = "asked_at"
    }
}
