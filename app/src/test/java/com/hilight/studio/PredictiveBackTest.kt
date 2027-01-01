package com.hilight.studio

import android.app.Application
import androidx.activity.BackEventCompat
import androidx.activity.OnBackPressedDispatcher
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [37], application = Application::class)
class PredictiveBackTest {
    @get:Rule val compose = createComposeRule()
    private lateinit var dispatcher: OnBackPressedDispatcher
    private var page by mutableStateOf("Editor")
    private var commits = 0

    private fun showEditor() {
        compose.setContent {
            dispatcher = checkNotNull(LocalOnBackPressedDispatcherOwner.current).onBackPressedDispatcher
            PredictiveContent(
                page = page,
                backPage = "Home",
                onBack = {
                    commits++
                    page = "Home"
                },
                modifier = Modifier.fillMaxSize(),
            ) { Text(it) }
        }
        compose.onNodeWithText("Editor").assertExists()
    }

    private fun startSwipe(edge: Int) {
        compose.runOnIdle { dispatcher.dispatchOnBackStarted(BackEventCompat(0f, 0f, 0f, edge)) }
        compose.runOnIdle { dispatcher.dispatchOnBackProgressed(BackEventCompat(100f, 0f, .6f, edge)) }
        compose.onNodeWithText("Home").assertExists()
        compose.runOnIdle { assertEquals(0, commits) }
    }

    @Test fun cancelRestoresEditorAndNextGestureCommitsOnlyOnce() {
        showEditor()
        startSwipe(BackEventCompat.EDGE_LEFT)
        compose.runOnIdle { dispatcher.dispatchOnBackCancelled() }
        compose.onNodeWithText("Home").assertDoesNotExist()
        compose.onNodeWithText("Editor").assertExists()
        startSwipe(BackEventCompat.EDGE_RIGHT)
        compose.runOnIdle { dispatcher.onBackPressed() }
        compose.onNodeWithText("Editor").assertDoesNotExist()
        compose.runOnIdle {
            assertEquals(1, commits)
            assertFalse(dispatcher.hasEnabledCallbacks())
        }
    }

    @Test fun buttonBackRequiresNoGestureSamples() {
        showEditor()
        compose.runOnIdle { dispatcher.onBackPressed() }
        compose.onNodeWithText("Home").assertExists()
        compose.onNodeWithText("Editor").assertDoesNotExist()
        compose.runOnIdle { assertEquals(1, commits) }
    }

    @Test fun switchingPagesDuringASwipeDoesNotPopTheNewPage() {
        showEditor()
        startSwipe(BackEventCompat.EDGE_LEFT)
        compose.runOnIdle { page = "Other" }
        compose.runOnIdle { dispatcher.onBackPressed() }
        compose.onNodeWithText("Other").assertExists()
        compose.runOnIdle { assertEquals(0, commits) }
    }
}
