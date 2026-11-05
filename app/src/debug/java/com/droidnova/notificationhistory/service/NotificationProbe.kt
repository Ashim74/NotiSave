package com.droidnova.notificationhistory.service

import android.app.Notification
import android.content.Context
import android.graphics.Bitmap
import android.graphics.drawable.Icon
import android.net.Uri
import android.os.Bundle
import android.os.Parcelable
import android.service.notification.StatusBarNotification
import android.util.Log
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/**
 * DEBUG BUILD ONLY. Feasibility probe for the "deleted photo previews" / "edit history" ideas:
 * dumps everything a chat app puts in its notification so we can see whether images (data
 * URIs, big pictures) and edits actually reach the listener. The release source set has a
 * no-op stub with the same API, so none of this ships.
 *
 * Read with: adb logcat -s NHProbe
 */
object NotificationProbe {

    private const val TAG = "NHProbe"
    private const val MAX_TEXT = 300

    private val PROBED_PACKAGES = setOf(
        "com.whatsapp",
        "com.whatsapp.w4b",
        "org.telegram.messenger",
        "com.instagram.android",
        "com.facebook.orca"
    )

    /**
     * URI reads hit other apps' providers; keep them off the listener's main thread. A
     * scheduled pool so delayed re-checks never hold up the immediate read of a newer URI
     * (the first probe used one thread plus sleep(), which delayed later reads by a minute).
     */
    private val io = Executors.newScheduledThreadPool(4)

    /** When to re-check each URI after the post, to find how long access lasts. */
    private val RECHECK_DELAYS_MS = longArrayOf(2_000, 10_000, 30_000, 60_000)

    fun posted(context: Context, sbn: StatusBarNotification) {
        if (sbn.packageName !in PROBED_PACKAGES) return
        val appContext = context.applicationContext
        runCatching { dump(appContext, sbn) }
            .onFailure { Log.w(TAG, "dump failed", it) }
    }

    fun removed(sbn: StatusBarNotification) {
        if (sbn.packageName !in PROBED_PACKAGES) return
        Log.i(TAG, "REMOVED key=${sbn.key} postTime=${sbn.postTime}")
    }

    private fun dump(context: Context, sbn: StatusBarNotification) {
        val n = sbn.notification
        val out = StringBuilder()
        out.appendLine("================ POSTED ${sbn.packageName}")
        out.appendLine("key=${sbn.key} id=${sbn.id} tag=${sbn.tag} postTime=${sbn.postTime}")
        out.appendLine(
            "flags=0x${Integer.toHexString(n.flags)} summary=${n.flags and Notification.FLAG_GROUP_SUMMARY != 0} " +
                "category=${n.category} group=${n.group} channel=${n.channelId} " +
                "style=${n.extras.getString(Notification.EXTRA_TEMPLATE)}"
        )

        val extras = n.extras
        out.appendLine("-- extras (${extras.size()} keys)")
        for (key in extras.keySet().sorted()) {
            @Suppress("DEPRECATION")
            out.appendLine("  $key = ${describe(extras.get(key))}")
        }

        val uris = mutableListOf<Uri>()
        dumpMessages(out, "EXTRA_MESSAGES", extras.getParcelableArray(Notification.EXTRA_MESSAGES), uris)
        dumpMessages(
            out,
            "EXTRA_HISTORIC_MESSAGES",
            extras.getParcelableArray(Notification.EXTRA_HISTORIC_MESSAGES),
            uris
        )
        logChunked(out.toString())

        // Can we actually open the attached media, and how long does access last?
        val postedAt = System.currentTimeMillis()
        uris.distinct().forEach { uri ->
            io.execute { probeUri(context, uri, postedAt) }
            RECHECK_DELAYS_MS.forEach { delay ->
                io.schedule({ probeUri(context, uri, postedAt) }, delay, TimeUnit.MILLISECONDS)
            }
        }
    }

    private fun dumpMessages(
        out: StringBuilder,
        label: String,
        array: Array<Parcelable>?,
        uris: MutableList<Uri>
    ) {
        if (array.isNullOrEmpty()) return
        out.appendLine("-- $label (${array.size})")
        array.forEachIndexed { i, item ->
            val b = item as? Bundle ?: return@forEachIndexed
            val uri = readUri(b, "uri")
            val mime = b.getString("type")
            if (uri != null) uris += uri
            @Suppress("DEPRECATION")
            out.appendLine(
                "  [$i] time=${b.getLong("time")} sender=${b.getCharSequence("sender")} " +
                    "senderPerson=${describe(b.get("sender_person"))} " +
                    "text=${clip(b.getCharSequence("text"))} mime=$mime uri=$uri " +
                    "keys=${b.keySet().sorted()}"
            )
        }
    }

    private fun readUri(b: Bundle, key: String): Uri? =
        @Suppress("DEPRECATION")
        (b.get(key) as? Uri)

    private fun probeUri(context: Context, uri: Uri, postedAt: Long) {
        // Real elapsed time since the post, so the log can't mislabel a late read again.
        val whenLabel = "+${System.currentTimeMillis() - postedAt}ms"
        val result = runCatching {
            val type = context.contentResolver.getType(uri)
            val bytes = context.contentResolver.openInputStream(uri)?.use { stream ->
                var total = 0L
                val buf = ByteArray(16 * 1024)
                while (true) {
                    val read = stream.read(buf)
                    if (read < 0) break
                    total += read
                }
                total
            }
            "READABLE type=$type bytes=$bytes"
        }.getOrElse { "NOT READABLE ${it.javaClass.simpleName}: ${it.message}" }
        Log.i(TAG, "URI $whenLabel $uri -> $result")
    }

    private fun describe(value: Any?): String = when (value) {
        null -> "null"
        is CharSequence -> "\"${clip(value)}\""
        is Bitmap -> "Bitmap ${value.width}x${value.height}"
        is Icon -> "Icon type=${value.type}"
        is Uri -> "Uri $value"
        is Bundle -> "Bundle${value.keySet().sorted()}"
        is Array<*> -> "Array(${value.size}) of ${value.firstOrNull()?.javaClass?.simpleName}"
        is Parcelable -> "${value.javaClass.simpleName} $value"
        else -> "${value.javaClass.simpleName} ${clip(value.toString())}"
    }

    private fun clip(text: CharSequence?): String {
        val s = text?.toString() ?: return "null"
        return if (s.length > MAX_TEXT) s.take(MAX_TEXT) + "…(${s.length})" else s
    }

    /** Logcat truncates long lines (~4 KB); split on newlines. */
    private fun logChunked(text: String) {
        text.lineSequence().forEach { if (it.isNotEmpty()) Log.i(TAG, it) }
    }
}
