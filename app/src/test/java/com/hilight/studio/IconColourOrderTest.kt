package com.hilight.studio

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.job
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Mutex
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Looking up an icon colour takes time; the newest alert still wins. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [37])
class IconColourOrderTest {
    private val mail = AppRule("com.example.mail", "Mail", durationMs = 30_000, stableId = "mail")
    private val chat = AppRule("com.example.chat", "Chat", durationMs = 30_000, stableId = "chat")

    @Test fun `an older alert that waited for its icon colour does not replace a newer one`() {
        val rig = ListenerRig(mail.copy(useAppColor = true), chat)
        val mutex = AppColor::class.java.getDeclaredField("mutex").apply { isAccessible = true }.get(AppColor) as Mutex
        runBlocking { mutex.lock() }
        try {
            rig.post(1, mail.pkg, "first", 1_000)
            assertNull(rig.flashing)
            rig.post(2, chat.pkg, "second", 2_000)
            assertEquals("chat", rig.flashing)
        } finally {
            mutex.unlock()
        }
        awaitLookups(rig)
        assertEquals("chat", rig.flashing)
    }

    @Test fun `an alert that waited for its icon colour still lights when nothing newer came`() {
        val rig = ListenerRig(mail.copy(useAppColor = true))
        rig.post(1, mail.pkg, "first", 1_000)
        awaitLookups(rig)
        assertEquals("mail", rig.flashing)
    }

    @Test fun `a slow persistent colour joins behind the new turn and leaves on disconnect`() {
        val rig = ListenerRig(mail.copy(useAppColor = true, stayUntilDismissed = true), chat.copy(stayUntilDismissed = true))
        val mutex = AppColor::class.java.getDeclaredField("mutex").apply { isAccessible = true }.get(AppColor) as Mutex
        runBlocking { mutex.lock() }
        try {
            rig.post(1, mail.pkg, "first", 1_000)
            rig.post(2, chat.pkg, "second", 2_000)
        } finally {
            mutex.unlock()
        }
        awaitLookups(rig)
        assertEquals("chat", rig.flashing)
        rig.idle(4_000)
        assertEquals("mail", rig.flashing)
        rig.post(1, mail.pkg, "progress", 6_000, ongoing = true)
        assertEquals("chat", rig.flashing)
        rig.rebind()
        assertNull(rig.flashing)
    }

    @Test fun `an update that no longer matches a phrase retires its persistent turn`() {
        val rig = ListenerRig(mail.copy(keyword = "invoice", stayUntilDismissed = true))
        rig.post(1, mail.pkg, "invoice", 1_000)
        assertEquals("mail", rig.flashing)
        rig.post(1, mail.pkg, "archived", 2_000, alertOnce = true)
        assertNull(rig.flashing)
    }

    private fun awaitLookups(rig: ListenerRig) {
        val scope = NotificationTrigger::class.java.getDeclaredField("observationScope")
            .apply { isAccessible = true }.get(rig.service) as CoroutineScope
        val giveUp = System.nanoTime() + 5_000_000_000
        // The three collectors stay; a fourth child is a lookup still running.
        while (scope.coroutineContext.job.children.count() > 3) {
            check(System.nanoTime() < giveUp) { "the icon lookup never finished" }
            rig.idle()
            Thread.sleep(5)
        }
        rig.idle()
    }
}
