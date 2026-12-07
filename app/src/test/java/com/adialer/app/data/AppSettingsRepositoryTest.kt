package com.adialer.app.data

import android.content.SharedPreferences
import com.adialer.app.domain.IntervalUnit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AppSettingsRepositoryTest {

    @Test
    fun `persists theme, defaults, developer mode, and invokes night callback`() {
        val prefs = InMemorySharedPreferences()
        val nightCallbacks = mutableListOf<ThemeMode>()
        val repo = AppSettingsRepository(prefs) { nightCallbacks += it }

        assertEquals(ThemeMode.SYSTEM, repo.current.themeMode)
        assertFalse(repo.current.amoledBlack)
        assertTrue(repo.current.dynamicColor)
        assertFalse(repo.current.developerMode)
        assertEquals(3, repo.current.defaultCancelShieldSeconds)

        repo.setThemeMode(ThemeMode.DARK)
        repo.setAmoledBlack(true)
        repo.setDynamicColor(false)
        repo.setDefaultCancelShieldSeconds(5)
        repo.setDefaultChimeEnabled(false)
        repo.setDefaultSpeakerphoneEnabled(true)
        repo.setDefaultSimSubscriptionId(2)
        repo.setDefaultTotalRepeats(7)
        repo.setDefaultInterval(15, IntervalUnit.SECONDS)
        repo.setDefaultStopIfAnswered(false)
        repo.setDeveloperMode(true)

        assertEquals(listOf(ThemeMode.DARK), nightCallbacks)

        // Reload fresh repository from same SharedPreferences
        val reloaded = AppSettingsRepository(prefs)
        assertEquals(ThemeMode.DARK, reloaded.current.themeMode)
        assertTrue(reloaded.current.amoledBlack)
        assertFalse(reloaded.current.dynamicColor)
        assertEquals(5, reloaded.current.defaultCancelShieldSeconds)
        assertFalse(reloaded.current.defaultChimeEnabled)
        assertTrue(reloaded.current.defaultSpeakerphoneEnabled)
        assertEquals(2, reloaded.current.defaultSimSubscriptionId)
        assertEquals(7, reloaded.current.defaultTotalRepeats)
        assertEquals(15, reloaded.current.defaultIntervalValue)
        assertEquals(IntervalUnit.SECONDS, reloaded.current.defaultIntervalUnit)
        assertFalse(reloaded.current.defaultStopIfAnswered)
        assertTrue(reloaded.current.developerMode)

        reloaded.setDefaultSimSubscriptionId(null)
        assertNull(reloaded.current.defaultSimSubscriptionId)
    }

    @Test
    fun `custom snippets preserve special characters, newlines, and deduplicate`() {
        val prefs = InMemorySharedPreferences()
        val repo = AppSettingsRepository(prefs)

        assertFalse(repo.addCustomSnippet("   "))
        assertTrue(repo.addCustomSnippet("  Call back|soon,\n\"Urgent\" 👍  "))
        assertFalse(repo.addCustomSnippet("Call back|soon,\n\"Urgent\" 👍"))
        assertTrue(repo.addCustomSnippet("On my way!"))

        assertEquals(
            listOf("Call back|soon,\n\"Urgent\" 👍", "On my way!"),
            repo.current.customSnippets
        )

        val reloaded = AppSettingsRepository(prefs)
        assertEquals(repo.current.customSnippets, reloaded.current.customSnippets)

        assertTrue(reloaded.updateCustomSnippet("On my way!", "Reached gate"))
        reloaded.removeCustomSnippet("Call back|soon,\n\"Urgent\" 👍")
        assertEquals(listOf("Reached gate"), reloaded.current.customSnippets)
    }

    private class InMemorySharedPreferences : SharedPreferences {
        private val data = linkedMapOf<String, Any?>()

        override fun getAll(): MutableMap<String, *> = data.toMutableMap()
        override fun getString(key: String?, defValue: String?): String? =
            (data[key] as? String) ?: defValue
        override fun getStringSet(key: String?, defValues: MutableSet<String>?): MutableSet<String>? =
            defValues
        override fun getInt(key: String?, defValue: Int): Int = (data[key] as? Int) ?: defValue
        override fun getLong(key: String?, defValue: Long): Long = (data[key] as? Long) ?: defValue
        override fun getFloat(key: String?, defValue: Float): Float = (data[key] as? Float) ?: defValue
        override fun getBoolean(key: String?, defValue: Boolean): Boolean =
            (data[key] as? Boolean) ?: defValue
        override fun contains(key: String?): Boolean = data.containsKey(key)
        override fun edit(): SharedPreferences.Editor = EditorImpl()
        override fun registerOnSharedPreferenceChangeListener(listener: SharedPreferences.OnSharedPreferenceChangeListener?) = Unit
        override fun unregisterOnSharedPreferenceChangeListener(listener: SharedPreferences.OnSharedPreferenceChangeListener?) = Unit

        private inner class EditorImpl : SharedPreferences.Editor {
            private val pending = linkedMapOf<String, Any?>()
            private var clearAll = false

            override fun putString(key: String?, value: String?) = apply { if (key != null) pending[key] = value }
            override fun putStringSet(key: String?, values: MutableSet<String>?) = this
            override fun putInt(key: String?, value: Int) = apply { if (key != null) pending[key] = value }
            override fun putLong(key: String?, value: Long) = apply { if (key != null) pending[key] = value }
            override fun putFloat(key: String?, value: Float) = apply { if (key != null) pending[key] = value }
            override fun putBoolean(key: String?, value: Boolean) = apply { if (key != null) pending[key] = value }
            override fun remove(key: String?) = apply { if (key != null) pending[key] = null }
            override fun clear() = apply { clearAll = true }

            override fun commit(): Boolean {
                apply()
                return true
            }

            override fun apply() {
                if (clearAll) data.clear()
                pending.forEach { (k, v) ->
                    if (v == null) data.remove(k) else data[k] = v
                }
            }
        }
    }
}
