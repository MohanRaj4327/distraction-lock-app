package com.studylock.app.core

data class VisibleWindow(
    val packageName: String,
    val visibleTextTokens: List<String> = emptyList()
)

sealed class BlockDecision {
    data object Allow : BlockDecision()
    data class Block(
        val packageName: String,
        val appDisplayName: String,
        val isTamperProtection: Boolean = false
    ) : BlockDecision()
}

class ForegroundBlockEvaluator {

    fun evaluate(
        snapshot: StudyLockSnapshot,
        visibleWindows: List<VisibleWindow>,
        eventPackageName: String? = null,
        isWindowStateChanged: Boolean = false
    ): BlockDecision {
        if (!snapshot.isLocked || snapshot.remainingMs <= 0L) {
            return BlockDecision.Allow
        }

        for (window in visibleWindows) {
            val lockedLabel = StudyLockConfig.LOCKED_PACKAGE_LABELS[window.packageName]
            if (lockedLabel != null) {
                return BlockDecision.Block(
                    packageName = window.packageName,
                    appDisplayName = lockedLabel,
                    isTamperProtection = false
                )
            }
        }

        if (eventPackageName != null) {
            val eventLabel = StudyLockConfig.LOCKED_PACKAGE_LABELS[eventPackageName]
            if (eventLabel != null && (isWindowStateChanged || visibleWindows.isEmpty())) {
                return BlockDecision.Block(
                    packageName = eventPackageName,
                    appDisplayName = eventLabel,
                    isTamperProtection = false
                )
            }
        }

        if (snapshot.tamperGuardEnabled) {
            for (window in visibleWindows) {
                if (window.packageName == StudyLockConfig.SETTINGS_PACKAGE &&
                    isSensitiveStudyLockSettingsPage(window.visibleTextTokens)
                ) {
                    return BlockDecision.Block(
                        packageName = StudyLockConfig.SETTINGS_PACKAGE,
                        appDisplayName = "Study Lock Settings",
                        isTamperProtection = true
                    )
                }
            }
        }

        return BlockDecision.Allow
    }

    private fun isSensitiveStudyLockSettingsPage(tokens: List<String>): Boolean {
        if (tokens.isEmpty()) return false
        val normalized = tokens.map { it.lowercase() }
        val mentionsStudyLock = normalized.any {
            it.contains("study lock") || it.contains(StudyLockConfig.SELF_PACKAGE)
        }
        if (!mentionsStudyLock) return false

        val hasControlAction = normalized.any { token ->
            token == "force stop" ||
                token == "uninstall" ||
                token.contains("use study lock") ||
                token.contains("deactivate") ||
                token.contains("turn off")
        }
        return hasControlAction
    }
}
