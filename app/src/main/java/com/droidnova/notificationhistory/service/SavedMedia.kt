package com.droidnova.notificationhistory.service

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import com.droidnova.notificationhistory.data.db.NotificationDao
import com.droidnova.notificationhistory.utils.CrashReporter
import java.io.File
import java.util.Locale
import java.util.UUID
import java.util.concurrent.TimeUnit

/** What kind of attachment a saved message carries; stored in `apps.mediaType`. */
enum class MediaKind(val storedValue: String) {
    IMAGE("image"),
    AUDIO("audio");

    companion object {
        fun fromMimeType(mimeType: String?): MediaKind? {
            val type = mimeType?.lowercase(Locale.ROOT) ?: return null
            return when {
                type.startsWith("image/") -> IMAGE
                type.startsWith("audio/") -> AUDIO
                else -> null
            }
        }

        fun fromStored(value: String?): MediaKind? = entries.firstOrNull { it.storedValue == value }
    }
}

/** One photo or voice note found in a chat notification. */
internal data class ExtractedMedia(
    val timestamp: Long,
    val uri: Uri,
    val mimeType: String,
    val kind: MediaKind
)

/**
 * Copies of chat photos and voice notes, kept in the app's private storage (never shared,
 * never backed up). Chat apps only let the listener read an attachment until they update the
 * notification again, often within seconds, so [copy] must run as soon as a post arrives.
 *
 * Rows store only the file name; [file] resolves it, so moving the app's data dir is harmless.
 */
object SavedMedia {

    private const val DIR_NAME = "media"

    /** Photos are shrunk to this longest side; enough for a full-screen view on any phone. */
    private const val MAX_IMAGE_SIDE = 1600
    private const val JPEG_QUALITY = 82

    /** Voice notes are a few KB to a few MB; anything beyond this is not a voice note. */
    private const val MAX_AUDIO_BYTES = 25L * 1024 * 1024

    /** Files younger than this may still be waiting for their row; the sweep leaves them. */
    private val ORPHAN_GRACE_MS = TimeUnit.MINUTES.toMillis(10)

    private fun dir(context: Context): File =
        File(context.applicationContext.filesDir, DIR_NAME).apply { mkdirs() }

    /** The saved file for a row's `mediaPath`, or null when it is missing or was removed. */
    fun file(context: Context, name: String?): File? {
        if (name.isNullOrBlank() || name.contains('/') || name.contains('\\')) return null
        return File(dir(context), name).takeIf { it.isFile }
    }

    /** Copies [media] into private storage; returns the stored file name, or null on failure. */
    internal fun copy(context: Context, media: ExtractedMedia): String? = runCatching {
        when (media.kind) {
            MediaKind.IMAGE -> copyImage(context, media.uri)
            MediaKind.AUDIO -> copyAudio(context, media.uri, media.mimeType)
        }
    }.onFailure {
        // Losing read access (SecurityException) is expected when the app updated the
        // notification first; anything else is worth knowing about.
        if (it !is SecurityException) CrashReporter.record(it)
    }.getOrNull()

