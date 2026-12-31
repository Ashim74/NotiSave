package com.droidnova.notificationhistory.utils

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** The user's own wallpaper photos, kept as screen-sized copies in the app's private files. */
object WallpaperPhotos {

    private const val MAX_SIDE = 2000

    private fun dir(context: Context) = File(context.filesDir, "wallpapers")

    /** Saves a copy of [photo] and returns its file name; null when it can't be read. */
    suspend fun save(context: Context, photo: Uri): String? = withContext(Dispatchers.IO) {
        runCatching {
            val resolver = context.contentResolver
            val size = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            resolver.openInputStream(photo).use { BitmapFactory.decodeStream(it, null, size) }
            val options = BitmapFactory.Options().apply {
                inSampleSize = sampleSize(maxOf(size.outWidth, size.outHeight), MAX_SIDE)
            }
            val decoded = checkNotNull(
                resolver.openInputStream(photo).use { BitmapFactory.decodeStream(it, null, options) }
            ) { "Photo can't be decoded" }
            val upright = decoded.rotated(resolver.openInputStream(photo).use { input -> input?.let(::rotation) ?: 0 })
            val name = "${System.currentTimeMillis()}.jpg"
            val folder = dir(context).apply { mkdirs() }
            val saved = File(folder, name)
            runCatching {
                saved.outputStream().use { check(upright.compress(Bitmap.CompressFormat.JPEG, 88, it)) }
            }.onFailure { saved.delete() }.getOrThrow()
            name
        }.onFailure(CrashReporter::record).getOrNull()
    }

    suspend fun load(context: Context, name: String): Bitmap? = withContext(Dispatchers.IO) {
        // Also when memory runs out: the chat then shows without the photo.
        runCatching { BitmapFactory.decodeFile(File(dir(context), name).path) }.getOrNull()
    }

    suspend fun deleteAllBut(context: Context, used: Set<String>) = withContext(Dispatchers.IO) {
        dir(context).listFiles { file -> file.name !in used }?.forEach { it.delete() }
    }

    /** The power of two that brings [side] to at most [max]. */
    internal fun sampleSize(side: Int, max: Int): Int {
        var sample = 1
        while (side / sample > max) sample *= 2
        return sample
    }

    private fun rotation(input: java.io.InputStream): Int =
        when (ExifInterface(input).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
            ExifInterface.ORIENTATION_ROTATE_90 -> 90
            ExifInterface.ORIENTATION_ROTATE_180 -> 180
            ExifInterface.ORIENTATION_ROTATE_270 -> 270
            else -> 0
        }

    private fun Bitmap.rotated(degrees: Int): Bitmap = if (degrees == 0) this else
        Bitmap.createBitmap(this, 0, 0, width, height, Matrix().apply { postRotate(degrees.toFloat()) }, true)
}
