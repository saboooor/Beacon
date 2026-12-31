package com.hilight.studio

import android.graphics.Color
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Modifier
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Exercise the actual frame clock with synthetic colours and levels, without a renderer or audio. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [37])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class PreviewMotionScaleTest {
    private val motion = object : MotionDurationScale {
        override var scaleFactor by mutableFloatStateOf(0f)
    }
    @get:Rule val compose = createComposeRule(motion)

    private fun advance(ms: Long = 96, change: () -> Unit = {}) {
        compose.runOnUiThread {
            change()
            Snapshot.sendApplyNotifications()
        }
        compose.mainClock.advanceTimeBy(ms)
        compose.waitForIdle()
    }

    @Test fun chasePausesAndResumesWhenRemoveAnimationsChanges() {
        compose.mainClock.autoAdvance = false
        val look = Ambient(pattern = Pattern.CHASE, speedMs = 800, color = Color.BLUE)
        val still = stillFrame(look.pattern, look)
        var active by mutableStateOf(true)
        lateinit var frame: State<IntArray>
        compose.setContent { frame = rememberLedFrame(look.pattern, look, active) }
        advance(320)
        assertArrayEquals(still, frame.value)
        advance { motion.scaleFactor = 1f }
        val moving = frame.value
        advance(230)
        assertFalse(moving.contentEquals(frame.value))
        advance { motion.scaleFactor = 0f }
        assertArrayEquals(still, frame.value)
        advance(350)
        assertArrayEquals(still, frame.value)
        advance { active = false }
        assertTrue(frame.value.all { it == Color.BLACK })
    }

    private fun discPixels(): IntArray {
        val image = compose.onNodeWithTag("disc").captureToImage()
        return IntArray(image.width * image.height).also { image.readPixels(it) }
    }

    @Test fun theSilentSampleShowsAStillPaletteAndCanResume() {
        compose.mainClock.autoAdvance = false
        val levels = mutableStateOf<Long?>(null)
        compose.setContent {
            MusicDiscPreview(
                List(LED_COUNT) { Color.BLUE }, levels, MusicLook(MusicStyle.BANDS),
                Modifier.size(120.dp).testTag("disc"),
            )
        }
        advance()
        val palette = discPixels()
        advance(320)
        assertArrayEquals(palette, discPixels())
        advance { motion.scaleFactor = 1f }
        val animated = discPixels()
        advance(320)
        assertFalse(animated.contentEquals(discPixels()))
        advance { motion.scaleFactor = 0f }
        assertArrayEquals(palette, discPixels())
    }

    @Test fun changingLevelsCannotFlashTheDiscWhenMotionIsDisabled() {
        compose.mainClock.autoAdvance = false
        val levels = mutableStateOf<Long?>(null)
        compose.setContent {
            MusicDiscPreview(
                List(LED_COUNT) { Color.GREEN }, levels, null, Modifier.size(120.dp).testTag("disc"),
            )
        }
        fun greenLedsVisible() = discPixels().any {
            Color.green(it) > Color.red(it) + 100 && Color.green(it) > Color.blue(it) + 100
        }
        advance()
        assertFalse(greenLedsVisible())
        advance { levels.value = -1L }
        val lit = discPixels()
        assertTrue(greenLedsVisible())
        advance { levels.value = 0L }
        assertArrayEquals(lit, discPixels())
        advance { levels.value = null }
        assertFalse(greenLedsVisible())
    }
}
