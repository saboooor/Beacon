package com.hilight.studio

import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Colour circles are named radio buttons: TalkBack reads "Green, selected", and a tap picks the colour. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [37])
class ColourSwatchTest {
    @get:Rule val compose = createComposeRule()

    @Test fun swatchesAreNamedSelectableRadioButtons() {
        val green = PRESET_COLORS.first { colourNameRes(it) == R.string.colour_green }
        val blue = PRESET_COLORS.first { colourNameRes(it) == R.string.colour_blue }
        var picked = green
        compose.setContent { MaterialTheme { ColourControls(green, { picked = it }) } }

        compose.onNodeWithContentDescription("Green").assertIsSelected()
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.RadioButton))
        compose.onNodeWithContentDescription("Blue").assertIsNotSelected().performClick()
        assertEquals(blue, picked)
    }

    @Test fun hexInputWaitsForAllSixDigitsAndOnlyCommitsOnSave() {
        var picked: Int? = null
        compose.setContent { MaterialTheme { ColorPicker(0xFFFF0000.toInt(), { picked = it }, "LED") } }
        compose.onNodeWithText("LED").performClick()
        compose.onNode(hasSetTextAction()).performTextReplacement("10AB")
        compose.onNodeWithText("Save").assertIsNotEnabled()
        compose.onNode(hasSetTextAction()).performTextReplacement("#10ABDF")
        assertNull(picked)
        compose.onNodeWithText("Save").performClick()
        assertEquals(0xFF10ABDF.toInt(), picked)
    }

    @Test fun aPasteCannotSilentlyDropDigitsOrStripInvalidCharacters() {
        val restore = StateRestorationTester(compose)
        var picked: Int? = null
        restore.setContent { MaterialTheme { ColorPicker(0xFFFF0000.toInt(), { picked = it }, "LED") } }
        compose.onNodeWithText("LED").performClick()
        listOf("#FF10ABDF", "10xABDF", "12 34AB", "+12345", "12345G").forEach {
            compose.onNode(hasSetTextAction()).performTextReplacement(it)
            compose.onNodeWithText("Save").assertIsNotEnabled()
            compose.onNode(hasSetTextAction()).assertTextContains(it.removePrefix("#"))
        }
        restore.emulateSavedInstanceStateRestore()
        compose.onNode(hasSetTextAction()).assertTextContains("12345G")
        compose.onNodeWithText("Enter six digits using 0–9 and A–F.").assertExists()
        compose.onNodeWithText("Save").assertIsNotEnabled()
        compose.onNode(hasSetTextAction()).performTextReplacement("  #10abdf  ")
        assertNull(picked)
        compose.onNodeWithText("Save").performClick()
        assertEquals(0xFF10ABDF.toInt(), picked)
    }

    @Test fun aSwatchCanReplaceAnInvalidPasteWithoutSavingIt() {
        var picked: Int? = null
        compose.setContent { MaterialTheme { ColorPicker(0xFFFF0000.toInt(), { picked = it }, "LED") } }
        compose.onNodeWithText("LED").performClick()
        compose.onNode(hasSetTextAction()).performTextReplacement("12x34AB")
        compose.onNodeWithText("Save").assertIsNotEnabled()
        compose.onNodeWithContentDescription("Blue").performScrollTo().performClick().assertIsSelected()
        assertNull(picked)
        compose.onNodeWithText("Save").assertIsEnabled().performClick()
        assertEquals(PRESET_COLORS.first { colourNameRes(it) == R.string.colour_blue }, picked)
    }
}
