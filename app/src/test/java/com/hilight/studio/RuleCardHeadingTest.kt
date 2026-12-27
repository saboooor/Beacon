package com.hilight.studio

import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.hilight.studio.Fixtures.set
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Each rule card's title is a heading, so TalkBack users can jump from card to card. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [37], qualifiers = "w411dp-h2400dp")
class RuleCardHeadingTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun `app and chat headings and ring previews stay accessible when a rule is switched off`() {
        val store = Fixtures.freshStore()
        val rules = Fixtures.rules()
        store.set("_rules", rules)
        store.set("_lastMatch", mapOf(rules.last().id to 1L))
        compose.mainClock.autoAdvance = false    // the LED previews animate forever
        compose.setContent {
            HiLightTheme(dynamicColor = false) {
                AppRulesScreen(store)
            }
        }
        compose.mainClock.advanceTimeBy(500)
        val chat = compose.onNode(hasText("Family") and isHeading(), useUnmergedTree = true)
            .getUnclippedBoundsInRoot()
        compose.onNode(hasText("Gmail") and isHeading(), useUnmergedTree = true).assertExists()

        val status = compose.onNodeWithText("Last matched over a week ago").getUnclippedBoundsInRoot()
        val delete = compose.onAllNodesWithContentDescription("Delete")[rules.lastIndex].getUnclippedBoundsInRoot()
        assertTrue(status.left >= delete.right && status.top < delete.bottom && status.bottom > delete.top)

        val ring = compose.onNodeWithContentDescription("Preview of Heartbeat across eight LEDs")
            .getUnclippedBoundsInRoot()
        assertEquals(ring.right - ring.left, ring.bottom - ring.top)
        val toggle = compose.onNodeWithContentDescription("Family rule")
        assertTrue(ring.right <= chat.left && chat.right <= toggle.getUnclippedBoundsInRoot().left)
        toggle.performClick()
        compose.mainClock.advanceTimeBy(500)
        compose.onNodeWithContentDescription("Preview off: Heartbeat").assertExists()
        compose.onNodeWithContentDescription("Preview of Pulse across eight LEDs").assertExists()
    }
}
