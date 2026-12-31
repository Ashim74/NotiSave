package com.droidnova.notificationhistory.utils

/**
 * Any app can post any length of text. Beyond these, a row no longer fits SQLite's read window,
 * a chat name no longer fits the saved screen state, and a message is too tall to lay out; each
 * of those closes the app.
 */
const val MAX_TITLE_LENGTH = 300
const val MAX_MESSAGE_LENGTH = 20_000

/** At most [max] characters, never cutting an emoji in half; "…" shows that something is missing. */
fun String.limitedTo(max: Int): String {
    if (length <= max) return this
    val end = if (this[max - 2].isHighSurrogate()) max - 2 else max - 1
    return substring(0, end) + "…"
}
