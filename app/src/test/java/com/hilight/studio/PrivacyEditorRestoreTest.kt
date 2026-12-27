package com.hilight.studio

import android.os.Looper
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.remember
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/**
 * The camera/microphone rule editor keeps its unsaved changes when the activity is rebuilt from saved
 * state: a font size or language change (the manifest does not handle either), or the process being
 * killed in the background. The app rule editor already did; this one dropped every change.
 * Which rule is open is covered by `PrivacyRuleSaveTest`.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [37])
class PrivacyEditorRestoreTest {
    @get:Rule val compose = createComposeRule()

    /** The editor's LED previews animate forever, so time is advanced by hand, as the shot harness does. */
    private fun settle(ms: Long = 1_000) {
        compose.mainClock.autoAdvance = false
        repeat((ms / 100).toInt()) {
            compose.mainClock.advanceTimeBy(100)
            shadowOf(Looper.getMainLooper()).idle()
        }
        compose.waitForIdle()
    }

    @Test
    fun `disabling general limits keeps both privacy phases editable`() {
        val rule = PrivacyRule.default(PrivacyActivity.MICROPHONE)
        var saved: PrivacyRule? = null
        compose.setContent {
            MaterialTheme {
                PrivacyRuleEditorDialog(
                    rule = rule,
                    existing = listOf(rule),
                    testing = false,
                    onDismiss = {},
                    onSave = { saved = it },
                    onTest = {},
                    safetyGuardsDisabled = true,
                )
            }
        }
        settle()
        compose.onNodeWithText("Allow more than 30 seconds").assertDoesNotExist()
        compose.onNodeWithContentDescription("Light time")
            .performSemanticsAction(SemanticsActions.SetProgress) { it(45_000f) }
        settle()
        compose.onNodeWithContentDescription("Rest time")
            .performSemanticsAction(SemanticsActions.SetProgress) { it(12_000f) }
        settle()
        compose.onNodeWithText("Save").performClick()
        settle()
        assertEquals(rule.copy(lightMs = 45_000, cooldownMs = 12_000), saved)
    }

    @Test
    fun `an unsaved change in the privacy rule editor survives recreation`() {
        val mic = PrivacyRule.default(PrivacyActivity.MICROPHONE)
        var saved: PrivacyRule? = null
        val restore = StateRestorationTester(compose)
        var compositions = 0
        restore.setContent {
            remember { compositions++ }
            MaterialTheme {
                PrivacyRuleEditorDialog(
                    rule = mic,
                    existing = listOf(mic),
                    testing = false,
                    onDismiss = {},
                    onSave = { saved = it },
                    onTest = {},
                )
            }
        }

        settle()
        compose.onNodeWithText("Camera").performClick()    // an unsaved change
        settle()

        // The restore must really dispose and rebuild the content, which needs the clock running.
        compose.mainClock.autoAdvance = true
        restore.emulateSavedInstanceStateRestore()
        settle()
        assertEquals("the content was rebuilt", 2, compositions)

        compose.onNodeWithText("Save").performClick()
        settle()
        val camera = PrivacyRule.default(PrivacyActivity.CAMERA)
        assertEquals(mic.copy(activity = PrivacyActivity.CAMERA, color = camera.color), saved)
    }
}
