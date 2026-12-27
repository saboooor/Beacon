package com.hilight.studio

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PendingIconAlertTest {
    private val post = MessageInfo("chat", notifKey = "n", shortcutId = "id", sender = "Sam",
        messageStampMs = 42, postTimeMs = 100)
    private val rule = AppRule("chat", "Chat", conversationName = "Sam", useAppColor = true)
    private val pending = PendingIconAlert(post, rule)

    @Test fun anotherMessageUnderTheSameKeyInvalidatesTheLookup() {
        assertFalse(pending.accepts(post.copy(messageStampMs = 43), rule))
        assertFalse(pending.accepts(post.copy(text = "changed under the same timestamp"), rule))
        assertFalse(pending.accepts(post.copy(notifKey = "different"), rule))
        assertFalse(pending.accepts(post.copy(pkg = "other"), rule))
        assertFalse(pending.accepts(post.copy(isOngoing = true), rule))
        assertFalse(pending.accepts(post.copy(isGroupSummary = true), rule))
        assertTrue(pending.accepts(post.copy(postTimeMs = 101), rule))
    }

    @Test fun aReusedNotificationKeyAndTimestampCannotMoveAnAlertToAnotherChat() {
        assertFalse(pending.accepts(post.copy(shortcutId = "another"), rule))
        assertTrue(pending.accepts(post.copy(shortcutId = null), rule))
    }

    @Test fun plainNotificationsFallBackToPostTime() {
        val plain = post.copy(messageStampMs = 0)
        val lookup = PendingIconAlert(plain, rule)
        assertTrue(lookup.accepts(plain, rule))
        assertFalse(lookup.accepts(plain.copy(postTimeMs = 101), rule))
    }

    @Test fun onlyTheSameWinnerOrItsNewlyLearnedShortcutIsAccepted() {
        assertFalse(pending.accepts(post, null))
        assertFalse(pending.accepts(post, rule.copy(stableId = "new winner")))
        assertFalse(pending.accepts(post, rule.copy(keyword = "edited")))
        assertFalse(pending.accepts(post, rule.copy(conversationKey = "other")))
        assertTrue(pending.accepts(post, rule.copy(conversationKey = "id")))
        val repost = post.copy(shortcutId = null)
        assertTrue(pending.accepts(repost, rule.copy(conversationKey = "id")))
        assertFalse(pending.accepts(repost, rule.copy(conversationKey = "other")))
        assertFalse(pending.accepts(post, rule.copy(conversationKey = "id", brightness = 0.2f)))
    }
}
