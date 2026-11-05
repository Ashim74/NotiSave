package com.droidnova.notificationhistory.service

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.os.Bundle
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.droidnova.notificationhistory.core.permission.NotificationAccessChecker
import com.droidnova.notificationhistory.data.datastore.UserPreferences
import com.droidnova.notificationhistory.utils.Analytics
import com.droidnova.notificationhistory.utils.CrashReporter
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first

/**
 * Background recovery for the notification listener. Without it, recovery only ran when the
 * user opened the app: a listener the system (or an OEM battery manager) dropped while the app
 * was in the background stayed dead, and a killed process never even raised the alert.
 *
 * Opt-in: off by default, so a phone where capture already works runs no periodic work and no
 * boot receiver, exactly like 1.24. Users whose capture keeps stopping turn it on in Settings
 * ("Auto-reconnect in background") or from the Keep capture running screen.
 */
object ListenerWatchdog {

    private const val PERIODIC_WORK = "listener_watchdog"
    private const val ONE_SHOT_WORK = "listener_watchdog_check"

    // Periodic work can't run more often than this.
    private const val PERIOD_MINUTES = 15L

    /** How long a process the watchdog just started gets to receive the system's own bind. */
    private val CONNECT_GRACE_MS = TimeUnit.SECONDS.toMillis(10)
    private val RECOVERY_WAIT_MS = TimeUnit.SECONDS.toMillis(20)
    private val POLL_MS = 500L

    /** With [CONNECT_GRACE_MS] on top, the follow-up lands past the reconnector's settle window. */
    private val FOLLOW_UP_DELAY_MS = TimeUnit.SECONDS.toMillis(10)

    /** The background alert repeats at most this often, so a dead listener can't nag every run. */
    private val ALERT_INTERVAL_MS = TimeUnit.HOURS.toMillis(6)
    private const val PREFS_NAME = "listener_watchdog"
    private const val KEY_LAST_ALERT_AT = "last_alert_at"
    private const val KEY_ENABLED = "background_recovery_enabled"
    private const val KEY_PROMPT_SHOWN_AT = "prompt_shown_at"
    private val PROMPT_INTERVAL_MS = TimeUnit.DAYS.toMillis(3)

    const val SOURCE_SETTINGS = "settings"
    const val SOURCE_SETUP = "setup"
    const val SOURCE_HOME = "home"
    const val SOURCE_POPUP = "popup"

    private fun prefs(context: Context) =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    /** Whether the user turned background recovery on. Off by default. */
    fun isEnabled(context: Context): Boolean =
        runCatching { prefs(context).getBoolean(KEY_ENABLED, false) }.getOrDefault(false)

    /**
     * Whether Home may show the "saving stopped" popup now. At most once every
     * [PROMPT_INTERVAL_MS], so a user who taps Not now isn't asked again on every open.
     */
    fun canShowPrompt(context: Context): Boolean {
        val lastShownAt = runCatching { prefs(context).getLong(KEY_PROMPT_SHOWN_AT, 0L) }.getOrDefault(0L)
        val now = System.currentTimeMillis()
        return lastShownAt !in (now - PROMPT_INTERVAL_MS + 1)..now
    }

    fun markPromptShown(context: Context) {
        runCatching {
            prefs(context).edit().putLong(KEY_PROMPT_SHOWN_AT, System.currentTimeMillis()).apply()
        }.onFailure(CrashReporter::record)
        Analytics.log(context, Analytics.AUTO_RECONNECT_PROMPT_SHOWN)
    }

    /**
     * The switch (Settings card, setup screen, Home, popup): saves the choice, then starts or
     * stops every background piece. [source] says where it was flipped, for analytics.
     */
    fun setEnabled(context: Context, enabled: Boolean, source: String = SOURCE_SETTINGS) {
        val appContext = context.applicationContext
        runCatching { prefs(appContext).edit().putBoolean(KEY_ENABLED, enabled).commit() }
            .onFailure(CrashReporter::record)
        sync(appContext)
        if (enabled) checkSoon(appContext, 0L)
        Analytics.log(
            appContext,
            Analytics.BACKGROUND_RECOVERY_TOGGLED,
            Bundle().apply {
                putLong(Analytics.PARAM_ENABLED, if (enabled) 1L else 0L)
                putString(Analytics.PARAM_SOURCE, source)
            }
        )
    }

    /**
     * Brings the scheduled work and the boot receiver in line with the switch. Called on every
     * process start, so users who updated from a build that armed the watchdog for everyone
     * get it cancelled until they turn it on themselves.
     */
    fun sync(context: Context) {
        val enabled = isEnabled(context)
        setBootReceiverEnabled(context, enabled)
        if (enabled) schedule(context) else cancel(context)
    }

    private fun cancel(context: Context) {
        runCatching {
            WorkManager.getInstance(context).apply {
                cancelUniqueWork(PERIODIC_WORK)
                cancelUniqueWork(ONE_SHOT_WORK)
            }
        }.onFailure(CrashReporter::record)
    }

