package com.hilight.studio

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NotificationAlternationTest {

    private val rule1 = AppRule(
        pkg = "com.whatsapp",
        label = "WhatsApp",
        pattern = Pattern.PULSE,
        color = 0xFF00E676.toInt(),
        speedMs = 800,
        brightness = 1f,
    )

    private val rule2 = AppRule(
        pkg = "com.slack",
        label = "Slack",
        pattern = Pattern.WAVE,
        color = 0xFF00E5FF.toInt(),
        speedMs = 1200,
        brightness = 0.8f,
    )

    private val rule3 = AppRule(
        pkg = "org.telegram.messenger",
        label = "Telegram",
        pattern = Pattern.BREATHE,
        color = 0xFFFF4081.toInt(),
        speedMs = 600,
        brightness = 0.9f,
    )

    @Test
    fun `stayUntilDismissed defaults to false and can be enabled per-rule`() {
        val defaultRule = AppRule("com.test", "Test")
        assertFalse(defaultRule.stayUntilDismissed)
        assertTrue(defaultRule.copy(stayUntilDismissed = true).stayUntilDismissed)
    }

    @Test
    fun `notification boost follows each rotation without changing saved rules or foreground looks`() {
        val rule = rule1.copy(stayUntilDismissed = true, useAppColor = true, pattern = Pattern.CHASE)
        val icon = 0xFF005500.toInt()
        val active = Store.ActiveNotificationAlert("key", rule, icon)
        val boosted = active.alertJson(5, 4000, 100)
        assertEquals(100, boosted.getInt("notificationBoostPct"))
        assertEquals(icon, boosted.getInt("color"))
        assertFalse(active.alertJson(6, 4000).has("notificationBoostPct"))
        assertFalse(rule.effectiveLook(icon, 100).toPrefsJson().has("notificationBoostPct"))
        assertFalse(rule.copy(trigger = Trigger.FOREGROUND).effectiveLook(icon, 100).toJson().has("notificationBoostPct"))

        val renderer = com.hilight.core.Renderer()
        for (step in 0 until LED_COUNT) {
            val expected = IntArray(LED_COUNT) { if (it == step) 0xFF00FF00.toInt() else 0xFF000000.toInt() }
            assertArrayEquals(expected, renderer.frame(boosted, step * 100L, LED_COUNT))
        }
    }

    @Test
    fun `boosted notification previews match device motion and dark rests`() {
        val renderer = com.hilight.core.Renderer()
        for (pattern in listOf(Pattern.HEARTBEAT, Pattern.WAVE, Pattern.GLITCH, Pattern.BREATHE)) {
            val rule = rule2.copy(pattern = pattern, speedMs = 1000)
            val look = rule.effectiveLook(rule.color, 75)
            val alert = Bridge.lookAlertJson(1, look, 4000, AlertSource.NOTIFICATION)
            for (time in 0L..1000L step 10L) {
                assertArrayEquals(renderer.frame(alert, time, LED_COUNT), Renderer.frame(pattern, time, look))
            }
            if (pattern == Pattern.HEARTBEAT) {
                assertTrue(renderer.frame(alert, 650L, LED_COUNT).all { it and 0xFFFFFF == 0 })
            }
        }
    }

    private val pending = PersistentNotifications()
    private val open = GuardState()

    private fun post(key: String, rule: AppRule) {
        pending.post(Store.ActiveNotificationAlert(key, rule.copy(stayUntilDismissed = true), rule.color))
    }

    @Test
    fun `newest starts first then rotation wraps without losing the current key on removal`() {
        post("one", rule1)
        post("two", rule2)
        post("three", rule3)
        assertEquals("three", pending.select(open, false, false)?.notifKey)
        assertEquals("one", pending.select(open, false, true)?.notifKey)
        assertEquals("two", pending.select(open, false, true)?.notifKey)
        assertTrue(pending.remove("one"))
        assertEquals("two", pending.select(open, false, false)?.notifKey)
        assertEquals("three", pending.select(open, false, true)?.notifKey)
        assertTrue(pending.remove("three"))
        assertEquals("two", pending.select(open, false, false)?.notifKey)
        assertFalse(pending.remove("three"))
    }

    @Test
    fun `repost replaces just its slot and deleting the rule retires all its alerts`() {
        post("one", rule1)
        post("two", rule1)
        post("one", rule2)
        assertEquals(rule2.id, pending.select(open, false, false)?.rule?.id)
        assertTrue(pending.removeRules(setOf(rule2.id)))
        assertEquals("two", pending.select(open, false, true)?.notifKey)
        assertTrue(pending.removeRules(setOf(rule1.id)))
        assertNull(pending.select(open, false, false))
    }

    @Test
    fun `each turn respects screen pose DND and global guards`() {
        post("screen", rule1.copy(onlyWhenScreenOff = true))
        post("pose", rule2.copy(onlyWhenFaceDown = true))
        val awake = open.copy(screenOn = true, screenOffOnly = true)
        assertNull(pending.select(awake, false, false))
        assertEquals("pose", pending.select(awake.copy(faceDown = true), false, true)?.notifKey)
        assertEquals("screen", pending.select(open, false, true)?.notifKey)
        assertNull(pending.select(open, true, true))
        assertNull(pending.select(open.copy(powerSaveMode = true), false, true))
        assertNull(pending.select(open.copy(quietEnabled = true, inQuietWindow = true), false, true))
        assertEquals("screen", pending.select(open, false, false)?.notifKey)
    }

    @Test
    fun `unlock permanently drops only opted in notifications`() {
        post("keep", rule1)
        post("stop", rule2.copy(stopWhenUnlocked = true))
        assertTrue(pending.dismissUnlocked())
        assertFalse(pending.dismissUnlocked())
        repeat(3) { assertEquals("keep", pending.select(open, false, true)?.notifKey) }
        pending.clear()
        assertFalse(pending.isNotEmpty())
    }

    @Test
    fun `a bulk removal before and at the current turn keeps the next surviving key`() {
        post("first", rule1)
        post("keep", rule2)
        post("current", rule1)
        post("next", rule3)
        post("current", rule1)
        assertEquals("current", pending.select(open, false, false)?.notifKey)
        assertTrue(pending.removeRules(setOf(rule1.id)))
        assertEquals("next", pending.select(open, false, false)?.notifKey)
        assertEquals("keep", pending.select(open, false, true)?.notifKey)
    }

    @Test
    fun `removing a rule clears multiple keys but keeps other apps pending`() {
        post("first", rule1)
        post("second", rule1)
        post("other", rule2)
        assertTrue(pending.removeRules(setOf(rule1.id)))
        repeat(3) { assertEquals("other", pending.select(open, false, true)?.notifKey) }
    }

    @Test
    fun `persistent gradients keep both the resolved colour and saved endpoint`() {
        val look = Ambient(pattern = Pattern.GRADIENT, color = 1, secondColor = 2)
        val alert = Store.ActiveNotificationAlert("key", rule1.withLook(look), 3)
        val colors = alert.alertJson(5, 4000).getJSONArray("colors")
        assertEquals(3, colors.getInt(0))
        assertEquals(2, colors.getInt(1))
    }

    @Test
    fun `persistent custom looks retain all eight colours and rotation settings`() {
        val look = Ambient(pattern = Pattern.CUSTOM, perLed = List(LED_COUNT) { it + 1 },
            rotateMs = 400, rotateFade = true)
        val alert = Store.ActiveNotificationAlert("key", rule1.withLook(look), rule1.color)
        val json = alert.alertJson(5, 4000)
        assertEquals(LED_COUNT, json.getJSONArray("colors").length())
        assertEquals(8, json.getJSONArray("colors").getInt(7))
        assertEquals(400, json.getInt("rotateMs"))
        assertTrue(json.getBoolean("rotateFade"))
        assertEquals("notification", json.getString("source"))
        assertEquals(4000, json.getInt("rotationIntervalMs"))
        assertEquals(5000, json.getInt("durationMs"))
    }
}
