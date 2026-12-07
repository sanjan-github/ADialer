package com.adialer.app.data

import com.adialer.app.domain.IntervalUnit

enum class ThemeMode {
    SYSTEM,
    LIGHT,
    DARK
}

object PresetSnippets {
    val defaults: List<String> = listOf(
        "Please call me back when free.",
        "I'll reach in 10 minutes.",
        "Running slightly late, on my way.",
        "In a meeting right now, text me.",
        "Urgent — please pick up."
    )
}

data class AppSettings(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val amoledBlack: Boolean = false,
    val dynamicColor: Boolean = true,
    val defaultCancelShieldSeconds: Int = 3,
    val defaultChimeEnabled: Boolean = true,
    val defaultSpeakerphoneEnabled: Boolean = false,
    val defaultSimSubscriptionId: Int? = null,
    val defaultTotalRepeats: Int = 3,
    val defaultIntervalValue: Int = 5,
    val defaultIntervalUnit: IntervalUnit = IntervalUnit.MINUTES,
    val defaultStopIfAnswered: Boolean = true,
    val customSnippets: List<String> = emptyList(),
    val developerMode: Boolean = false
)
