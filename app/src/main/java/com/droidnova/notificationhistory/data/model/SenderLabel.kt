package com.droidnova.notificationhistory.data.model

/**
 * Who wrote a chat message, from its saved [title], or null when that only repeats the chat's name:
 * "Family: Alice" in the chat "Family" gives "Alice". Most group messages carry the name in their
 * text instead ("Alice: hi") and have the plain chat name as title.
 */
internal fun senderLabel(title: String, chatName: String): String? {
    val label = if (title.startsWith(chatName, ignoreCase = true)) {
        title.drop(chatName.length).substringAfter(": ", missingDelimiterValue = "")
    } else {
        title
    }
    return label.trim().ifEmpty { null }
}
