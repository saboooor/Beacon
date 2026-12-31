package com.hilight.studio

import android.graphics.Color
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performCustomAccessibilityActionWithLabel
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [37])
class ColourBoxAccessibilityTest {
    @get:Rule val compose = createComposeRule()
    private val changed = mutableListOf<Int>()

    private fun openBox() {
        compose.setContent { MaterialTheme { ColourControls(Color.BLUE, { changed.add(it) }) } }
        compose.onNodeWithContentDescription("Custom colour").performClick()
    }

    private fun box() = compose.onNodeWithContentDescription("Hue, Saturation")
    private fun reading() = box().fetchSemanticsNode().config[SemanticsProperties.StateDescription]

    @OptIn(ExperimentalTestApi::class)
    @Test fun accessibilityActionsAdjustBothAxesWithoutCommitting() {
        openBox()
        box().performCustomAccessibilityActionWithLabel("Decrease hue")
        box().performCustomAccessibilityActionWithLabel("Decrease saturation")
        assertEquals("235°, 95%", reading())
        box().performCustomAccessibilityActionWithLabel("Increase hue")
        box().performCustomAccessibilityActionWithLabel("Increase saturation")
        assertEquals("240°, 100%", reading())
        compose.onNodeWithText("Cancel").performClick()
        assertTrue(changed.isEmpty())
    }

    @Test fun arrowKeysAdjustTheSameDraftAsTouch() {
        openBox()
        box().requestFocus().performKeyInput {
            pressKey(Key.DirectionRight)
            pressKey(Key.DirectionDown)
        }
        assertEquals("245°, 95%", reading())
        assertTrue(changed.isEmpty())
        compose.onNodeWithText("OK").performClick()
        assertEquals(listOf(Color.HSVToColor(floatArrayOf(245f, 0.95f, 1f))), changed)
    }

    @Config(qualifiers = "ja-w411dp-h914dp-xxhdpi")
    @OptIn(ExperimentalTestApi::class)
    @Test fun theJapanesePickerExposesLocalizedActions() {
        compose.setContent { MaterialTheme { ColourControls(Color.BLUE, { changed.add(it) }) } }
        compose.onNodeWithContentDescription("カスタムカラー").performClick()
        val picker = compose.onNodeWithContentDescription("色相, 彩度")
        picker.performCustomAccessibilityActionWithLabel("色相を上げる")
        picker.performCustomAccessibilityActionWithLabel("彩度を下げる")
        assertEquals("245°, 95%", picker.fetchSemanticsNode().config[SemanticsProperties.StateDescription])
        compose.onNodeWithText("キャンセル").performClick()
        assertTrue(changed.isEmpty())
    }

    @Config(qualifiers = "w640dp-h200dp-land-mdpi")
    @Test fun aShortWindowStillLetsSomeonePickAColour() {
        openBox()
        box().assertHeightIsAtLeast(48.dp).performTouchInput { click(center) }
        assertEquals("180°, 50%", reading())
        compose.onNodeWithText("OK").performClick()
        assertEquals(1, changed.size)
    }
}
