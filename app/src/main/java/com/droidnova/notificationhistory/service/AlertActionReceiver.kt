package com.droidnova.notificationhistory.service

import android.content.BroadcastReceiver
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.widget.Toast
import com.droidnova.notificationhistory.R
import com.droidnova.notificationhistory.data.datastore.UserPreferences
import com.droidnova.notificationhistory.utils.CrashReporter
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/** Buttons on a keyword alert that work without opening the app: Copy, and mute for an hour. */
class AlertActionReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val alertId = intent.getIntExtra(EXTRA_ALERT_ID, -1)
        when (intent.action) {
            ACTION_COPY -> copy(context, intent.getStringExtra(EXTRA_TEXT).orEmpty())
            ACTION_SNOOZE -> {
                val entry = intent.getStringExtra(EXTRA_ENTRY) ?: return
                val until = System.currentTimeMillis() + SmartAlerts.SNOOZE_MS
                val pending = goAsync()
                CoroutineScope(Dispatchers.IO).launch {
                    try {
                        UserPreferences(context.applicationContext).setKeywordPausedUntil(entry, until)
                    } catch (t: Throwable) {
                        CrashReporter.record(t)
                    } finally {
                        pending.finish()
                    }
                }
                Toast.makeText(context, context.getString(R.string.alert_snoozed, entry), Toast.LENGTH_SHORT).show()
            }
            else -> return
        }
        if (alertId >= 0) SmartAlerts.dismiss(context, alertId)
    }

    private fun copy(context: Context, text: String) {
        if (text.isEmpty()) return
        runCatching {
            val clipboard = context.getSystemService(ClipboardManager::class.java) ?: return
            clipboard.setPrimaryClip(ClipData.newPlainText(context.getString(R.string.app_name), text))
            // Android 13+ shows its own "Copied" confirmation.
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
                Toast.makeText(context, R.string.alert_copied, Toast.LENGTH_SHORT).show()
            }
        }.onFailure(CrashReporter::record)
    }

    companion object {
        const val ACTION_COPY = "com.droidnova.notificationhistory.action.ALERT_COPY"
        const val ACTION_SNOOZE = "com.droidnova.notificationhistory.action.ALERT_SNOOZE"
        const val EXTRA_TEXT = "text"
        const val EXTRA_ENTRY = "entry"
        const val EXTRA_ALERT_ID = "alert_id"
    }
}
