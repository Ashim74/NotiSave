package com.droidnova.notificationhistory.service

/**
 * One keyword alert and its own settings. [entry] is what the user typed ("OTP, code"); it is
 * also the rule's identity in storage, so the settings below are stored keyed by it.
 */
data class KeywordRule(
    val entry: String,
    /** Only these apps' notifications are checked; empty = every saved app. */
    val apps: Set<String> = emptySet(),
    /** Only messages from these senders / chats count; empty = anyone. */
    val senders: Set<String> = emptySet(),
    /** 0 = on; a time = muted until then; [PAUSED] = off until switched back on. */
    val pausedUntil: Long = 0L
) {
    fun isActive(now: Long): Boolean = pausedUntil <= now
    val isPaused: Boolean get() = pausedUntil == PAUSED

    companion object {
        const val PAUSED = Long.MAX_VALUE
    }
}

/** Keywords a free account gets alerts for; more (and the extra settings) need Premium. */
const val FREE_KEYWORD_LIMIT = 1

/**
 * The rules that raise alerts. Premium: all of them. Free: the oldest one
 * ([rules] is newest first), without their app limits, which are a Premium setting.
 */
fun activeKeywordRules(rules: List<KeywordRule>, premium: Boolean): List<KeywordRule> =
    if (premium) rules else rules.takeLast(FREE_KEYWORD_LIMIT).map { it.copy(apps = emptySet()) }

/** A rule that fired, and the word of it that was found. */
data class KeywordMatch(val rule: KeywordRule, val word: String)

/** Separates the rule's entry from a value inside one stored string. */
internal const val RULE_SEPARATOR = '\u001F'

internal fun encodeRuleValue(entry: String, value: String): String = "$entry$RULE_SEPARATOR$value"

/** Stored "entry␟value" strings grouped by entry. */
internal fun decodeRuleValues(stored: Set<String>): Map<String, Set<String>> =
    stored.mapNotNull { line ->
        val cut = line.lastIndexOf(RULE_SEPARATOR)
        if (cut <= 0 || cut == line.length - 1) null else line.substring(0, cut) to line.substring(cut + 1)
    }.groupBy({ it.first }, { it.second }).mapValues { it.value.toSet() }

/** Stored values of every entry except [entry], plus [values] for it. */
internal fun replaceRuleValues(stored: Set<String>, entry: String, values: Set<String>): Set<String> =
    stored.filterNotTo(LinkedHashSet()) { it.startsWith("$entry$RULE_SEPARATOR") } +
        values.map { encodeRuleValue(entry, it) }

/** Builds the rules from what is stored, newest entry first. */
internal fun buildKeywordRules(
    entries: Set<String>,
    apps: Set<String>,
    senders: Set<String>,
    paused: Set<String>
): List<KeywordRule> {
    val appsBy = decodeRuleValues(apps)
    val sendersBy = decodeRuleValues(senders)
    val pausedBy = decodeRuleValues(paused)
    return entries.toList().asReversed().map { entry ->
        KeywordRule(
            entry = entry,
            apps = appsBy[entry].orEmpty(),
            senders = sendersBy[entry].orEmpty(),
            pausedUntil = pausedBy[entry]?.firstOrNull()?.toLongOrNull() ?: 0L
        )
    }
}

/**
 * The first rule this notification sets off, or null. A rule counts when it is on (unless
 * [includePaused]), the app is one of its apps, the sender one of its senders, and one of its
 * words is in the title or message.
 */
internal fun matchKeywordRule(
    rules: List<KeywordRule>,
    packageName: String,
    title: String,
    message: String,
    conversationName: String?,
    now: Long,
    includePaused: Boolean = false
): KeywordMatch? {
    if (rules.isEmpty()) return null
    val text = "$title\n$message"
    val from = comparisonKey("$title\n${conversationName.orEmpty()}")
    for (rule in rules) {
        if (!includePaused && !rule.isActive(now)) continue
        if (rule.apps.isNotEmpty() && packageName !in rule.apps) continue
        if (rule.senders.isNotEmpty() && rule.senders.none { containsWholeWord(from, comparisonKey(it)) }) continue
        val word = matchedKeyword(text, setOf(rule.entry)) ?: continue
        return KeywordMatch(rule, word)
    }
    return null
}

/** A saved message that matched a keyword, for the matches list and counts. */
data class KeywordMatchItem(
    val notification: com.droidnova.notificationhistory.data.model.NotificationModel,
    val entry: String,
    val word: String
)
