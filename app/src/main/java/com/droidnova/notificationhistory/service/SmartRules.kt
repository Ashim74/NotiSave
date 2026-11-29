package com.droidnova.notificationhistory.service

import java.util.Locale

/**
 * What chat apps put in place of a message its sender deleted (WhatsApp and WhatsApp Business,
 * in widely used languages; add others here). Compared after [comparisonKey], without the
 * leading "🚫" icon and the trailing period.
 */
private val deletedPlaceholders = setOf(
    "this message was deleted",
    "this message has been deleted",
    "se eliminó este mensaje",
    "este mensaje fue eliminado",
    "esta mensagem foi apagada",
    "mensagem apagada",
    "ce message a été supprimé",
    "diese nachricht wurde gelöscht",
    "questo messaggio è stato eliminato",
    "pesan ini telah dihapus",
    "pesan ini dihapus",
    "bu mesaj silindi",
    "это сообщение удалено",
    "данное сообщение удалено",
    "تم حذف هذه الرسالة",
)

private val placeholderDecoration = Regex("^[\\p{So}\\p{Mn}\\s]+|[.。!]+$")

/** True when [text] is a chat app's "This message was deleted" stand-in, not a real message. */
internal fun isDeletedPlaceholder(text: String): Boolean {
    if (text.length > 80) return false
    val key = comparisonKey(text).replace(placeholderDecoration, "").trim()
    return key in deletedPlaceholders
}

/**
 * The first word of [keywords] found in [text] as a whole word (case-insensitive), or null.
 * One entry can hold several words separated by commas ("OTP, code"): any of them matches.
 */
internal fun matchedKeyword(text: String, keywords: Set<String>): String? {
    if (keywords.isEmpty() || text.isBlank()) return null
    val haystack = comparisonKey(text)
    keywords.forEach { entry ->
        keywordWords(entry).forEach { word ->
            if (containsWholeWord(haystack, comparisonKey(word))) return word
        }
    }
    return null
}

/** The words of one keyword entry: "OTP, code ,, verification" → [OTP, code, verification]. */
internal fun keywordWords(entry: String): List<String> =
    entry.split(',', '،', '、', '，').map { it.trim() }.filter { it.isNotEmpty() }

/** One keyword entry tidied for storage: words trimmed, empties and repeats dropped. */
internal fun normalizeKeywordEntry(entry: String): String =
    keywordWords(entry).distinctBy { comparisonKey(it) }.joinToString(", ")

/**
 * True when [needle] stands in [haystack] as its own word: "ram" matches "call ram now" but
 * not "program". Scripts written without spaces (Chinese, Japanese, Thai) or with suffixes
 * glued on (Korean particles) only need the text to contain it.
 */
internal fun containsWholeWord(haystack: String, needle: String): Boolean {
    if (needle.isEmpty()) return false
    val checkStart = !isUnspacedScript(needle.first())
    val checkEnd = !isUnspacedScript(needle.last())
    var from = 0
    while (true) {
        val at = haystack.indexOf(needle, from)
        if (at < 0) return false
        val end = at + needle.length
        val startOk = !checkStart || at == 0 || !isWordChar(haystack[at - 1])
        val endOk = !checkEnd || end == haystack.length || !isWordChar(haystack[end])
        if (startOk && endOk) return true
        from = at + 1
    }
}

private fun isWordChar(c: Char): Boolean {
    if (c.isLetterOrDigit() || c == '_') return true
    // Hindi / Arabic vowel signs are marks, not letters, yet still part of the word.
    val type = Character.getType(c).toByte()
    return type == Character.NON_SPACING_MARK || type == Character.COMBINING_SPACING_MARK
}

private fun isUnspacedScript(c: Char): Boolean = when (Character.UnicodeScript.of(c.code)) {
    Character.UnicodeScript.HAN,
    Character.UnicodeScript.HIRAGANA,
    Character.UnicodeScript.KATAKANA,
    Character.UnicodeScript.HANGUL,
    Character.UnicodeScript.THAI -> true
    else -> false
}

/** True when the title or message contains any of [blockWords]; spaces and case are ignored. */
internal fun containsBlockedWord(title: String, message: String, blockWords: Set<String>): Boolean {
    if (blockWords.isEmpty()) return false
    val haystack = "$title\n$message".lowercase(Locale.ROOT).replace("\\s".toRegex(), "")
    return blockWords.any { word ->
        val needle = word.lowercase(Locale.ROOT).replace("\\s".toRegex(), "")
        needle.isNotEmpty() && haystack.contains(needle)
    }
}
