package com.hilight.studio

import android.graphics.Color
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertTouchHeightIsEqualTo
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [37])
class ColourTargetsTest {
    @get:Rule val compose = createComposeRule()

    private fun checkSwatches(width: Dp, palette: List<Int>) {
        val clicks = mutableListOf<Int>()
        compose.setContent {
            MaterialTheme {
                Box(Modifier.width(width)) {
                    ColourSwatches(
                        palette = palette,
                        selectedIndex = 0,
                        color = palette.first(),
                        name = { "Swatch $it" },
                        onSelect = { clicks.add(it) },
                        onCustom = { clicks.add(-1) },
                    )
                }
            }
        }
        val names = palette.indices.map { "Swatch $it" } + "Custom colour"
        names.forEach { name ->
            val target = compose.onNodeWithContentDescription(name)
            target.assertWidthIsAtLeast(48.dp).assertHeightIsAtLeast(48.dp)
            target.performTouchInput { click(center) }
        }
        assertEquals(palette.indices.toList() + -1, clicks)
    }

    @Test fun aNarrowPickerKeepsAllTenTargetsAndTheCustomButton() =
        checkSwatches(208.dp, PRESET_COLORS)

    @Test fun aNarrowAlbumPaletteKeepsRepeatedColoursIndependentlySelectable() =
        checkSwatches(176.dp, List(LED_COUNT) { Color.BLUE })

    @Test fun theHueTrackHasAFullTouchTarget() {
        compose.setContent { MaterialTheme { ColourControls(Color.BLUE, {}) } }
        compose.onNodeWithContentDescription("Hue").assertTouchHeightIsEqualTo(48.dp)
    }
}
