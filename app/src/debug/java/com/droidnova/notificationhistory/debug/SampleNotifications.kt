package com.droidnova.notificationhistory.debug

import android.content.Context
import com.droidnova.notificationhistory.data.db.AppDatabase
import com.droidnova.notificationhistory.data.db.NotificationEntity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * DEBUG BUILD ONLY. Fills History with sample notifications once, on a fresh install, so the
 * screen can be tested without waiting for real ones. The release source set has a no-op stub.
 */
object SampleNotifications {

    private const val PREFS = "debug_sample_notifications"
    private const val KEY_SEEDED = "seeded"

    private const val MIN = 60_000L
    private const val HOUR = 60 * MIN
    private const val DAY = 24 * HOUR

    fun seedOnce(context: Context) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (prefs.getBoolean(KEY_SEEDED, false)) return
        prefs.edit().putBoolean(KEY_SEEDED, true).apply()
        val app = context.applicationContext
        CoroutineScope(Dispatchers.IO).launch {
            AppDatabase.getInstance(app).notificationDao().insertAll(rows(System.currentTimeMillis()))
        }
    }

    private fun chat(
        name: String,
        message: String,
        at: Long,
        pkg: String = "com.whatsapp",
        group: String? = null,
        deleted: Boolean = false,
        important: Boolean = false,
        pinned: Boolean = false
    ): NotificationEntity {
        val convName = group ?: name
        val type = if (group != null) "t" else "c"
        return NotificationEntity(
            packageName = pkg,
            title = if (group != null) "$group: $name" else name,
            message = message,
            receivedAt = at,
            notificationKey = "sample|$pkg|$convName",
            conversationTitle = group,
            conversationKey = "$pkg|$type:${convName.lowercase()}",
            conversationName = convName,
            messageTime = at,
            deletedAt = if (deleted) at + 2 * MIN else null,
            isArchived = important,
            isPinned = pinned
        )
    }

    private fun plain(pkg: String, title: String, message: String, at: Long, important: Boolean = false) =
        NotificationEntity(
            packageName = pkg,
            title = title,
            message = message,
            receivedAt = at,
            notificationKey = "sample|$pkg|$title",
            isArchived = important
        )

    private fun rows(now: Long): List<NotificationEntity> = listOf(
        // Today
        chat("Rahul", "Bhai kal ka plan pakka?", now - 5 * MIN),
        chat("Rahul", "Main 7 baje aa jaunga", now - 4 * MIN),
        chat("Priya", "Kal milte hain na?", now - 20 * MIN, deleted = true),
        chat("Amit", "Photo bhej de yaar", now - 35 * MIN, group = "College Friends"),
        chat("Neha", "Haha 😂", now - 33 * MIN, group = "College Friends"),
        plain("com.google.android.gm", "HDFC Bank", "Your account statement for November is ready", now - 1 * HOUR, important = true),
        plain("in.amazon.mShop.android.shopping", "Amazon", "Your order has been delivered", now - 2 * HOUR),
        chat("Mom", "Khana kha liya?", now - 3 * HOUR, pinned = true),
        plain("com.google.android.youtube", "YouTube", "New video from your subscription", now - 4 * HOUR),
        chat("Vikas", "Meeting 4 baje shift ho gayi", now - 5 * HOUR, pkg = "org.telegram.messenger"),
        // Yesterday
        chat("Priya", "Kal call karti hoon", now - DAY - 1 * HOUR),
        plain("com.phonepe.app", "PhonePe", "₹450 paid to Swiggy successfully", now - DAY - 3 * HOUR),
        chat("Sana", "Liked your post", now - DAY - 5 * HOUR, pkg = "com.instagram.android"),
        plain("com.google.android.gm", "LinkedIn", "You appeared in 12 searches this week", now - DAY - 8 * HOUR),
        chat("Amit", "Kal ka assignment kisne kiya?", now - DAY - 10 * HOUR, group = "College Friends"),
        // Older
        plain("com.swiggy.android", "Swiggy", "Your food is on the way 🛵", now - 3 * DAY),
        chat("Mom", "Ghar kab aa raha hai?", now - 3 * DAY - 2 * HOUR),
        plain("com.google.android.apps.messaging", "AX-HDFCBK", "OTP 482913 for your transaction. Do not share.", now - 5 * DAY),
        chat("Rahul", "Happy birthday bhai 🎉", now - 6 * DAY, important = true),
        plain("com.spotify.music", "Spotify", "Your Daily Mix is ready", now - 8 * DAY)
    )
}
