package com.droidnova.notificationhistory.service

import android.content.Context
import android.util.Log
import com.droidnova.notificationhistory.BuildConfig
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File

/**
 * Debug builds only: why each chat message was (or was not) taken as deleted, so a wrong or
 * missed "Deleted" can be traced on a device. Entries go to logcat (tag [TAG]) and a small file
 * that survives restarts; the Debug section of Settings shows them. Release builds record nothing.
 */
object DeletionLog {

    const val TAG = "DeletionLog"
    private const val FILE_NAME = "deletion_log.txt"
    private const val MAX_ENTRIES = 400

    data class Entry(val at: Long, val text: String)

    private val _entries = MutableStateFlow<List<Entry>>(emptyList())
    val entries: StateFlow<List<Entry>> = _entries.asStateFlow()

    @Volatile private var loaded = false

    val enabled: Boolean get() = BuildConfig.DEBUG

    /** Records [text]; the message is built only in debug builds. */
    fun log(context: Context, text: () -> String) {
        if (!enabled) return
        val entry = Entry(System.currentTimeMillis(), text())
        Log.d(TAG, entry.text)
        synchronized(this) {
            load(context)
            _entries.value = (_entries.value + entry).takeLast(MAX_ENTRIES)
            runCatching { save(context) }
        }
    }

    /** Loads saved entries once so the screen shows what happened before a restart. */
    fun ensureLoaded(context: Context) {
        if (!enabled || loaded) return
        synchronized(this) { load(context) }
    }

    fun clear(context: Context) {
        synchronized(this) {
            _entries.value = emptyList()
            loaded = true
            runCatching { file(context).delete() }
        }
    }

    /** Plain text of every entry, oldest first, for sharing. */
    fun asText(): String = _entries.value.joinToString("\n") { "${format(it.at)}  ${it.text}" }

    fun format(at: Long): String =
        java.text.SimpleDateFormat("dd MMM HH:mm:ss.SSS", java.util.Locale.US).format(java.util.Date(at))

    private fun load(context: Context) {
        if (loaded) return
        loaded = true
        val saved = runCatching {
            file(context).takeIf { it.exists() }?.readLines().orEmpty().mapNotNull { line ->
                val tab = line.indexOf('\t')
                if (tab <= 0) return@mapNotNull null
                val at = line.substring(0, tab).toLongOrNull() ?: return@mapNotNull null
                Entry(at, line.substring(tab + 1).replace("\\n", "\n"))
            }
        }.getOrDefault(emptyList())
        _entries.value = (saved + _entries.value).takeLast(MAX_ENTRIES)
    }

    private fun save(context: Context) {
        file(context).writeText(
            _entries.value.joinToString("\n") { "${it.at}\t${it.text.replace("\n", "\\n")}" }
        )
    }

    private fun file(context: Context) = File(context.applicationContext.filesDir, FILE_NAME)

    /** A short, readable stand-in for a message in the log. */
    fun quote(text: String?): String {
        val oneLine = text.orEmpty().replace('\n', ' ')
        return "\"" + (if (oneLine.length > 40) oneLine.take(40) + "…" else oneLine) + "\""
    }
}