    /** The receiver ships disabled in the manifest; only the switch turns it on. */
    private fun setBootReceiverEnabled(context: Context, enabled: Boolean) {
        runCatching {
            val component = ComponentName(context, ListenerBootReceiver::class.java)
            val wanted = if (enabled) {
                PackageManager.COMPONENT_ENABLED_STATE_ENABLED
            } else {
                PackageManager.COMPONENT_ENABLED_STATE_DEFAULT
            }
            val pm = context.packageManager
            if (pm.getComponentEnabledSetting(component) != wanted) {
                pm.setComponentEnabledSetting(component, wanted, PackageManager.DONT_KILL_APP)
            }
        }.onFailure(CrashReporter::record)
    }

    /** Idempotent: an already scheduled watchdog keeps its timing. No-op while switched off. */
    fun schedule(context: Context) {
        if (!isEnabled(context)) return
        runCatching {
            val request = PeriodicWorkRequestBuilder<ListenerWatchdogWorker>(
                PERIOD_MINUTES,
                TimeUnit.MINUTES
            ).build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                PERIODIC_WORK,
                ExistingPeriodicWorkPolicy.KEEP,
                request
            )
        }.onFailure(CrashReporter::record)
    }

    /**
     * One extra check after [delayMs], so recovery doesn't wait for the next periodic run.
     * Not expedited: WorkManager rejects expedited work that has an initial delay.
     */
    fun checkSoon(context: Context, delayMs: Long) {
        if (!isEnabled(context)) return
        runCatching {
            val request = OneTimeWorkRequestBuilder<ListenerWatchdogWorker>()
                .setInitialDelay(delayMs, TimeUnit.MILLISECONDS)
                .build()
            WorkManager.getInstance(context).enqueueUniqueWork(
                ONE_SHOT_WORK,
                ExistingWorkPolicy.KEEP,
                request
            )
        }.onFailure(CrashReporter::record)
    }

    /**
     * Follows up a foreground reconnect attempt (the activity resuming, the Reconnect tap),
     * so a rebind the system ignored escalates without the user reopening the app.
     */
    fun followUp(context: Context, action: ReconnectAction) {
        if (action != ReconnectAction.NONE) checkSoon(context, FOLLOW_UP_DELAY_MS)
    }

    internal suspend fun runCheck(context: Context) {
        // Work queued before the user switched it off (or by an older build) does nothing.
        if (!isEnabled(context)) return
        val prefs = UserPreferences(context)
        val hasPermission = NotificationAccessChecker.hasNotificationAccessPermission(context)
        val trackingEnabled = prefs.settingFlow.first().userToggleTracking
        val persistedConnected = prefs.listenerConnected.first()

        if (hasPermission && trackingEnabled) awaitConnection(CONNECT_GRACE_MS)
        val health = assessListenerHealth(
            hasPermission = hasPermission,
            trackingEnabled = trackingEnabled,
            persistedConnected = persistedConnected,
            liveConnected = NotificationListener.isConnected
        )
        if (health == ListenerHealth.NOT_EXPECTED || health == ListenerHealth.HEALTHY) return

        var action = ListenerReconnector.ensureConnected(context)
        var recovered = awaitConnection(RECOVERY_WAIT_MS)
        if (!recovered && action == ReconnectAction.REQUEST_REBIND) {
            // A killed listener ignores the rebind; escalate now rather than a period later.
            // RECOVERY_WAIT_MS outlasts the reconnector's settle window, so this can toggle.
            val escalated = ListenerReconnector.ensureConnected(context)
            if (escalated != ReconnectAction.NONE) {
                action = escalated
                recovered = awaitConnection(RECOVERY_WAIT_MS)
            }
        }
        // The flag drives Home's "Reconnecting" state; after a silent kill it still says connected.
        prefs.setListenerConnected(NotificationListener.isConnected)
        if (!recovered) maybeAlert(context)

        Analytics.log(
            context,
            Analytics.LISTENER_WATCHDOG_RECOVERY,
            Bundle().apply {
                putString(Analytics.PARAM_REASON, health.name.lowercase())
                putString(Analytics.PARAM_ACTION, action.name.lowercase())
                putLong(Analytics.PARAM_RECOVERED, if (recovered) 1L else 0L)
            }
        )
    }

    private suspend fun awaitConnection(timeoutMs: Long): Boolean {
        var waited = 0L
        while (!NotificationListener.isConnected && waited < timeoutMs) {
            delay(POLL_MS)
            waited += POLL_MS
        }
        return NotificationListener.isConnected
    }

    private fun maybeAlert(context: Context) {
        val prefs = prefs(context)
        val now = System.currentTimeMillis()
        val lastAlertAt = prefs.getLong(KEY_LAST_ALERT_AT, 0L)
        if (lastAlertAt in (now - ALERT_INTERVAL_MS + 1)..now) return
        prefs.edit().putLong(KEY_LAST_ALERT_AT, now).commit()
        ListenerAlerts.showDisconnected(context)
    }
}

class ListenerWatchdogWorker(
    context: Context,
    params: WorkerParameters
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        // Never retry or fail: the next periodic run is the retry.
        runCatching { ListenerWatchdog.runCheck(applicationContext) }
            .onFailure(CrashReporter::record)
        return Result.success()
    }
}
