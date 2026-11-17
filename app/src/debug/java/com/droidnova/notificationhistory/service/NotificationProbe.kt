package com.droidnova.notificationhistory.service

import android.app.Notification
import android.os.Bundle
import android.os.Parcelable
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.util.Log

/**
 * DEBUG BUILD ONLY. Feasibility probe for "deleted messages beyond WhatsApp": logs what
 * Instagram, Telegram, Messenger and Signal do to their notification when a sender deletes
 * (unsends) a message, compared with when the user simply reads the chat. WhatsApp swaps the
 * text for "This message was deleted"; these apps may instead re-post the thread without the
 * message, or cancel the notification. The removal reason tells an app cancel from a swipe.
 * The release source set has a no-op stub with the same API, so none of this ships.
 *
 * Read with: adb logcat -s NHProbe
 */
object NotificationProbe {

    private const val TAG = "NHProbe"
    private const val MAX_TEXT = 120

    private val PROBED_PACKAGES = setOf(
        "com.whatsapp",
        "org.telegram.messenger",
        "com.instagram.android",
        "com.facebook.orca",
        "org.thoughtcrime.securesms"
    )

    fun posted(sbn: StatusBarNotification) {
        if (sbn.packageName !in PROBED_PACKAGES) return
        runCatching { logPosted(sbn) }.onFailure { Log.w(TAG, "dump failed", it) }
    }

    fun removed(sbn: StatusBarNotification, reason: Int) {
        if (sbn.packageName !in PROBED_PACKAGES) return
        val n = sbn.notification
        Log.i(
            TAG,
            "REMOVED ${sbn.packageName} key=${sbn.key} reason=${reasonName(reason)} " +
                "summary=${n.flags and Notification.FLAG_GROUP_SUMMARY != 0} " +
                "lastText=${clip(n.extras.getCharSequence(Notification.EXTRA_TEXT))}"
        )
    }

    private fun logPosted(sbn: StatusBarNotification) {
        val n = sbn.notification
        val extras = n.extras
        val lines = mutableListOf(
            "======== POSTED ${sbn.packageName} key=${sbn.key} postTime=${sbn.postTime}",
            "  flags=0x${Integer.toHexString(n.flags)} summary=${n.flags and Notification.FLAG_GROUP_SUMMARY != 0} " +
                "category=${n.category} group=${n.group} style=${extras.getString(Notification.EXTRA_TEMPLATE)}",
            "  title=${clip(extras.getCharSequence(Notification.EXTRA_TITLE))} " +
                "text=${clip(extras.getCharSequence(Notification.EXTRA_TEXT))} " +
                "conv=${clip(extras.getCharSequence(Notification.EXTRA_CONVERSATION_TITLE))}"
        )
        extras.getCharSequenceArray(Notification.EXTRA_TEXT_LINES)?.forEachIndexed { i, line ->
            lines += "  line[$i]=${clip(line)}"
        }
        messages("MESSAGES", extras.getParcelableArray(Notification.EXTRA_MESSAGES), lines)
        messages("HISTORIC", extras.getParcelableArray(Notification.EXTRA_HISTORIC_MESSAGES), lines)
        lines.forEach { Log.i(TAG, it) }
    }

    private fun messages(label: String, array: Array<Parcelable>?, out: MutableList<String>) {
        if (array.isNullOrEmpty()) return
        out += "  -- $label (${array.size})"
        array.forEachIndexed { i, item ->
            val b = item as? Bundle ?: return@forEachIndexed
            out += "  [$i] time=${b.getLong("time")} sender=${clip(b.getCharSequence("sender"))} " +
                "text=${clip(b.getCharSequence("text"))} mime=${b.getString("type")}"
        }
    }

    private fun reasonName(reason: Int): String = when (reason) {
        NotificationListenerService.REASON_CLICK -> "CLICK"
        NotificationListenerService.REASON_CANCEL -> "USER_SWIPE"
        NotificationListenerService.REASON_CANCEL_ALL -> "USER_CLEAR_ALL"
        NotificationListenerService.REASON_APP_CANCEL -> "APP_CANCEL"
        NotificationListenerService.REASON_APP_CANCEL_ALL -> "APP_CANCEL_ALL"
        NotificationListenerService.REASON_GROUP_SUMMARY_CANCELED -> "GROUP_SUMMARY_CANCELED"
        NotificationListenerService.REASON_LISTENER_CANCEL -> "LISTENER_CANCEL"
        NotificationListenerService.REASON_PACKAGE_BANNED -> "PACKAGE_BANNED"
        NotificationListenerService.REASON_SNOOZED -> "SNOOZED"
        NotificationListenerService.REASON_TIMEOUT -> "TIMEOUT"
        NotificationListenerService.REASON_CHANNEL_BANNED -> "CHANNEL_BANNED"
        else -> "OTHER($reason)"
    }

    private fun clip(text: CharSequence?): String {
        val s = text?.toString() ?: return "null"
        return "\"" + (if (s.length > MAX_TEXT) s.take(MAX_TEXT) + "…(${s.length})" else s) + "\""
    }
}
