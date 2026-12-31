package com.hilight.studio

import android.graphics.Color
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [37])
class ColourEditorRestoreTest {
    @get:Rule val compose = createComposeRule()
    private val changed = mutableListOf<Int>()

    private fun editor() = StateRestorationTester(compose).apply {
        setContent {
            var colour by rememberSaveable { mutableIntStateOf(Color.BLUE) }
            MaterialTheme {
                ColourControls(colour, {
                    changed.add(it)
                    colour = it
                })
            }
        }
    }

    private fun reading(label: String) =
        compose.onNodeWithContentDescription(label).fetchSemanticsNode().config[SemanticsProperties.StateDescription]

    private fun saturation(value: Float) = compose.onNodeWithContentDescription("Saturation")
        .performSemanticsAction(SemanticsActions.SetProgress) { it(value) }

    private fun pickCentre() {
        compose.onNodeWithContentDescription("Custom colour").performClick()
        compose.onNodeWithContentDescription("Hue, Saturation").performTouchInput { click(center) }
        assertEquals("180°, 50%", reading("Hue, Saturation"))
    }

    @Test fun restoringTheColourBoxKeepsTheDraftUntilConfirmed() {
        val restore = StateRestorationTester(compose)
        restore.setContent { MaterialTheme { ColorPicker(Color.BLUE, { changed.add(it) }, "LED") } }
        compose.onNodeWithText("LED").performClick()
        pickCentre()
        restore.emulateSavedInstanceStateRestore()
        assertEquals("180°, 50%", reading("Hue, Saturation"))
        assertTrue(changed.isEmpty())
        compose.onNodeWithText("OK").performClick()
        restore.emulateSavedInstanceStateRestore()
        assertTrue(changed.isEmpty())
        compose.onNodeWithText("Save").performClick()
        assertEquals(listOf(Color.HSVToColor(floatArrayOf(180f, 0.5f, 1f))), changed)
    }

    @Test fun dismissingARestoredBoxDiscardsItsDraft() {
        val restore = editor()
        pickCentre()
        restore.emulateSavedInstanceStateRestore()
        compose.onNodeWithText("Cancel").performClick()
        compose.onNodeWithContentDescription("Custom colour").performClick()
        assertEquals("240°, 100%", reading("Hue, Saturation"))
        compose.onNodeWithText("OK").performClick()
        assertTrue(changed.isEmpty())
    }

    @Test fun resaturatingAfterRecreationReturnsToBlue() {
        val restore = editor()
        saturation(0f)
        assertEquals(Color.WHITE, changed.last())
        assertEquals("240°", reading("Hue"))
        restore.emulateSavedInstanceStateRestore()
        assertEquals("240°", reading("Hue"))
        saturation(1f)
        assertEquals(Color.BLUE, changed.last())
    }
}
