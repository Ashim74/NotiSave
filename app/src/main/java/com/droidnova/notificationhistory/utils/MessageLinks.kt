package com.droidnova.notificationhistory.utils

/** A web address inside a message: characters [start] until [end] of its text, opening [url]. */
data class MessageLink(val start: Int, val end: Int, val url: String)

/** Finds the web addresses (http, https or www) people send in messages. */
object MessageLinks {
    private val address = Regex("""(?<![\p{L}\p{N}])(https?://|www\.)[^\s<>"]+""", RegexOption.IGNORE_CASE)
    private const val SENTENCE_END = ".,;:!?'*_~|।…"

    fun find(text: String): List<MessageLink> = address.findAll(text).mapNotNull { match ->
        val prefix = match.groupValues[1]
        val shown = match.value.withoutSentenceEnd()
        if (shown.length <= prefix.length) return@mapNotNull null
        val rest = shown.substring(prefix.length)
        // Android matches the scheme in small letters only; keyboards start a message with "Https".
        val url = if (prefix.startsWith("www", ignoreCase = true)) "https://$shown" else prefix.lowercase() + rest
        MessageLink(match.range.first, match.range.first + shown.length, url)
    }.toList()

    /** "(see https://a.com/b)." ends at b; a bracket that belongs to the address stays. */
    private fun String.withoutSentenceEnd(): String {
        var end = length
        while (end > 0) {
            val last = this[end - 1]
            val loneBracket = (last == ')' && count(end, '(') < count(end, ')')) ||
                (last == ']' && count(end, '[') < count(end, ']'))
            if (last !in SENTENCE_END && !loneBracket) break
            end--
        }
        return substring(0, end)
    }

    private fun String.count(end: Int, char: Char): Int = (0 until end).count { this[it] == char }
}
