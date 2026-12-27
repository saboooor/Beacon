package com.hilight.studio

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.click
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [37])
class MusicControlsTest {
    @get:Rule val compose = createComposeRule()

    @Test fun aLightCanFollowAnAlbumSlotOrKeepACustomColorAndResetIndependentlyOfItsBand() {
        var look by mutableStateOf(MusicLook())
        compose.setContent {
            MaterialTheme {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    // Equal colours must remain distinct because the next album can separate them.
                    MusicLookControls(look, List(LED_COUNT) { 0xFFABCDEF.toInt() }) { look = it }
                }
            }
        }
        val shizuku = compose.onNodeWithText("Shizuku fallback")
        shizuku.assertDoesNotExist()
        compose.onNodeWithText("Bands").performClick()
        // The last LED sits between the top and left lights. Tap its actual position.
        val eighth = compose.onNodeWithContentDescription("LED 8").performScrollTo()
        val top = compose.onNodeWithContentDescription("LED 1").getUnclippedBoundsInRoot()
        val left = compose.onNodeWithContentDescription("LED 7").getUnclippedBoundsInRoot()
        val target = eighth.getUnclippedBoundsInRoot()
        assertTrue(left.left < target.left && target.left < top.left)
        assertTrue(top.top < target.top && target.top < left.top)
        eighth.performTouchInput { click(center) }.assertIsSelected()
        compose.onNodeWithText("LED 8 · Treble").performScrollTo().performClick()
        compose.onNodeWithText("Deep bass").performClick()
        assertEquals(listOf(0, 1, 2, 3, 4, 5, 6, 0), look.bands)
        compose.onNodeWithContentDescription("Album colour 8").assertIsSelected()
        compose.onNodeWithContentDescription("Album colour 2").performScrollTo().performClick().assertIsSelected()
        assertEquals(1, look.colorSources.last())
        assertEquals(0, look.bands.last())
        compose.onNodeWithContentDescription("LED 1").performScrollTo().performClick()
        compose.onNodeWithContentDescription("Album colour 4").performScrollTo().performClick()
        assertEquals(listOf(3, 1, 2, 3, 4, 5, 6, 1), look.colorSources)
        shizuku.performScrollTo().performClick()
        assertFalse(look.allowShizuku)
        compose.onNodeWithText("BPM").performScrollTo().performClick()
        assertEquals(MusicStyle.BPM, look.style)
        compose.onNodeWithContentDescription("LED 8").assertDoesNotExist()
        compose.onNodeWithText("LED colours").performScrollTo().performClick()
        compose.onNodeWithContentDescription("LED 8").performScrollTo().performClick()
        compose.onNodeWithContentDescription("Album colour 2").assertIsSelected()
        compose.onNodeWithContentDescription("Custom colour").performScrollTo().performClick()
        compose.onNode(hasSetTextAction()).performTextReplacement("#1048AF")
        assertEquals(1, look.colorSources.last())
        compose.onNodeWithText("Save").performClick()
        assertEquals(0xFF1048AF.toInt(), look.colorSources.last())
        compose.onNodeWithText("Bands").performScrollTo().performClick()
        compose.onNodeWithText("Reset colours").performScrollTo().performClick()
        assertEquals(MusicLook.defaultColors, look.colorSources)
        assertEquals(0, look.bands.last())
        compose.onNodeWithText("Reset bands").performScrollTo().performClick()
        assertEquals(MusicLook(MusicStyle.BANDS, allowShizuku = false), look)
    }
}
