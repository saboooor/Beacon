package com.hilight.studio

import android.content.Context
import android.content.res.Configuration
import androidx.test.core.app.ApplicationProvider
import java.util.Locale
import org.json.JSONArray
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [37])
class RuleImportTest {
    private val context get() = ApplicationProvider.getApplicationContext<Context>()
    private val prefs get() = context.getSharedPreferences("hilight", Context.MODE_PRIVATE)
    private val legacy = AppRule("com.example.chat", "Chat", conversationKey = "東京 🌙", keyword = "Weekend")

    @Test fun `the rules measured before import match preferences, reload and the next export`() {
        val store = Fixtures.freshStore()
        val file = RuleBackup.encode(listOf(legacy))
        val imported = RuleBackup.read(file.byteInputStream())
        val expected = listOf(legacy.withStableIdentity())
        assertEquals(expected, RuleBackup.merge(emptyList(), imported).storedRules)
        assertEquals(1, store.importRules(imported).added)
        assertEquals(expected, store.rules.value)
        assertEquals(legacy.id, JSONArray(prefs.getString("rules", null)!!).getJSONObject(0).getString("stableId"))
        Fixtures.resetSingleton()
        val reloaded = Store.get(context)
        assertEquals(expected, reloaded.rules.value)
        assertEquals(expected, RuleBackup.decode(RuleBackup.encode(reloaded.rules.value)))
        assertEquals(1, reloaded.importRules(imported).skipped)
    }

    @Test fun `a rejected legacy import leaves existing rules and preferences unchanged`() {
        val store = Fixtures.freshStore()
        store.importRules(listOf(legacy))
        val saved = store.rules.value
        val stored = prefs.getString("rules", null)
        val many = List(160) { legacy.copy(conversationKey = "x".repeat(4000) + it) }
        val imported = RuleBackup.decode(RuleBackup.encode(many))
        assertThrows(RuleBackup.TooLarge::class.java) { store.importRules(imported) }
        assertEquals(saved, store.rules.value)
        assertEquals(stored, prefs.getString("rules", null))
    }

    @Test fun `import errors explain size and count independently in each language`() {
        for (locale in listOf(Locale.ENGLISH, Locale.JAPANESE)) {
            val config = Configuration(context.resources.configuration).apply { setLocale(locale) }
            val res = context.createConfigurationContext(config).resources
            val size = ruleImportFailure(res, RuleBackup.TooLarge())
            assertTrue(size.contains(if (locale == Locale.JAPANESE) "上限" else "backup limit"))
            val count = ruleImportFailure(res, RuleBackup.TooManyRules(505))
            assertTrue("505" in count && "500" in count)
            assertEquals(res.getString(R.string.rules_backup_failed), ruleImportFailure(res, IllegalArgumentException()))
        }
    }
}
