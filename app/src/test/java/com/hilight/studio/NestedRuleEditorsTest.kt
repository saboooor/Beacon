package com.hilight.studio

import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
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

/** A field inside a rule opens a second dialog. Its Save must only update the rule draft. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [37])
class NestedRuleEditorsTest {
    @get:Rule val compose = createComposeRule()

    @Test fun appRuleRestoresAnOpenDurationEditor() {
        val rule = AppRule(pkg = "example.chat", label = "Chat", pattern = Pattern.SOLID, stableId = "rule-1")
        var saved: AppRule? = null
        val restore = StateRestorationTester(compose)
        restore.setContent {
            MaterialTheme {
                RuleEditorDialog(
                    rule = rule,
                    isNew = false,
                    existing = listOf(rule),
                    presets = emptyList(),
                    learnedPackages = emptySet(),
                    chatIsGroup = false,
                    screenOffOnly = false,
                    testing = false,
                    onDismiss = {},
                    onSave = { saved = it },
                    onTest = {},
                    faceDownNoticeAccepted = true,
                    faceDownSensorAvailable = false,
                    faceDownState = FaceDownState.INACTIVE,
                    onAcceptFaceDownNotice = {},
                    onCopy = null,
                    onAddPrivacy = null,
                )
            }
        }
        compose.onNodeWithContentDescription("Show for, 10s").performScrollTo().performClick()
        compose.onNode(hasSetTextAction() and hasText("10")).performTextReplacement("12.345")
        restore.emulateSavedInstanceStateRestore()
        compose.onNode(hasSetTextAction() and hasText("12.345")).assertExists()
        compose.onAllNodesWithText("Save")[1].performClick()
        assertNull(saved)
        compose.onNodeWithText("Save").performClick()
        assertEquals(rule.copy(durationMs = 12_345), saved)
    }

    @Test fun privacyRuleRestoresAnOpenColourEditor() {
        val rule = PrivacyRule.default(PrivacyActivity.CAMERA).copy(pattern = Pattern.SOLID)
        var saved: PrivacyRule? = null
        val restore = StateRestorationTester(compose)
        restore.setContent {
            MaterialTheme {
                PrivacyRuleEditorDialog(
                    rule = rule,
                    existing = listOf(rule),
                    testing = false,
                    onDismiss = {},
                    onSave = { saved = it },
                    onTest = {},
                )
            }
        }
        compose.onNodeWithText("Colour").performScrollTo().performClick()
        compose.onNode(hasSetTextAction()).performTextReplacement("10abdf")
        restore.emulateSavedInstanceStateRestore()
        compose.onNode(hasSetTextAction()).assertTextContains("10ABDF")
        compose.onAllNodesWithText("Save")[1].performClick()
        assertNull(saved)
        compose.onNodeWithText("Save").performClick()
        assertEquals(rule.copy(color = 0xFF10ABDF.toInt()), saved)
    }
}
