package com.studylock.app.core

class StudyLockEngine(
    private val storage: LockStorage,
    private val clock: ClockProvider
) {
    @Synchronized
    fun startStudyMode(
        durationMinutes: Int = StudyLockConfig.DEFAULT_DURATION_MINUTES,
        tamperGuardEnabled: Boolean = true
    ): StudyLockSnapshot {
        val existing = getSnapshot()
        if (existing.isLocked) {
            return existing
        }

        val clampedMinutes = durationMinutes.coerceIn(
            StudyLockConfig.MIN_DURATION_MINUTES,
            StudyLockConfig.MAX_DURATION_MINUTES
        )
        val durationMs = clampedMinutes * 60_000L
        val nowWall = clock.currentWallTimeMs()
        val nowElapsed = clock.elapsedRealtimeMs()
        val bootCount = clock.bootCount()

        val record = PersistedLockRecord(
            isLocked = true,
            durationMs = durationMs,
            lockStartWallMs = nowWall,
            lockEndWallMs = nowWall + durationMs,
            lockEndElapsedMs = nowElapsed + durationMs,
            savedBootCount = bootCount,
            tamperGuardEnabled = tamperGuardEnabled
        )
        storage.save(record)

        return StudyLockSnapshot(
            isLocked = true,
            remainingMs = durationMs,
            totalDurationMs = durationMs,
            lockStartWallMs = record.lockStartWallMs,
            lockEndWallMs = record.lockEndWallMs,
            tamperGuardEnabled = tamperGuardEnabled
        )
    }

    @Synchronized
    fun getSnapshot(): StudyLockSnapshot {
        val record = storage.load() ?: return StudyLockSnapshot.INACTIVE
        if (!record.isLocked || record.durationMs <= 0L) {
            storage.clearExpired()
            return StudyLockSnapshot.INACTIVE
        }

        val currentBoot = clock.bootCount()
        val nowElapsed = clock.elapsedRealtimeMs()
        val nowWall = clock.currentWallTimeMs()

        val remainingMs: Long = if (currentBoot == record.savedBootCount) {
            (record.lockEndElapsedMs - nowElapsed).coerceIn(0L, record.durationMs)
        } else {
            val wallRemaining = (record.lockEndWallMs - nowWall).coerceIn(0L, record.durationMs)
            if (wallRemaining > 0L) {
                storage.save(
                    record.copy(
                        lockEndElapsedMs = nowElapsed + wallRemaining,
                        savedBootCount = currentBoot
                    )
                )
            }
            wallRemaining
        }

        if (remainingMs <= 0L) {
            storage.clearExpired()
            return StudyLockSnapshot.INACTIVE
        }

        return StudyLockSnapshot(
            isLocked = true,
            remainingMs = remainingMs,
            totalDurationMs = record.durationMs,
            lockStartWallMs = record.lockStartWallMs,
            lockEndWallMs = record.lockEndWallMs,
            tamperGuardEnabled = record.tamperGuardEnabled
        )
    }

    companion object {
        fun formatRemainingTime(remainingMs: Long): String {
            if (remainingMs <= 0L) return "00:00:00"
            val totalSeconds = (remainingMs + 999L) / 1000L
            val hours = totalSeconds / 3600L
            val minutes = (totalSeconds % 3600L) / 60L
            val seconds = totalSeconds % 60L
            return "%02d:%02d:%02d".format(hours, minutes, seconds)
        }

        fun formatDurationLabel(minutes: Int): String {
            val hrs = minutes / 60
            val mins = minutes % 60
            return when {
                hrs > 0 && mins > 0 -> "${hrs}h ${mins}m"
                hrs > 0 -> if (hrs == 1) "1 Hour" else "$hrs Hours"
                else -> "$mins Min"
            }
        }
    }
}
