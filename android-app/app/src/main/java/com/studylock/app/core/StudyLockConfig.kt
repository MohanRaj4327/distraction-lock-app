package com.studylock.app.core

object StudyLockConfig {
    const val SELF_PACKAGE = "com.studylock.app"
    const val SETTINGS_PACKAGE = "com.android.settings"

    const val INSTAGRAM_PACKAGE = "com.instagram.android"
    const val INSTAGRAM_LITE_PACKAGE = "com.instagram.lite"
    const val YOUTUBE_PACKAGE = "com.google.android.youtube"

    const val DEFAULT_DURATION_MINUTES = 60
    const val MIN_DURATION_MINUTES = 1
    const val MAX_DURATION_MINUTES = 720

    val PRESET_DURATIONS_MINUTES = listOf(15, 30, 60, 120)

    val LOCKED_PACKAGE_LABELS: Map<String, String> = mapOf(
        INSTAGRAM_PACKAGE to "Instagram",
        INSTAGRAM_LITE_PACKAGE to "Instagram Lite",
        YOUTUBE_PACKAGE to "YouTube"
    )

    val SENSITIVE_SETTINGS_KEYWORDS: List<String> = listOf(
        "force stop",
        "uninstall",
        "use study lock",
        "accessibility",
        "stop"
    )
}
