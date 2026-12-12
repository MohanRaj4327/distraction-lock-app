package com.studylock.app.data

import android.content.Context
import android.content.SharedPreferences
import com.studylock.app.core.LockStorage
import com.studylock.app.core.PersistedLockRecord

class SharedPrefsLockStorage(context: Context) : LockStorage {
    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    override fun load(): PersistedLockRecord? {
        if (!prefs.getBoolean(KEY_IS_LOCKED, false)) {
            return null
        }
        return PersistedLockRecord(
            isLocked = true,
            durationMs = prefs.getLong(KEY_DURATION_MS, 0L),
            lockStartWallMs = prefs.getLong(KEY_START_WALL_MS, 0L),
            lockEndWallMs = prefs.getLong(KEY_END_WALL_MS, 0L),
            lockEndElapsedMs = prefs.getLong(KEY_END_ELAPSED_MS, 0L),
            savedBootCount = prefs.getInt(KEY_BOOT_COUNT, 0),
            tamperGuardEnabled = prefs.getBoolean(KEY_TAMPER_GUARD, true)
        )
    }

    override fun save(record: PersistedLockRecord) {
        prefs.edit()
            .putBoolean(KEY_IS_LOCKED, record.isLocked)
            .putLong(KEY_DURATION_MS, record.durationMs)
            .putLong(KEY_START_WALL_MS, record.lockStartWallMs)
            .putLong(KEY_END_WALL_MS, record.lockEndWallMs)
            .putLong(KEY_END_ELAPSED_MS, record.lockEndElapsedMs)
            .putInt(KEY_BOOT_COUNT, record.savedBootCount)
            .putBoolean(KEY_TAMPER_GUARD, record.tamperGuardEnabled)
            .commit()
    }

    override fun clearExpired() {
        prefs.edit()
            .putBoolean(KEY_IS_LOCKED, false)
            .remove(KEY_DURATION_MS)
            .remove(KEY_START_WALL_MS)
            .remove(KEY_END_WALL_MS)
            .remove(KEY_END_ELAPSED_MS)
            .remove(KEY_BOOT_COUNT)
            .commit()
    }

    companion object {
        private const val PREFS_NAME = "study_lock_prefs"
        private const val KEY_IS_LOCKED = "is_locked"
        private const val KEY_DURATION_MS = "duration_ms"
        private const val KEY_START_WALL_MS = "start_wall_ms"
        private const val KEY_END_WALL_MS = "end_wall_ms"
        private const val KEY_END_ELAPSED_MS = "end_elapsed_ms"
        private const val KEY_BOOT_COUNT = "boot_count"
        private const val KEY_TAMPER_GUARD = "tamper_guard"
    }
}
