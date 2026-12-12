package com.studylock.app.core

data class StudyLockSnapshot(
    val isLocked: Boolean,
    val remainingMs: Long,
    val totalDurationMs: Long,
    val lockStartWallMs: Long,
    val lockEndWallMs: Long,
    val tamperGuardEnabled: Boolean
) {
    val progressFraction: Float
        get() {
            if (!isLocked || totalDurationMs <= 0L) return 0f
            return (remainingMs.toFloat() / totalDurationMs.toFloat()).coerceIn(0f, 1f)
        }

    val elapsedFraction: Float
        get() = (1f - progressFraction).coerceIn(0f, 1f)

    companion object {
        val INACTIVE = StudyLockSnapshot(
            isLocked = false,
            remainingMs = 0L,
            totalDurationMs = 0L,
            lockStartWallMs = 0L,
            lockEndWallMs = 0L,
            tamperGuardEnabled = false
        )
    }
}
