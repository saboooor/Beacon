package com.hilight.studio

import android.app.Application
import android.app.Notification
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.os.Message
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.time.Duration

/**
 * A re-sync of the "While open" watcher while a check is in flight must not leave two checks
 * running. The in-flight check re-armed itself after the re-sync had already queued a fresh one,
 * so the watcher then looked at the foreground app twice a second for as long as it ran.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [37])
class ForegroundWatcherTickTest {

    private val context get() = ApplicationProvider.getApplicationContext<Context>()

    /** Counts each run of the watcher's check on its own thread. */
    private class CountingHandler(looper: Looper, val tick: () -> Runnable) : Handler(looper) {
        @Volatile var ticks = 0
        override fun dispatchMessage(msg: Message) {
            if (msg.callback === tick()) ticks++
            super.dispatchMessage(msg)
        }
    }

    private fun <T> ForegroundWatcher.field(name: String): T {
        val f = ForegroundWatcher::class.java.getDeclaredField(name)
        f.isAccessible = true
        @Suppress("UNCHECKED_CAST")
        return f.get(this) as T
    }

    private fun ForegroundWatcher.setField(name: String, value: Any) {
        val f = ForegroundWatcher::class.java.getDeclaredField(name)
        f.isAccessible = true
        f.set(this, value)
    }

    private fun tracking() = Intent(context, ForegroundWatcher::class.java)
        .putExtra("trackForegroundApps", true)
        .putExtra("trackFaceDown", false)

    @Before
    fun setUp() {
        Fixtures.resetSingleton()
        context.getSharedPreferences("hilight", Context.MODE_PRIVATE).edit().clear().commit()
    }

    @Test
    fun `live music runs independently and hands the service back to saved rules`() {
        val app = shadowOf(ApplicationProvider.getApplicationContext<Application>())
        val rule = AppRule("player", "Player", trigger = Trigger.FOREGROUND)
        fun start(live: Boolean, status: MusicStatus): Intent {
            val plan = ForegroundWatchPolicy.plan(
                live, listOf(rule), globalFaceDownOnly = false,
                visualizeMusic = needsMusicService(status, Transport.SHIZUKU),
            )
            ForegroundWatcher.syncRunning(context, plan)
            return app.nextStartedService
        }
        val music = start(false, MusicStatus.SHIZUKU)
        val controller = Robolectric.buildService(ForegroundWatcher::class.java, music).create()
        val watcher = controller.get()
        fun title() = shadowOf(watcher).lastForegroundNotification.extras.getString(Notification.EXTRA_TITLE)
        try {
            assertEquals(Service.START_NOT_STICKY, watcher.onStartCommand(music, 0, 1))
            assertEquals(context.getString(R.string.music_visualizer), title())
            assertNull(watcher.field<Runnable?>("poll"))

            assertEquals(Service.START_STICKY, watcher.onStartCommand(start(true, MusicStatus.ANDROID), 0, 2))
            assertEquals(Service.START_STICKY, watcher.onStartCommand(start(true, MusicStatus.IDLE), 0, 3))
            assertEquals(context.getString(R.string.service_watcher_title), title())
        } finally {
            controller.destroy()
        }
    }

    @Test
    fun `a re-sync during a check leaves one check running`() {
        val watcher = Robolectric.buildService(ForegroundWatcher::class.java, tracking()).create().get()
        val thread = watcher.field<android.os.HandlerThread>("thread")
        shadowOf(thread.looper).pause()
        val counting = CountingHandler(thread.looper) { watcher.field<Runnable>("poll") }
        watcher.setField("handler", counting)

        watcher.onStartCommand(tracking(), 0, 1)
        val tick = watcher.field<Runnable>("poll")
        shadowOf(thread.looper).idle()                  // the first check ran and re-armed itself
        // A check starts: it is no longer queued, so a re-sync cannot remove it.
        counting.removeCallbacks(tick)
        watcher.onStartCommand(tracking(), 0, 2)        // the re-sync, from the main thread
        tick.run()                                      // the stale check must not re-arm
        shadowOf(Looper.getMainLooper()).idle()

        counting.ticks = 0
        shadowOf(thread.looper).idleFor(Duration.ofMillis(10_000))
        // One check a second: 10 or 11 runs in 10 s. Two chains give about 20.
        assertTrue("checks in 10 s: ${counting.ticks}", counting.ticks in 10..11)
    }
}
