package com.droidnova.notificationhistory.utils

import android.content.Context
import android.os.Bundle
import com.google.firebase.analytics.FirebaseAnalytics

/**
 * Funnel events for the 0.20 redesign. Every call is wrapped so analytics can never crash
 * the app; [init] must run once (MainActivity) before the context-free [log] does anything.
 */
object Analytics {
    const val ONBOARDING_COMPLETE = "onboarding_complete"
    const val HOME_OPEN = "home_open"
    const val HISTORY_OPEN = "history_open"
    const val HISTORY_ARCHIVED_OPEN = "history_archived_open"
    const val HISTORY_TIME_FILTER = "history_time_filter"
    const val WIDGET_ADDED = "widget_added"
    const val NOTIFICATION_ARCHIVED = "notification_archived"
    const val NOTIFICATION_UNARCHIVED = "notification_unarchived"
    const val NOTIFICATION_PINNED = "notification_pinned"
    const val NOTIFICATION_UNPINNED = "notification_unpinned"
    /** A History row was swiped; param [PARAM_ACTION] (delete or details). */
    const val HISTORY_SWIPE = "history_swipe"
    const val INSIGHTS_OPEN = "insights_open"
    /** A free user opened a Pro range and saw the blurred, locked preview. */
    const val INSIGHTS_LOCKED_SHOWN = "insights_locked_shown"
    const val RECONNECT_TAPPED = "reconnect_tapped"
    const val LISTENER_ALERT_SHOWN = "listener_alert_shown"
    /** One background recovery attempt; params [PARAM_REASON], [PARAM_ACTION], [PARAM_RECOVERED]. */
    const val LISTENER_WATCHDOG_RECOVERY = "listener_watchdog_recovery"
    const val LISTENER_COMPONENT_RESTORED = "listener_component_restored"
    /** The background recovery switch; params [PARAM_ENABLED], [PARAM_SOURCE]. */
    const val BACKGROUND_RECOVERY_TOGGLED = "background_recovery_toggled"
    /** Home's "saving stopped" popup was shown (Auto-reconnect off, listener not connected). */
    const val AUTO_RECONNECT_PROMPT_SHOWN = "auto_reconnect_prompt_shown"
    /** A free user tapped the crowned Reply; param [PARAM_SOURCE] (action_sheet or chat). */
    const val REPLY_LOCKED_TAPPED = "reply_locked_tapped"
    /** The evening "you haven't opened the app today" reminder was posted. */
    const val DAILY_REMINDER_SHOWN = "daily_reminder_shown"
    /** The evening reminder switch in Settings; param [PARAM_ENABLED]. */
    const val DAILY_REMINDER_TOGGLED = "daily_reminder_toggled"
    /** The user picked a new reminder time; param [PARAM_HOUR]. */
    const val DAILY_REMINDER_TIME_CHANGED = "daily_reminder_time_changed"
    const val APP_LOCK_ENABLED = "app_lock_enabled"
    const val APP_LOCK_DISABLED = "app_lock_disabled"
    const val APP_LOCK_CHANGED = "app_lock_changed"
    const val APP_LOCK_RECOVERED = "app_lock_recovered"
    const val REVIEW_PROMPTED = "review_prompted"
    const val REWARDED_SHOWN = "rewarded_ad_shown"
    const val REWARDED_EARNED = "rewarded_ad_free_earned"
    const val APP_LOCK_LOCKOUT = "app_lock_lockout"
    /** The user said a message in Deleted messages was never deleted; param [PARAM_GUESS]. */
    const val DELETED_MARKED_WRONG = "deleted_marked_wrong"

    // Event params. Never the PIN, its length or any hash.
    const val PARAM_METHOD = "method"
    const val PARAM_REASON = "reason"
    const val PARAM_ACTION = "action"
    const val PARAM_RECOVERED = "recovered"
    const val PARAM_ENABLED = "enabled"
    const val PARAM_SOURCE = "source"
    const val PARAM_HOUR = "hour"
    /** Whether a deletion was a best guess ("Possibly deleted"). */
    const val PARAM_GUESS = "guess"

    @Volatile
    private var appContext: Context? = null

    fun init(context: Context) {
        appContext = context.applicationContext
    }

    fun log(event: String, params: Bundle? = null) {
        appContext?.let { log(it, event, params) }
    }

    fun log(context: Context, event: String, params: Bundle? = null) {
        runCatching { FirebaseAnalytics.getInstance(context).logEvent(event, params) }
    }
}
