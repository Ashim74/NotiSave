package com.droidnova.notificationhistory.service

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class KeywordRulesTest {

    private fun match(
        rules: List<KeywordRule>,
        title: String = "Ali",
        message: String,
        pkg: String = "com.whatsapp",
        chat: String? = null,
        now: Long = 1_000L,
        includePaused: Boolean = false
    ) = matchKeywordRule(rules, pkg, title, message, chat, now, includePaused)

    @Test
    fun `stored settings round-trip into rules`() {
        val rules = buildKeywordRules(
            entries = linkedSetOf("urgent", "OTP, code"),
            apps = setOf(encodeRuleValue("urgent", "com.whatsapp"), encodeRuleValue("urgent", "com.slack")),
            senders = setOf(encodeRuleValue("OTP, code", "Bank")),
            paused = setOf(encodeRuleValue("OTP, code", "5000"))
        )
        // Newest (last added) first.
        assertEquals(listOf("OTP, code", "urgent"), rules.map { it.entry })
        assertEquals(setOf("com.whatsapp", "com.slack"), rules[1].apps)
        assertEquals(setOf("Bank"), rules[0].senders)
        assertEquals(5000L, rules[0].pausedUntil)
    }

    @Test
    fun `replacing one rule's values leaves the others`() {
        val stored = setOf(encodeRuleValue("a", "x"), encodeRuleValue("a", "y"), encodeRuleValue("b", "x"))
        val next = replaceRuleValues(stored, "a", setOf("z"))
        assertEquals(setOf(encodeRuleValue("a", "z"), encodeRuleValue("b", "x")), next)
        assertEquals(setOf(encodeRuleValue("b", "x")), replaceRuleValues(stored, "a", emptySet()))
    }

    @Test
    fun `app filter limits a keyword to its apps`() {
        val rules = listOf(KeywordRule("urgent", apps = setOf("com.slack")))
        assertNull(match(rules, message = "urgent: call me", pkg = "com.whatsapp"))
        assertEquals("urgent", match(rules, message = "urgent: call me", pkg = "com.slack")?.word)
    }

    @Test
    fun `sender filter checks the title and chat name`() {
        val rules = listOf(KeywordRule("call", senders = setOf("Mummy")))
        assertNull(match(rules, title = "Ali", message = "call me"))
        assertEquals("call", match(rules, title = "Mummy", message = "call me")?.word)
        assertEquals("call", match(rules, title = "Ali", chat = "Mummy", message = "call me")?.word)
        // Whole word: "Mummyji" is someone else.
        assertNull(match(rules, title = "Mummyji", message = "call me"))
    }

    @Test
    fun `paused and muted keywords stay quiet until their time`() {
        val paused = listOf(KeywordRule("urgent", pausedUntil = KeywordRule.PAUSED))
        assertNull(match(paused, message = "urgent"))
        assertEquals("urgent", match(paused, message = "urgent", includePaused = true)?.word)
        val muted = listOf(KeywordRule("urgent", pausedUntil = 2_000L))
        assertNull(match(muted, message = "urgent", now = 1_999L))
        assertEquals("urgent", match(muted, message = "urgent", now = 2_000L)?.word)
    }

    @Test
    fun `free accounts get the oldest keyword without app limits`() {
        // Newest first, as stored rules are read.
        val rules = listOf(
            KeywordRule("newest"),
            KeywordRule("middle"),
            KeywordRule("oldest", apps = setOf("com.slack"))
        )
        assertEquals(rules, activeKeywordRules(rules, premium = true))
        val free = activeKeywordRules(rules, premium = false)
        assertEquals(listOf("oldest"), free.map { it.entry })
        assertTrue(free.all { it.apps.isEmpty() })
        assertNull(match(free, message = "middle newest"))
    }

    @Test
    fun `the first matching rule wins`() {
        val rules = listOf(KeywordRule("payment"), KeywordRule("urgent"))
        val hit = match(rules, message = "urgent payment due")
        assertEquals("payment", hit?.rule?.entry)
    }
}
