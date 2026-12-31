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

    @Test
    fun `a generated name cannot take a later explicit name from the backup`() {
        val saved = listOf(Preset("Desk", red))
        val file = listOf(Preset("Desk", blue), Preset("Desk (2)", blue), Preset("Desk (3)", red))
        val expected = saved + listOf(Preset("Desk (4)", blue), file[1], file[2])
        val merged = mergePresets(saved, file)
        assertEquals(expected, merged)
        assertEquals(expected.toSet(), mergePresets(saved, file.reversed()).toSet())
        assertEquals(expected, mergePresets(merged, file))
    }

    @Test
    fun `deleting an earlier copy does not duplicate a later copy on reimport`() {
        val saved = listOf(Preset("Desk", red), Preset("Desk (3)", blue))
        assertEquals(saved, mergePresets(saved, listOf(Preset("Desk", blue))))
        val named = listOf(Preset("Desk", red), Preset("Desk (02)", blue))
        assertEquals(named + Preset("Desk (2)", blue), mergePresets(named, listOf(Preset("Desk", blue))))
    }

    @Test
    fun `merging preserves older saved entries even when their names repeat`() {
        val saved = listOf(Preset("Desk", red), Preset("Desk", blue))
        val extra = Preset("Outside", blue)
        assertEquals(saved + extra, mergePresets(saved, listOf(extra)))
    }
}
