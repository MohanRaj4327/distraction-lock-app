package com.studylock.app.core

data class PersistedLockRecord(
    val isLocked: Boolean,
    val durationMs: Long,
    val lockStartWallMs: Long,
    val lockEndWallMs: Long,
    val lockEndElapsedMs: Long,
    val savedBootCount: Int,
    val tamperGuardEnabled: Boolean
)

interface LockStorage {
    fun load(): PersistedLockRecord?
    fun save(record: PersistedLockRecord)
    fun clearExpired()
}