    private fun copyImage(context: Context, uri: Uri): String? {
        val resolver = context.contentResolver
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

        val options = BitmapFactory.Options().apply {
            inSampleSize = sampleSizeFor(bounds.outWidth, bounds.outHeight, MAX_IMAGE_SIDE)
        }
        val decoded = resolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, options)
        } ?: return null
        val bitmap = scaleDown(decoded, MAX_IMAGE_SIDE)

        val name = "${UUID.randomUUID()}.jpg"
        writeAtomically(File(dir(context), name)) { out ->
            bitmap.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, out)
        }
        if (bitmap !== decoded) bitmap.recycle()
        decoded.recycle()
        return name
    }

    private fun copyAudio(context: Context, uri: Uri, mimeType: String): String? {
        val name = "${UUID.randomUUID()}.${audioExtension(mimeType)}"
        val target = File(dir(context), name)
        val copied = context.contentResolver.openInputStream(uri)?.use { input ->
            writeAtomically(target) { out ->
                val buffer = ByteArray(32 * 1024)
                var total = 0L
                while (true) {
                    val read = input.read(buffer)
                    if (read < 0) break
                    total += read
                    if (total > MAX_AUDIO_BYTES) throw IllegalStateException("Audio attachment too large")
                    out.write(buffer, 0, read)
                }
            }
            true
        } ?: false
        return name.takeIf { copied && target.length() > 0 }
    }

    /** Writes to a temp file first so a crash mid-copy never leaves a half file under [target]. */
    private inline fun writeAtomically(target: File, write: (java.io.OutputStream) -> Unit) {
        val temp = File(target.parentFile, "${target.name}.part")
        try {
            temp.outputStream().use(write)
            if (!temp.renameTo(target)) throw IllegalStateException("Could not save ${target.name}")
        } finally {
            temp.delete()
        }
    }

    /** Removes a file that never got attached to a row. */
    fun delete(context: Context, name: String?) {
        file(context, name)?.delete()
    }

    /**
     * Deletes saved files no row points to any more (retention, Trash purge, clear all). Cheap:
     * one query for the names in use plus a directory listing.
     */
    suspend fun sweepOrphans(context: Context, dao: NotificationDao, now: Long = System.currentTimeMillis()) {
        runCatching {
            val inUse = dao.allMediaPaths().toHashSet()
            dir(context).listFiles().orEmpty().forEach { file ->
                val stale = now - file.lastModified() > ORPHAN_GRACE_MS
                if (stale && file.name !in inUse) file.delete()
            }
        }.onFailure(CrashReporter::record)
    }

    /**
     * The storage popup shows each time saved media grows past another step of this size:
     * at 500 MB, then (after "Keep saving") at 1 GB, 1.5 GB, ...
     * Decimal MB, like Android's own size display (Formatter), so the popup says "500 MB".
     */
    const val WARN_STEP_BYTES = 500L * 1000 * 1000

    /** Where the popup should show next after "Keep saving" at [usedBytes]. */
    fun nextWarnAt(usedBytes: Long): Long = (usedBytes / WARN_STEP_BYTES + 1) * WARN_STEP_BYTES

    /**
     * Deletes every saved photo and voice note. Clear the rows first ([NotificationDao.clearAllMedia])
     * so nothing points at a missing file; returns the bytes freed.
     */
    fun deleteAll(context: Context): Long = runCatching {
        dir(context).listFiles().orEmpty().sumOf { file ->
            val size = file.length()
            if (file.delete()) size else 0L
        }
    }.onFailure(CrashReporter::record).getOrDefault(0L)

    /** Space used by saved photos and voice notes, for Settings. */
    fun totalBytes(context: Context): Long =
        runCatching { dir(context).listFiles().orEmpty().sumOf { it.length() } }.getOrDefault(0L)

    internal fun sampleSizeFor(width: Int, height: Int, maxSide: Int): Int {
        var sample = 1
        // Halve while the next halving would still be at least the target size.
        while (maxOf(width, height) / (sample * 2) >= maxSide) sample *= 2
        return sample
    }

    private fun scaleDown(bitmap: Bitmap, maxSide: Int): Bitmap {
        val longest = maxOf(bitmap.width, bitmap.height)
        if (longest <= maxSide) return bitmap
        val scale = maxSide.toFloat() / longest
        return Bitmap.createScaledBitmap(
            bitmap,
            (bitmap.width * scale).toInt().coerceAtLeast(1),
            (bitmap.height * scale).toInt().coerceAtLeast(1),
            true
        )
    }

    private fun audioExtension(mimeType: String): String {
        val type = mimeType.lowercase(Locale.ROOT)
        return when {
            "ogg" in type || "opus" in type -> "ogg"
            "mp4" in type || "aac" in type || "m4a" in type -> "m4a"
            "mpeg" in type || "mp3" in type -> "mp3"
            "amr" in type -> "amr"
            else -> "audio"
        }
    }
}
