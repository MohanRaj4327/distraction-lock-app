# Study Lock — Android App

Kotlin + Jetpack Compose Android app that locks **Instagram** and **YouTube** for **1 hour** (default) or custom timing with zero early unlock.

## Key Components
- `core/StudyLockEngine.kt`: Tamper-resistant monotonic timer (`elapsedRealtime` + `bootCount` + `SharedPreferences`) that cannot be overwritten or bypassed by changing the system clock.
- `core/ForegroundBlockEvaluator.kt`: Stateless foreground evaluator ensuring re-opening Instagram/YouTube from Home, Recents, or split-screen/PiP is always blocked with no stale-package bug.
- `service/AppBlockAccessibilityService.kt`: Instant `TYPE_ACCESSIBILITY_OVERLAY` blocker + `GLOBAL_ACTION_HOME` redirect + 350ms active-screen watchdog.
- `service/StudyLockForegroundService.kt`: Live countdown notification and automatic completion notification when the timer finishes.
- `service/BootCompletedReceiver.kt`: Restores active locks automatically after a device reboot.

## Build & Test
```bash
./gradlew testDebugUnitTest assembleDebug
```
