package com.studylock.app

import android.content.Context
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.studylock.app.core.StudyLockEngine
import com.studylock.app.data.SharedPrefsLockStorage
import com.studylock.app.data.SystemClockProvider
import com.studylock.app.ui.MainActivity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class StudyLockIntegrationTest {

    @Test
    fun sharedPrefsStoragePersistsActiveStudyLockAcrossEngineInstances() {
        val context: Context = InstrumentationRegistry.getInstrumentation().targetContext
        val prefs = context.getSharedPreferences("study_lock_prefs", Context.MODE_PRIVATE)
        prefs.edit().clear().commit()

        val clock = SystemClockProvider(context)
        val engine1 = StudyLockEngine(SharedPrefsLockStorage(context), clock)
        val started = engine1.startStudyMode(durationMinutes = 60, tamperGuardEnabled = true)

        assertTrue(started.isLocked)
        assertEquals(3_600_000L, started.totalDurationMs)

        // Simulate app process restart reading from SharedPreferences
        val engine2 = StudyLockEngine(SharedPrefsLockStorage(context), clock)
        val reloaded = engine2.getSnapshot()

        assertTrue(reloaded.isLocked)
        assertEquals(3_600_000L, reloaded.totalDurationMs)
        assertTrue(reloaded.remainingMs in 3_590_000L..3_600_000L)

        // Clean up test prefs after verification
        prefs.edit().clear().commit()
    }

    @Test
    fun mainActivityLaunchesCleanly() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.onActivity { activity ->
                assertEquals("com.studylock.app", activity.packageName)
            }
        }
    }
}
