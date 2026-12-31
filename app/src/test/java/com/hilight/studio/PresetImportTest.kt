package com.hilight.studio

import android.content.Context
import android.os.Looper
import androidx.test.core.app.ApplicationProvider
import com.hilight.studio.Fixtures.set
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** A pasted preset that can't be saved must not replace a saved look, in memory or on disk. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [37])
class PresetImportTest {

    private val context get() = ApplicationProvider.getApplicationContext<Context>()
    private lateinit var store: Store

    @Before
    fun setUp() {
        Fixtures.resetSingleton()
        context.getSharedPreferences("hilight", Context.MODE_PRIVATE).edit().clear().commit()
        store = Store.get(context)
        shadowOf(Looper.getMainLooper()).idle()
        store.root.onStateChanged = null
        Fixtures.pinNoRoot(store)
        store.set("_ambient", Ambient(pattern = Pattern.SOLID, color = 0xFF0000FF.toInt()))
        store.savePreset("Desk")
    }

    private fun reloaded(): List<Preset> {
        Fixtures.resetSingleton()
        return Store.get(context).presets.value
    }

    @Test
    fun `pasting a backup appends its names without reordering earlier presets`() {
        store.savePreset("Zulu")
        store.savePreset("Afternoon")
        val before = store.presets.value
        assertEquals(0, store.importPresets(store.exportPresets()))
        assertEquals(before, store.presets.value)
        val incoming = Preset("Desk", Ambient(pattern = Pattern.PULSE))
        val numbered = incoming.copy(name = "Desk (2)")
        val file = org.json.JSONObject().put("v", 1)
            .put("presets", org.json.JSONArray().put(incoming.toJson()).put(numbered.toJson())).toString()
        val expected = before + incoming.copy(name = "Desk (3)") + numbered
        assertEquals(2, store.importPresets(file))
        assertEquals(0, store.importPresets(file))
        assertEquals(expected, store.presets.value)
        assertEquals(expected, reloaded())
    }

    @Test
    fun `a conflict keeps both looks and a repeated paste adds nothing`() {
        val before = store.presets.value
        val incoming = Preset("Desk", Ambient(pattern = Pattern.SOLID, color = 0xFFFF0000.toInt()))
        val file = org.json.JSONObject().put("v", 1)
            .put("presets", org.json.JSONArray().put(incoming.toJson())).toString()
        assertEquals(1, store.importPresets(file))
        assertEquals(0, store.importPresets(file))
        assertEquals(before + incoming.copy(name = "Desk (2)"), store.presets.value)
        assertEquals(store.presets.value, reloaded())
    }

    @Test
    fun `a paste with one broken look imports none of it`() {
        val before = store.presets.value
        val result = store.importPresets("""{"v":1,"presets":[{"name":"Night","ambient":{"pattern":"solid","brightness":0.4}},{"name":"Desk","ambient":{"pattern":"random","randomSaturation":"NaN"}}]}""")
        assertNull(result)
        assertEquals(before, store.presets.value)
        assertEquals(before, reloaded())
    }

    @Test
    fun `an unreadable entry rejects the whole document even alongside a valid look`() {
        val before = store.presets.value
        val valid = Preset("Night", Ambient(pattern = Pattern.SOLID)).toJson()
        val result = store.importPresets("""{"v":1,"presets":[{"name":"Broken"},$valid]}""")
        assertNull(result)
        assertEquals(before, store.presets.value)
        assertEquals(before, reloaded())
    }
}
