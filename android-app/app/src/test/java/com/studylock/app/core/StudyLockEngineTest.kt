package com.studylock.app.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class StudyLockEngineTest {

    private class FakeClock(
        var elapsedMs: Long = 10_000L,
        var wallMs: Long = 1_700_000_000_000L,
        var boots: Int = 1
    ) : ClockProvider {
        override fun elapsedRealtimeMs(): Long = elapsedMs
        override fun currentWallTimeMs(): Long = wallMs
        override fun bootCount(): Int = boots
    }

    private class InMemoryLockStorage : LockStorage {
        var record: PersistedLockRecord? = null

        override fun load(): PersistedLockRecord? = record

        override fun save(record: PersistedLockRecord) {
            this.record = record
        }

        override fun clearExpired() {
            record = null
        }
    }

    @Test
    fun `startStudyMode defaults to 60 minutes and locks immediately`() {
        val clock = FakeClock()
        val storage = InMemoryLockStorage()
        val engine = StudyLockEngine(storage, clock)

        val snapshot = engine.startStudyMode()

        assertTrue(snapshot.isLocked)
        assertEquals(3_600_000L, snapshot.totalDurationMs)
        assertEquals(3_600_000L, snapshot.remainingMs)
        assertEquals(1f, snapshot.progressFraction, 0.0001f)
    }

    @Test
    fun `cannot shorten or overwrite an active study lock`() {
        val clock = FakeClock()
        val storage = InMemoryLockStorage()
        val engine = StudyLockEngine(storage, clock)

        val first = engine.startStudyMode(durationMinutes = 60)
        clock.elapsedMs += 60_000L // 1 minute passed

        val attemptedOverwrite = engine.startStudyMode(durationMinutes = 1)

        assertTrue(attemptedOverwrite.isLocked)
        assertEquals(first.totalDurationMs, attemptedOverwrite.totalDurationMs)
        assertEquals(59 * 60_000L, attemptedOverwrite.remainingMs)
    }

    @Test
    fun `changing system wall clock forward cannot unlock early`() {
        val clock = FakeClock()
        val storage = InMemoryLockStorage()
        val engine = StudyLockEngine(storage, clock)

        engine.startStudyMode(durationMinutes = 60)

        // User advances device date/time by 3 hours, while only 5 real minutes elapsed
        clock.wallMs += 3 * 3_600_000L
        clock.elapsedMs += 5 * 60_000L

        val snapshot = engine.getSnapshot()

        assertTrue(snapshot.isLocked)
        assertEquals(55 * 60_000L, snapshot.remainingMs)
    }

    @Test
    fun `changing system wall clock backward does not extend duration`() {
        val clock = FakeClock()
        val storage = InMemoryLockStorage()
        val engine = StudyLockEngine(storage, clock)

        engine.startStudyMode(durationMinutes = 60)

        clock.wallMs -= 2 * 3_600_000L
        clock.elapsedMs += 20 * 60_000L

        val snapshot = engine.getSnapshot()

        assertTrue(snapshot.isLocked)
        assertEquals(40 * 60_000L, snapshot.remainingMs)
    }

    @Test
    fun `lock automatically unlocks and clears storage when elapsed time expires`() {
        val clock = FakeClock()
        val storage = InMemoryLockStorage()
        val engine = StudyLockEngine(storage, clock)

        engine.startStudyMode(durationMinutes = 60)
        clock.elapsedMs += 60 * 60_000L

        val snapshot = engine.getSnapshot()

        assertFalse(snapshot.isLocked)
        assertEquals(0L, snapshot.remainingMs)
        assertNull(storage.record)
    }

    @Test
    fun `survives device reboot and re-anchors monotonic timer`() {
        val clock = FakeClock()
        val storage = InMemoryLockStorage()
        val engine = StudyLockEngine(storage, clock)

        engine.startStudyMode(durationMinutes = 60)

        // Reboot occurred after 25 minutes; elapsedRealtime reset to 5_000L
        clock.boots = 2
        clock.elapsedMs = 5_000L
        clock.wallMs += 25 * 60_000L

        val afterBoot = engine.getSnapshot()
        assertTrue(afterBoot.isLocked)
        assertEquals(35 * 60_000L, afterBoot.remainingMs)

        // Advance another 10 minutes on the new boot (tamper-resistant via elapsedRealtime)
        clock.elapsedMs += 10 * 60_000L
        clock.wallMs += 2 * 3_600_000L // even if wall clock changed after reboot
        val later = engine.getSnapshot()
        assertTrue(later.isLocked)
        assertEquals(25 * 60_000L, later.remainingMs)
    }

    @Test
    fun `clamps duration between 1 and 720 minutes`() {
        val clock = FakeClock()
        val storage = InMemoryLockStorage()
        val engine = StudyLockEngine(storage, clock)

        val tooSmall = engine.startStudyMode(durationMinutes = 0)
        assertEquals(60_000L, tooSmall.totalDurationMs)

        clock.elapsedMs += 60_000L
        val tooLarge = engine.startStudyMode(durationMinutes = 9999)
        assertEquals(720 * 60_000L, tooLarge.totalDurationMs)
    }

    @Test
    fun `formatRemainingTime and formatDurationLabel produce accurate strings`() {
        assertEquals("01:00:00", StudyLockEngine.formatRemainingTime(3_600_000L))
        assertEquals("00:59:59", StudyLockEngine.formatRemainingTime(3_599_000L))
        assertEquals("00:00:01", StudyLockEngine.formatRemainingTime(1L))
        assertEquals("00:00:00", StudyLockEngine.formatRemainingTime(0L))

        assertEquals("1 Hour", StudyLockEngine.formatDurationLabel(60))
        assertEquals("2 Hours", StudyLockEngine.formatDurationLabel(120))
        assertEquals("15 Min", StudyLockEngine.formatDurationLabel(15))
        assertEquals("1h 30m", StudyLockEngine.formatDurationLabel(90))
    }
}
