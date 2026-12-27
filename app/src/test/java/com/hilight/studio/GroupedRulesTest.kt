package com.hilight.studio

import org.junit.Assert.*
import org.junit.Test

class GroupedRulesTest {
    private val fallback = AppRule("example.app", "Example", stableId = "fallback")
    private val invoice = fallback.copy(stableId = "invoice", keyword = "invoice")
    private val urgent = fallback.copy(stableId = "urgent", keyword = "urgent")

    @Test fun nonmatchingTextRuleDoesNotSwallowFallback() {
        val info = MessageInfo(pkg = "example.app", text = "hello")
        assertEquals(fallback, resolveNotificationRule(listOf(invoice, fallback), info))
    }

    @Test fun textConditionsWinOverFallbackAndOrderBreaksEqualSpecificityTies() {
        val info = MessageInfo(pkg = "example.app", text = "URGENT invoice")
        assertEquals(invoice, resolveNotificationRule(listOf(fallback, invoice, urgent), info))
        assertEquals(urgent, resolveNotificationRule(listOf(fallback, urgent, invoice), info))
    }

    @Test fun disabledRuleAndCatchAllExclusionStillApply() {
        val any = fallback.copy(pkg = AppRule.ANY_APP, stableId = "any", excludedPackages = setOf("example.app"))
        val info = MessageInfo(pkg = "example.app", text = "invoice")
        assertNull(resolveNotificationRule(listOf(invoice.copy(enabled = false), any), info))
    }

    @Test fun keyedConversationKeepsPrecedenceAndTextConditionIsRequired() {
        val chat = fallback.copy(stableId = "chat", conversationKey = "chat-key", keyword = "invoice")
        val info = MessageInfo(pkg = "example.app", shortcutId = "chat-key", text = "invoice")
        assertEquals(chat, resolveNotificationRule(listOf(invoice, fallback, chat), info))
        assertEquals(fallback, resolveNotificationRule(listOf(chat, fallback), info.copy(text = "hello")))
    }

    @Test fun anyAppTextRuleBeatsTheAppsOwnRule() {
        // FAIL-9: "QA Morgan: URGENT" fired the app's own rule (red) instead of "Any app, contains
        // URGENT" (yellow), against the editor's "chat rules, then text rules, then the app rule".
        val anyUrgent = AppRule(AppRule.ANY_APP, "Any app", stableId = "any-urgent", keyword = "URGENT")
        val info = MessageInfo(pkg = "example.app", title = "QA Morgan", text = "URGENT")
        assertEquals(anyUrgent, resolveNotificationRule(listOf(fallback, anyUrgent), info))
        assertEquals(anyUrgent, resolveNotificationRule(listOf(anyUrgent, fallback), info))
        // Without the word, the app's own rule.
        assertEquals(fallback, resolveNotificationRule(listOf(fallback, anyUrgent), info.copy(text = "hi")))
        // Text rules among themselves: the top one wins, this app's or Any app's.
        assertEquals(urgent, resolveNotificationRule(listOf(urgent, anyUrgent, fallback), info))
        assertEquals(anyUrgent, resolveNotificationRule(listOf(anyUrgent, urgent, fallback), info))
        // The screen groups by app: this app's group, started by its fallback, is shown first.
        assertEquals(urgent, resolveNotificationRule(listOf(fallback, anyUrgent, urgent), info))
    }

    @Test fun chatRuleStillBeatsAnyAppTextRule() {
        val anyUrgent = AppRule(AppRule.ANY_APP, "Any app", stableId = "any-urgent", keyword = "URGENT")
        val chat = fallback.copy(stableId = "chat", conversationKey = "chat-key")
        val info = MessageInfo(pkg = "example.app", shortcutId = "chat-key", text = "URGENT")
        assertEquals(chat, resolveNotificationRule(listOf(anyUrgent, fallback, chat), info))
    }

    @Test fun plainAnyAppRuleStillComesLast() {
        val any = AppRule(AppRule.ANY_APP, "Any app", stableId = "any")
        val info = MessageInfo(pkg = "example.app", text = "URGENT")
        assertEquals(fallback, resolveNotificationRule(listOf(any, fallback), info))
        assertEquals(invoice, resolveNotificationRule(listOf(any, fallback, invoice), info.copy(text = "invoice")))
        assertEquals(any, resolveNotificationRule(listOf(any, fallback), info.copy(pkg = "other.app")))
    }

    @Test
    fun `a rule is found at its place in the list`() {
        val a = AppRule(pkg = "a", label = "A")
        val b1 = AppRule(pkg = "b", label = "B")
        val b2 = AppRule(pkg = "b", label = "B", trigger = Trigger.FOREGROUND)
        val c = AppRule(pkg = "c", label = "C")
        val groups = listOf("a" to listOf(a), "b" to listOf(b1, b2), "c" to listOf(c))
        val mic = PrivacyRule.default(PrivacyActivity.MICROPHONE, "a", "A")
        val camera = PrivacyRule.default(PrivacyActivity.CAMERA, "a", "A")
        fun index(key: String, collapsed: List<String> = emptyList()) =
            ruleItemIndex(groups, collapsed, listOf(mic, camera), key)
        // 0 is the header card, 2 the header of b's group, 6 the header of the privacy rules.
        assertEquals(1, index(ruleTestKey(a)))
        assertEquals(4, index(ruleTestKey(b2)))
        assertEquals(5, index(ruleTestKey(c)))
        assertEquals(8, index(privacyTestKey(camera)))
        assertEquals("a folded group shows its header", 2, index(ruleTestKey(b2), listOf("b")))
        assertEquals(3, index(ruleTestKey(c), listOf("b")))
        assertEquals(5, index(privacyTestKey(mic), listOf("b")))
        assertNull(index("gone"))
    }

    @Test
    fun `lazy keys stay unique`() {
        val used = HashSet<String>()
        assertEquals(listOf("x", "x#1", "x#2", "y"), listOf("x", "x", "x", "y").map(used::addUnique))
    }
}
