package com.studylock.app.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ForegroundBlockEvaluatorTest {

    private val evaluator = ForegroundBlockEvaluator()

    private fun activeSnapshot(tamperGuard: Boolean = true) = StudyLockSnapshot(
        isLocked = true,
        remainingMs = 3_000_000L,
        totalDurationMs = 3_600_000L,
        lockStartWallMs = 1000L,
        lockEndWallMs = 3_601_000L,
        tamperGuardEnabled = tamperGuard
    )

    @Test
    fun `allows Instagram and YouTube when Study Mode is inactive`() {
        val decisionIg = evaluator.evaluate(
            snapshot = StudyLockSnapshot.INACTIVE,
            visibleWindows = listOf(VisibleWindow(StudyLockConfig.INSTAGRAM_PACKAGE))
        )
        val decisionYt = evaluator.evaluate(
            snapshot = StudyLockSnapshot.INACTIVE,
            visibleWindows = listOf(VisibleWindow(StudyLockConfig.YOUTUBE_PACKAGE))
        )

        assertEquals(BlockDecision.Allow, decisionIg)
        assertEquals(BlockDecision.Allow, decisionYt)
    }

    @Test
    fun `blocks Instagram, Instagram Lite, and YouTube when Study Mode is active`() {
        val snapshot = activeSnapshot()

        val ig = evaluator.evaluate(snapshot, listOf(VisibleWindow(StudyLockConfig.INSTAGRAM_PACKAGE)))
        val igLite = evaluator.evaluate(snapshot, listOf(VisibleWindow(StudyLockConfig.INSTAGRAM_LITE_PACKAGE)))
        val yt = evaluator.evaluate(snapshot, listOf(VisibleWindow(StudyLockConfig.YOUTUBE_PACKAGE)))

        assertEquals(BlockDecision.Block(StudyLockConfig.INSTAGRAM_PACKAGE, "Instagram"), ig)
        assertEquals(BlockDecision.Block(StudyLockConfig.INSTAGRAM_LITE_PACKAGE, "Instagram Lite"), igLite)
        assertEquals(BlockDecision.Block(StudyLockConfig.YOUTUBE_PACKAGE, "YouTube"), yt)
    }

    @Test
    fun `allows unrelated apps during Study Mode`() {
        val snapshot = activeSnapshot()
        val chrome = evaluator.evaluate(snapshot, listOf(VisibleWindow("com.android.chrome")))
        val launcher = evaluator.evaluate(snapshot, listOf(VisibleWindow("com.google.android.apps.nexuslauncher")))

        assertEquals(BlockDecision.Allow, chrome)
        assertEquals(BlockDecision.Allow, launcher)
    }

    @Test
    fun `always re-blocks Instagram after exiting and re-opening multiple times`() {
        val snapshot = activeSnapshot()

        // Open 1
        val open1 = evaluator.evaluate(
            snapshot,
            listOf(VisibleWindow(StudyLockConfig.INSTAGRAM_PACKAGE)),
            eventPackageName = StudyLockConfig.INSTAGRAM_PACKAGE,
            isWindowStateChanged = true
        )
        assertTrue(open1 is BlockDecision.Block)

        // Exit to Home
        val home = evaluator.evaluate(
            snapshot,
            listOf(VisibleWindow("com.android.launcher3")),
            eventPackageName = "com.android.launcher3",
            isWindowStateChanged = true
        )
        assertEquals(BlockDecision.Allow, home)

        // Re-open 2 (even if windows still temporarily lists launcher while windowStateChanged fires for Instagram)
        val open2 = evaluator.evaluate(
            snapshot,
            listOf(VisibleWindow("com.android.launcher3")),
            eventPackageName = StudyLockConfig.INSTAGRAM_PACKAGE,
            isWindowStateChanged = true
        )
        assertEquals(BlockDecision.Block(StudyLockConfig.INSTAGRAM_PACKAGE, "Instagram"), open2)

        // Re-open 3 from Recents (watchdog sees Instagram in visibleWindows)
        val open3 = evaluator.evaluate(
            snapshot,
            listOf(VisibleWindow(StudyLockConfig.INSTAGRAM_PACKAGE)),
            eventPackageName = null,
            isWindowStateChanged = false
        )
        assertEquals(BlockDecision.Block(StudyLockConfig.INSTAGRAM_PACKAGE, "Instagram"), open3)
    }

    @Test
    fun `blocks YouTube even in split screen or PiP alongside another app`() {
        val snapshot = activeSnapshot()
        val decision = evaluator.evaluate(
            snapshot,
            visibleWindows = listOf(
                VisibleWindow("com.google.android.apps.docs"),
                VisibleWindow(StudyLockConfig.YOUTUBE_PACKAGE)
            )
        )

        assertEquals(BlockDecision.Block(StudyLockConfig.YOUTUBE_PACKAGE, "YouTube"), decision)
    }

    @Test
    fun `tamper guard blocks Study Lock settings page but allows normal Wi-Fi settings`() {
        val snapshot = activeSnapshot(tamperGuard = true)

        val wifiSettings = evaluator.evaluate(
            snapshot,
            listOf(VisibleWindow(StudyLockConfig.SETTINGS_PACKAGE, listOf("Network & internet", "Wi-Fi")))
        )
        assertEquals(BlockDecision.Allow, wifiSettings)

        val appInfoSettings = evaluator.evaluate(
            snapshot,
            listOf(VisibleWindow(StudyLockConfig.SETTINGS_PACKAGE, listOf("App info", "Study Lock", "Force stop", "Uninstall")))
        )
        assertTrue(appInfoSettings is BlockDecision.Block)
        assertTrue((appInfoSettings as BlockDecision.Block).isTamperProtection)

        val accessibilitySettings = evaluator.evaluate(
            snapshot,
            listOf(VisibleWindow(StudyLockConfig.SETTINGS_PACKAGE, listOf("Study Lock", "Use Study Lock")))
        )
        assertTrue(accessibilitySettings is BlockDecision.Block)
        assertTrue((accessibilitySettings as BlockDecision.Block).isTamperProtection)
    }

    @Test
    fun `tamper guard off allows Settings pages`() {
        val snapshot = activeSnapshot(tamperGuard = false)
        val appInfoSettings = evaluator.evaluate(
            snapshot,
            listOf(VisibleWindow(StudyLockConfig.SETTINGS_PACKAGE, listOf("App info", "Study Lock", "Force stop")))
        )
        assertFalse(appInfoSettings is BlockDecision.Block)
    }
}
