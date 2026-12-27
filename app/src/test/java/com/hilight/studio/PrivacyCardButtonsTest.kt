package com.hilight.studio

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [37], qualifiers = "w411dp-h914dp-xxhdpi")
class PrivacyCardButtonsTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun `rule actions stay separate and Test switches to Stop at double font size`() {
        val playing = mutableStateOf(false)
        val events = mutableListOf<String>()
        compose.mainClock.autoAdvance = false
        compose.setContent {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, 2f)) {
                HiLightTheme(dynamicColor = false) {
                    // a 360 dp phone less the tab's page padding
                    Box(Modifier.width(328.dp)) {
                        LazyColumn {
                            privacyRules(
                                rules = listOf(PrivacyRule.default(PrivacyActivity.CAMERA, "com.example.camera", "Instagram")),
                                isTesting = { playing.value },
                                onAdd = {},
                                onToggle = {},
                                onEdit = { events += "edit" },
                                onTest = {
                                    playing.value = !playing.value
                                    events += if (playing.value) "play" else "stop"
                                },
                                onDelete = { events += "delete" },
                            )
                        }
                    }
                }
            }
        }
        compose.mainClock.advanceTimeBy(500)
        val edit = compose.onNodeWithContentDescription("Edit")
        val test = compose.onNodeWithContentDescription("Test")
        val delete = compose.onNodeWithContentDescription("Delete")
        val bounds = listOf(edit, test, delete).map { it.getUnclippedBoundsInRoot() }
        assertTrue(bounds.zipWithNext().all { (a, b) -> a.top == b.top && a.right <= b.left })
        edit.performClick()
        test.performClick()
        compose.mainClock.advanceTimeBy(100)
        compose.onNodeWithContentDescription("Stop").performClick()
        compose.mainClock.advanceTimeBy(100)
        test.assertExists()
        delete.performClick()
        assertEquals(listOf("edit", "play", "stop", "delete"), events)
    }
}
