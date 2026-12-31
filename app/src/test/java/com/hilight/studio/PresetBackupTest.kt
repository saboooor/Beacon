package com.hilight.studio

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PresetBackupTest {
    private val custom = Preset("Evening", Ambient(
        pattern = Pattern.CUSTOM, perLed = List(LED_COUNT) { it }, rotateMs = 600, rotateFade = true,
    ))

    private fun backup(vararg entries: JSONObject) = JSONObject()
        .put("v", 1).put("presets", JSONArray(entries.toList())).toString()

    private fun rejects(raw: String) {
        assertTrue(runCatching { decodePresetBackup(raw) }.isFailure)
    }

    @Test fun `current and original preset exports load`() {
        assertEquals(listOf(custom), decodePresetBackup(backup(custom.toJson())))
        val old = custom.toJson()
        old.getJSONObject("ambient").remove("rotateFade")
        assertEquals(listOf(custom.copy(ambient = custom.ambient.copy(rotateFade = false))),
            decodePresetBackup(backup(old)))
    }

    @Test fun `duplicate names cannot silently replace an earlier look in one import`() {
        val other = Preset(custom.name, Ambient(pattern = Pattern.PULSE))
        rejects(backup(custom.toJson(), other.toJson()))
        val differentCase = other.copy(name = "evening")
        assertEquals(listOf(custom, differentCase), decodePresetBackup(backup(custom.toJson(), differentCase.toJson())))
    }

    @Test fun `one bad entry rejects the entire document`() {
        val malformed = listOf(
            JSONObject().put("name", "No look"),
            custom.toJson().put("name", "  "),
            custom.toJson().put("name", false),
            custom.toJson().put("name", "Other").put("ambient", JSONObject()),
        )
        for (entry in malformed) rejects(backup(custom.toJson(), entry))
    }

    @Test fun `invalid fields do not become default values or unsafe floats`() {
        for ((key, value) in listOf(
            "pattern" to "unknown", "brightness" to "NaN", "brightness" to 3,
            "speedMs" to 0, "randomSmooth" to "yes", "rotateFade" to "false",
            "perLed" to JSONArray().put(1),
        )) {
            val entry = custom.toJson()
            entry.getJSONObject("ambient").put(key, value)
            rejects(backup(entry))
        }
    }

    @Test fun `future versions and trailing documents fail and empty backups remain valid`() {
        rejects(JSONObject(backup()).put("v", 2).toString())
        rejects(backup() + "{}")
        rejects(backup() + "\u0000more")
        rejects(backup(custom.toJson()).replace(custom.name, "\\udfff"))
        assertEquals(emptyList<Preset>(), decodePresetBackup(backup()))
    }
}
