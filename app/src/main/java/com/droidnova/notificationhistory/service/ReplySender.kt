package com.droidnova.notificationhistory.service

import android.app.PendingIntent
import android.app.RemoteInput
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import com.droidnova.notificationhistory.R
import com.droidnova.notificationhistory.data.db.AppDatabase
import com.droidnova.notificationhistory.data.db.NotificationEntity
import com.droidnova.notificationhistory.utils.CrashReporter

/**
 * Answers a chat through its notification's own "Reply" action, the same way the notification
 * shade's inline reply does, and saves the reply as an outgoing message.
 */
object ReplySender {

    /** False when the chat's notification is gone or its app refused the reply. */
    suspend fun send(context: Context, conversationKey: String, text: String): Boolean {
        val reply = text.trim()
        if (reply.isEmpty()) return false
        val target = ReplyTargetStore.get(conversationKey) ?: return false
        val dao = AppDatabase.getInstance(context).notificationDao()
        // Saved before sending: the chat app echoes the reply back in its re-posted thread
        // within a second, and the listener only recognises the echo once this row exists.
        val savedId = runCatching {
            dao.insertApp(
                NotificationEntity(
                    packageName = target.packageName,
                    title = context.getString(R.string.conversation_reply_you),
                    message = reply,
                    receivedAt = System.currentTimeMillis(),
                    // No key or fingerprint: dedupe must never hide the contact's next message.
                    notificationKey = null,
                    contentFingerprint = null,
                    conversationKey = conversationKey,
                    conversationName = target.conversationName
                )
            )
        }.onFailure(CrashReporter::record).getOrNull()

        val sent = runCatching {
            fire(context, target, reply)
            true
        }.onFailure { error ->
            // A cancelled intent just means the notification went away; anything else is a bug.
            if (error !is PendingIntent.CanceledException) CrashReporter.record(error)
        }.getOrDefault(false)

        if (!sent) {
            savedId?.let { id -> runCatching { dao.deleteById(id) }.onFailure(CrashReporter::record) }
            ReplyTargetStore.forget(conversationKey, target.notificationKey)
        }
        return sent
    }

    private fun fire(context: Context, target: ReplyTarget, text: String) {
        val results = Bundle().apply {
            target.remoteInputs.forEach { putCharSequence(it.resultKey, text) }
        }
        val intent = Intent()
        RemoteInput.addResultsToIntent(target.remoteInputs, intent, results)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            RemoteInput.setResultsSource(intent, RemoteInput.SOURCE_FREE_FORM_INPUT)
        }
        target.actionIntent.send(context, 0, intent)
    }
}
