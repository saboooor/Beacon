package com.hilight.studio

import org.junit.Assert.assertEquals
import org.junit.Test

class PresetsTest {
    private val red = Ambient(pattern = Pattern.SOLID, color = 0xFFFF1744.toInt())
    private val blue = Ambient(pattern = Pattern.BREATHE, color = 0xFF2979FF.toInt())

    @Test
    fun `a name conflict keeps both looks and the same file is safe to import twice`() {
        val saved = listOf(Preset("Evening", red))
        val file = listOf(Preset("Evening", blue), Preset("Party", red))
        val merged = mergePresets(saved, file)
        assertEquals(saved + listOf(Preset("Evening (2)", blue), Preset("Party", red)), merged)
        assertEquals(merged, mergePresets(merged, file))
    }

    @Test
    fun `two looks with one name inside a file are both kept`() {
        val merged = mergePresets(emptyList(), listOf(Preset("Evening", red), Preset("Evening", blue)))
        assertEquals(listOf(Preset("Evening", red), Preset("Evening (2)", blue)), merged)
    }
}
