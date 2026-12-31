package com.hilight.studio

import org.json.JSONObject
import org.json.JSONTokener

/** Preference reads are tolerant. Imports must never replace a saved look with coerced defaults. */
internal fun decodePresetBackup(raw: String): List<Preset> {
    require('\u0000' !in raw)
    val reader = JSONTokener(raw)
    val root = reader.nextValue() as? JSONObject ?: error("Expected a preset document")
    require(reader.nextClean() == '\u0000')
    if (root.has("v")) require((root.get("v") as? Number)?.toDouble() == 1.0)
    val entries = root.getJSONArray("presets")
    val names = mutableSetOf<String>()
    return List(entries.length()) { index ->
        val entry = entries.getJSONObject(index)
        val name = entry.get("name")
        require(name is String && name.isNotBlank() && name.isBackupText())
        require(names.add(name)) { "Duplicate preset name" }
        val look = entry.getJSONObject("ambient")
        RuleBackup.validateLook(look)
        // The original preset export predates rotation fades.
        require(!look.has("rotateFade") || look.get("rotateFade") is Boolean)
        Preset(name, Ambient.fromJson(look))
    }
}
