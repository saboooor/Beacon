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
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [37])
class MusicControlsTest {
    @get:Rule val compose = createComposeRule()

    @Test fun assignmentsSurviveChangingStyleAndResetOnlyChangesTheMapping() {
        var look by mutableStateOf(MusicLook())
        compose.setContent {
            MaterialTheme {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    MusicLookControls(look, null) { look = it }
                }
            }
        }
        val shizuku = compose.onNodeWithText("Shizuku fallback")
        shizuku.assertDoesNotExist()
        compose.onNodeWithText("Bands").performClick()
        compose.onNodeWithContentDescription("LED 8").performScrollTo().performClick().assertIsSelected()
        compose.onNodeWithText("LED 8 · 6400–16000 Hz").performScrollTo().performClick()
        compose.onNodeWithText("Below 100 Hz").performClick()
        assertEquals(listOf(0, 1, 2, 3, 4, 5, 6, 0), look.bands)
        shizuku.performScrollTo().performClick()
        assertFalse(look.allowShizuku)
        compose.onNodeWithText("Meter").performScrollTo().performClick()
        compose.onNodeWithContentDescription("LED 8").assertDoesNotExist()
        compose.onNodeWithText("Bands").performClick()
        assertEquals(0, look.bands.last())
        compose.onNodeWithText("Reset").performScrollTo().performClick()
        assertEquals(MusicLook(MusicStyle.BANDS, allowShizuku = false), look)
    }
}
