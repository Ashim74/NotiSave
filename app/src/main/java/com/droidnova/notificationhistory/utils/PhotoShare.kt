package com.droidnova.notificationhistory.utils

import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.webkit.MimeTypeMap
import androidx.core.content.FileProvider
import java.io.File
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Hands a picked photo to a chat app. A notification's reply only takes text, so the chat app
 * opens with the photo and the user chooses the chat and sends it there.
 */
object PhotoShare {

    /** The chat app may still be reading the last photo, so copies are kept for a day. */
    private val KEEP_MS = TimeUnit.DAYS.toMillis(1)

    fun canSendTo(context: Context, packageName: String): Boolean =
        packageName.isNotBlank() &&
            sendIntent(packageName, "image/jpeg").resolveActivity(context.packageManager) != null

    enum class Result { OPENED, PHOTO_UNREADABLE, APP_NOT_OPENED }

    /** Opens [packageName] with [photo]. */
    suspend fun send(context: Context, photo: Uri, packageName: String): Result {
        val type = runCatching { context.contentResolver.getType(photo) }.getOrNull()
            ?.takeIf { it.startsWith("image/") } ?: "image/jpeg"
        // A copy of our own: access to a picked photo can't always be passed on to another app.
        val copy = withContext(Dispatchers.IO) {
            runCatching { copy(context, photo, type) }.onFailure(CrashReporter::record).getOrNull()
        } ?: return Result.PHOTO_UNREADABLE
        val opened = runCatching {
            context.startActivity(
                sendIntent(packageName, type)
                    .putExtra(Intent.EXTRA_STREAM, copy)
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            )
        }.isSuccess
        return if (opened) Result.OPENED else Result.APP_NOT_OPENED
    }

    private fun sendIntent(packageName: String, type: String) =
        Intent(Intent.ACTION_SEND).setType(type).setPackage(packageName)

    private fun copy(context: Context, photo: Uri, type: String): Uri {
        val dir = File(context.cacheDir, "shared").apply { mkdirs() }
        val now = System.currentTimeMillis()
        dir.listFiles { file -> file.name.startsWith(PREFIX) && now - file.lastModified() > KEEP_MS }
            ?.forEach { it.delete() }
        val extension = MimeTypeMap.getSingleton().getExtensionFromMimeType(type) ?: "jpg"
        val file = File(dir, "$PREFIX$now.$extension")
        val input = checkNotNull(context.contentResolver.openInputStream(photo)) { "Photo can't be opened" }
        try {
            input.use { source -> file.outputStream().use { source.copyTo(it) } }
            check(isPicture(file)) { "Not a readable picture" }
        } catch (e: Exception) {
            file.delete()
            throw e
        }
        return FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    }

    /** False for an empty or damaged file. Android 8 can't read newer photo formats, so any content passes. */
    private fun isPicture(file: File): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return file.length() > 0
        val size = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.path, size)
        return size.outWidth > 0 && size.outHeight > 0
    }

    private const val PREFIX = "photo_"
}
