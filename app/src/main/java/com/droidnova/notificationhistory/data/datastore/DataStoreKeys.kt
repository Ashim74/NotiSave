package com.droidnova.notificationhistory.data.datastore

import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey

object DataStoreKeys {
    const val PREF_NAME = "notification_prefs"
    val KEY_USER_WANTS_TRACKING = booleanPreferencesKey("user_wants_tracking")
    const val ALLOWED_APPS_KEY = "allowed_apps"
    val LAUNCH_COUNT = intPreferencesKey("launch_count")
    val SHOW_RATE_US_CARD = booleanPreferencesKey("show_us_rate_card")
    val HISTORY_RETENTION_DAYS = intPreferencesKey("history_retention_days")
    val IS_PREMIUM = booleanPreferencesKey("is_premium")
    /** Debug builds only: Premium unlocked for testing without a purchase. On by default there. */
    val DEBUG_PREMIUM = booleanPreferencesKey("debug_premium")
    val LISTENER_CONNECTED = booleanPreferencesKey("listener_connected")
    val THEME_MODE = stringPreferencesKey("theme_mode")
    val THEME_COLOR = stringPreferencesKey("theme_color")
    /** Tint each notification card with its app's icon color. Free, on by default. */
    val ONBOARDING_COMPLETE = booleanPreferencesKey("onboarding_complete")
    /** The user tapped Done on the OEM step of Home's "Improve reliability" card. */
    val OEM_GUIDANCE_DISMISSED = booleanPreferencesKey("oem_guidance_dismissed")

    /** The "Keep capture running" setup opened on its own once; later it's reached from Home. */
    val RELIABILITY_SETUP_SHOWN = booleanPreferencesKey("reliability_setup_shown")
    val REPLY_NOTICE_SHOWN = booleanPreferencesKey("reply_notice_shown")
    /** The user's own quick replies, one per line; absent = the ready-made ones. */
    val QUICK_REPLIES = stringPreferencesKey("quick_replies")
    /** WhatsApp auto reply; off by default. A blank or absent message = the ready-made one. */
    val AUTO_REPLY_ENABLED = booleanPreferencesKey("auto_reply_enabled")
    val AUTO_REPLY_MESSAGE = stringPreferencesKey("auto_reply_message")
    val AUTO_REPLY_ON_SINCE = longPreferencesKey("auto_reply_on_since")
    val AUTO_REPLY_REPEAT = stringPreferencesKey("auto_reply_repeat")
    val AUTO_REPLY_WHEN = stringPreferencesKey("auto_reply_when")
    /** The hours of "Set time", minutes after midnight; absent = the default night. */
    val AUTO_REPLY_FROM = intPreferencesKey("auto_reply_from")
    val AUTO_REPLY_TO = intPreferencesKey("auto_reply_until")
    /** One entry per chosen chat: its name, a line break, its conversationKey. */
    val AUTO_REPLY_CHOSEN = stringSetPreferencesKey("auto_reply_chosen")
    /** The look (ChatLook) of all chats. */
    val CHAT_LOOK = stringPreferencesKey("chat_look")
    /** One entry per chat with its own look: the look, a line break, its conversationKey. */
    val CHAT_LOOK_OWN = stringSetPreferencesKey("chat_look_own")
    /** The pointing-finger hint on Your keywords was followed (a keyword was opened). */
    val KEYWORD_TAP_HINT_DONE = booleanPreferencesKey("keyword_tap_hint_done")
    /** Positions (in keyword_suggestions) of ready-made words the user closed with ✕. */
    val KEYWORD_SUGGESTIONS_DISMISSED = stringSetPreferencesKey("keyword_suggestions_dismissed")
    const val FILTERS_PREFIX = "filters_"
    /** Per-app "never save if it contains" words (Premium). */
    const val BLOCK_PREFIX = "block_"

    // Premium features
    val KEYWORD_ALERTS = stringSetPreferencesKey("keyword_alerts")
    /** Per-keyword settings, each "entry␟value" (see KeywordRules). */
    val KEYWORD_RULE_APPS = stringSetPreferencesKey("keyword_rule_apps")
    val KEYWORD_RULE_SENDERS = stringSetPreferencesKey("keyword_rule_senders")
    val KEYWORD_RULE_PAUSED = stringSetPreferencesKey("keyword_rule_paused")
    /** Keyword quiet hours, minutes after midnight; absent = off. */
    val KEYWORD_QUIET_START = intPreferencesKey("keyword_quiet_start")
    val KEYWORD_QUIET_END = intPreferencesKey("keyword_quiet_end")
    val SAVE_MEDIA = booleanPreferencesKey("save_media")
    /** Saved-media size (bytes) at which the "photos are using X" popup shows next. */
    val MEDIA_WARN_AT_BYTES = longPreferencesKey("media_warn_at_bytes")
    val HIDDEN_APPS = stringSetPreferencesKey("hidden_apps")

    // In-app review timing (see ReviewPolicy)
    val FIRST_OPEN_AT = longPreferencesKey("first_open_at")
    val VALUE_MOMENTS = intPreferencesKey("value_moments")
    val REVIEW_LAST_ASKED_AT = longPreferencesKey("review_last_asked_at")
    val REVIEW_ASK_COUNT = intPreferencesKey("review_ask_count")

    // End of the ad-free period earned by watching a rewarded ad (epoch millis)
    val AD_FREE_UNTIL = longPreferencesKey("ad_free_until")

}
