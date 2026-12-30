package com.droidnova.notificationhistory.utils

import android.content.Context
import android.content.Intent
import android.net.Uri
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

    /** Opens [packageName] with [photo]; false when it couldn't be read or the app won't open. */
    suspend fun send(context: Context, photo: Uri, packageName: String): Boolean {
        val type = context.contentResolver.getType(photo)?.takeIf { it.startsWith("image/") } ?: "image/jpeg"
        // A copy of our own: access to a picked photo can't always be passed on to another app.
        val copy = withContext(Dispatchers.IO) {
            runCatching { copy(context, photo, type) }.onFailure(CrashReporter::record).getOrNull()
        } ?: return false
        return runCatching {
            context.startActivity(
                sendIntent(packageName, type)
                    .putExtra(Intent.EXTRA_STREAM, copy)
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            )
        }.isSuccess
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
        input.use { source -> file.outputStream().use { source.copyTo(it) } }
        return FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    }

    private const val PREFIX = "photo_"
}
