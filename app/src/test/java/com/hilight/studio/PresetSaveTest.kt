package com.hilight.studio

import org.junit.Assert.assertEquals
import org.junit.Test

class PresetSaveTest {
    private fun preset(name: String) = Preset(name, Ambient())

    @Test fun blankNamesSkipNumbersStillInUseAfterDeletion() {
        val saved = listOf(preset("Preset 2"))
        assertEquals(PresetSaveTarget("Preset 3", false), presetSaveTarget("  ", saved) { "Preset $it" })
        assertEquals(PresetSaveTarget("Preset 1", false), presetSaveTarget("", emptyList()) { "Preset $it" })
    }

    @Test fun localizedNamesCanSkipSeveralOccupiedSlots() {
        val saved = listOf(preset("プリセット 3"), preset("プリセット 4"))
        assertEquals(PresetSaveTarget("プリセット 5", false), presetSaveTarget("", saved) { "プリセット $it" })
    }

    @Test fun anUnnumberedTranslationCannotSilentlyOverwriteAPreset() {
        val saved = listOf(preset("Preset"))
        assertEquals(PresetSaveTarget("Preset", true), presetSaveTarget("", saved) { "Preset" })
    }

    @Test fun typedNamesUseTrimmedCaseSensitiveMatching() {
        val saved = listOf(preset("Evening"))
        assertEquals(PresetSaveTarget("Evening", true), presetSaveTarget(" Evening ", saved) { "Preset $it" })
        assertEquals(PresetSaveTarget("evening", false), presetSaveTarget("evening", saved) { "Preset $it" })
    }
}
