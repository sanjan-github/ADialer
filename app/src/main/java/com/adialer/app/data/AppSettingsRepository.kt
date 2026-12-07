package com.adialer.app.data

import android.content.SharedPreferences
import com.adialer.app.domain.IntervalUnit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Base64

class AppSettingsRepository(
    private val prefs: SharedPreferences,
    private val onNightModeChanged: (ThemeMode) -> Unit = {}
) {
    private val _settings = MutableStateFlow(readSettings())
    val settings: StateFlow<AppSettings> = _settings.asStateFlow()

    val current: AppSettings
        get() = _settings.value

    fun setThemeMode(mode: ThemeMode) {
        prefs.edit().putString(KEY_THEME_MODE, mode.name).apply()
        refresh()
        onNightModeChanged(mode)
    }

    fun setAmoledBlack(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_AMOLED_BLACK, enabled).apply()
        refresh()
    }

    fun setDynamicColor(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_DYNAMIC_COLOR, enabled).apply()
        refresh()
    }

    fun setDefaultCancelShieldSeconds(seconds: Int) {
        val sanitized = when (seconds) {
            0, 3, 5 -> seconds
            else -> seconds.coerceIn(0, 5)
        }
        prefs.edit().putInt(KEY_DEFAULT_CANCEL_SHIELD, sanitized).apply()
        refresh()
    }

    fun setDefaultChimeEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_DEFAULT_CHIME, enabled).apply()
        refresh()
    }

    fun setDefaultSpeakerphoneEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_DEFAULT_SPEAKERPHONE, enabled).apply()
        refresh()
    }

    fun setDefaultSimSubscriptionId(subscriptionId: Int?) {
        val editor = prefs.edit()
        if (subscriptionId == null) {
            editor.remove(KEY_DEFAULT_SIM_SUB_ID)
        } else {
            editor.putInt(KEY_DEFAULT_SIM_SUB_ID, subscriptionId)
        }
        editor.apply()
        refresh()
    }

    fun setDefaultTotalRepeats(totalRepeats: Int) {
        prefs.edit().putInt(KEY_DEFAULT_TOTAL_REPEATS, totalRepeats.coerceIn(1, 50)).apply()
        refresh()
    }

    fun setDefaultInterval(value: Int, unit: IntervalUnit) {
        prefs.edit()
            .putInt(KEY_DEFAULT_INTERVAL_VALUE, value.coerceAtLeast(1))
            .putString(KEY_DEFAULT_INTERVAL_UNIT, unit.name)
            .apply()
        refresh()
    }

    fun setDefaultStopIfAnswered(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_DEFAULT_STOP_IF_ANSWERED, enabled).apply()
        refresh()
    }

    fun setDeveloperMode(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_DEVELOPER_MODE, enabled).apply()
        refresh()
    }

    fun addCustomSnippet(rawText: String): Boolean {
        val trimmed = rawText.trim()
        if (trimmed.isEmpty()) return false
        val existing = _settings.value.customSnippets
        if (existing.any { it.equals(trimmed, ignoreCase = false) }) return false
        if (existing.size >= MAX_CUSTOM_SNIPPETS) return false
        saveCustomSnippets(existing + trimmed)
        return true
    }

    fun updateCustomSnippet(oldText: String, newRawText: String): Boolean {
        val trimmed = newRawText.trim()
        if (trimmed.isEmpty()) return false
        val existing = _settings.value.customSnippets
        val index = existing.indexOf(oldText)
        if (index < 0) return false
        if (existing.anyIndexed { idx, s -> idx != index && s == trimmed }) return false
        val updated = existing.toMutableList().apply { set(index, trimmed) }
        saveCustomSnippets(updated)
        return true
    }

    fun removeCustomSnippet(text: String) {
        val updated = _settings.value.customSnippets.filterNot { it == text }
        saveCustomSnippets(updated)
    }

    private fun saveCustomSnippets(snippets: List<String>) {
        prefs.edit().putString(KEY_CUSTOM_SNIPPETS, encodeSnippets(snippets)).apply()
        refresh()
    }

    private fun refresh() {
        _settings.value = readSettings()
    }

    private fun readSettings(): AppSettings {
        val defaults = AppSettings()
        val themeName = prefs.getString(KEY_THEME_MODE, defaults.themeMode.name)
        val themeMode = ThemeMode.entries.firstOrNull { it.name == themeName } ?: defaults.themeMode
        val intervalUnitName = prefs.getString(KEY_DEFAULT_INTERVAL_UNIT, defaults.defaultIntervalUnit.name)
        val intervalUnit = IntervalUnit.entries.firstOrNull { it.name == intervalUnitName }
            ?: defaults.defaultIntervalUnit
        val defaultSim = if (prefs.contains(KEY_DEFAULT_SIM_SUB_ID)) {
            prefs.getInt(KEY_DEFAULT_SIM_SUB_ID, -1).takeIf { it >= 0 }
        } else {
            null
        }
        return AppSettings(
            themeMode = themeMode,
            amoledBlack = prefs.getBoolean(KEY_AMOLED_BLACK, defaults.amoledBlack),
            dynamicColor = prefs.getBoolean(KEY_DYNAMIC_COLOR, defaults.dynamicColor),
            defaultCancelShieldSeconds = prefs.getInt(
                KEY_DEFAULT_CANCEL_SHIELD,
                defaults.defaultCancelShieldSeconds
            ).coerceIn(0, 5),
            defaultChimeEnabled = prefs.getBoolean(KEY_DEFAULT_CHIME, defaults.defaultChimeEnabled),
            defaultSpeakerphoneEnabled = prefs.getBoolean(
                KEY_DEFAULT_SPEAKERPHONE,
                defaults.defaultSpeakerphoneEnabled
            ),
            defaultSimSubscriptionId = defaultSim,
            defaultTotalRepeats = prefs.getInt(
                KEY_DEFAULT_TOTAL_REPEATS,
                defaults.defaultTotalRepeats
            ).coerceIn(1, 50),
            defaultIntervalValue = prefs.getInt(
                KEY_DEFAULT_INTERVAL_VALUE,
                defaults.defaultIntervalValue
            ).coerceAtLeast(1),
            defaultIntervalUnit = intervalUnit,
            defaultStopIfAnswered = prefs.getBoolean(
                KEY_DEFAULT_STOP_IF_ANSWERED,
                defaults.defaultStopIfAnswered
            ),
            customSnippets = decodeSnippets(prefs.getString(KEY_CUSTOM_SNIPPETS, null)),
            developerMode = prefs.getBoolean(KEY_DEVELOPER_MODE, defaults.developerMode)
        )
    }

    private inline fun <T> List<T>.anyIndexed(predicate: (Int, T) -> Boolean): Boolean {
        for (i in indices) {
            if (predicate(i, get(i))) return true
        }
        return false
    }

    companion object {
        const val PREFS_NAME = "adialer_settings"
        private const val MAX_CUSTOM_SNIPPETS = 25

        private const val KEY_THEME_MODE = "theme_mode"
        private const val KEY_AMOLED_BLACK = "amoled_black"
        private const val KEY_DYNAMIC_COLOR = "dynamic_color"
        private const val KEY_DEFAULT_CANCEL_SHIELD = "default_cancel_shield_seconds"
        private const val KEY_DEFAULT_CHIME = "default_chime_enabled"
        private const val KEY_DEFAULT_SPEAKERPHONE = "default_speakerphone_enabled"
        private const val KEY_DEFAULT_SIM_SUB_ID = "default_sim_subscription_id"
        private const val KEY_DEFAULT_TOTAL_REPEATS = "default_total_repeats"
        private const val KEY_DEFAULT_INTERVAL_VALUE = "default_interval_value"
        private const val KEY_DEFAULT_INTERVAL_UNIT = "default_interval_unit"
        private const val KEY_DEFAULT_STOP_IF_ANSWERED = "default_stop_if_answered"
        private const val KEY_CUSTOM_SNIPPETS = "custom_snippets_b64"
        private const val KEY_DEVELOPER_MODE = "developer_mode"

        internal fun encodeSnippets(snippets: List<String>): String {
            val encoder = Base64.getEncoder()
            return snippets.joinToString(separator = "\n") { snippet ->
                encoder.encodeToString(snippet.toByteArray(Charsets.UTF_8))
            }
        }

        internal fun decodeSnippets(encoded: String?): List<String> {
            if (encoded.isNullOrBlank()) return emptyList()
            val decoder = Base64.getDecoder()
            return encoded.split('\n')
                .asSequence()
                .filter { it.isNotBlank() }
                .mapNotNull { token ->
                    runCatching {
                        String(decoder.decode(token), Charsets.UTF_8)
                    }.getOrNull()
                }
                .map { it.trim() }
                .filter { it.isNotEmpty() }
                .distinct()
                .toList()
        }
    }
}
