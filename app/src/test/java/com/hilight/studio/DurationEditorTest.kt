package com.hilight.studio

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [37])
class DurationEditorTest {
    @get:Rule val compose = createComposeRule()

    private val changed = mutableListOf<Int>()

    private fun editor() = StateRestorationTester(compose).apply {
        setContent {
            MaterialTheme {
                Column {
                    GatedDurationSlider(
                        label = "Show for",
                        valueMs = 8_000,
                        minMs = 2_000,
                        safeMaxMs = 30_000,
                        extendedMaxMs = 60_000,
                        unlockLabel = "Allow longer",
                        warnFirst = "Longer than usual?" to "First warning",
                        warnSecond = "Are you sure?" to "Second warning",
                        onChange = { changed.add(it) },
                    )
                }
            }
        }
    }

    @Test fun cancellingARestoredWarningLeavesTheShortRangeInForce() {
        val restore = editor()
        compose.onNodeWithText("Allow longer").performClick()
        compose.onNodeWithText("Continue").performClick()
        restore.emulateSavedInstanceStateRestore()
        compose.onNodeWithText("Second warning").assertExists()
        compose.onNodeWithText("Keep it short").performClick()
        compose.onNodeWithText("Allow longer").assertIsOff()
        compose.onNodeWithText("8.0s").performClick()
        compose.onNode(hasSetTextAction()).performTextReplacement("45")
        compose.onNodeWithText("Save").assertIsNotEnabled()
        assertTrue(changed.isEmpty())
    }

    @Test fun aConfirmedLongDraftKeepsItsMillisecondsAndCommitsOnce() {
        val restore = editor()
        compose.onNodeWithText("Allow longer").performClick()
        compose.onNodeWithText("Continue").performClick()
        compose.onNodeWithText("I understand").performClick()
        compose.onNodeWithText("8.0s").performClick()
        compose.onNode(hasSetTextAction()).performTextReplacement("45,123")
        restore.emulateSavedInstanceStateRestore()
        compose.onNode(hasSetTextAction()).assertTextContains("45,123")
        assertTrue(changed.isEmpty())
        compose.onNodeWithText("Save").performClick()
        compose.onNodeWithText("Allow longer").assertIsOn()
        assertEquals(listOf(45_123), changed)
    }

    @Test fun anOutOfRangeDraftCanBeRestoredAndDiscarded() {
        val restore = editor()
        compose.onNodeWithText("8.0s").performClick()
        compose.onNode(hasSetTextAction()).performTextReplacement("30.001")
        restore.emulateSavedInstanceStateRestore()
        compose.onNode(hasSetTextAction()).assertTextContains("30.001")
        compose.onNodeWithText("Save").assertIsNotEnabled()
        compose.onNodeWithText("Cancel").performClick()
        compose.onNodeWithText("8.0s").performClick()
        compose.onNode(hasSetTextAction()).assertTextContains("8")
        assertTrue(changed.isEmpty())
    }

    @Test fun theExactSecondsButtonNamesTheSettingAndItsCurrentDuration() {
        editor()
        compose.onNodeWithContentDescription("Show for, 8.0s").assertHasClickAction()
    }
}
