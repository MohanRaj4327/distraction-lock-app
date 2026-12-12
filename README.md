# Study Lock — Distraction Lock App & Browser Extension

A focused, single-purpose **Study Mode** distraction blocker for both **Android phones** and **Laptop browsers (Chrome / Edge / Brave)** that locks **Instagram** and **YouTube** for **1 hour** (or custom timing) with a live countdown and **no early unlock**.

---

## Why Study Lock?

Many simple app lockers fail when you exit a blocked app and immediately re-open it from Recents or the Home screen because of stale package caching, polling lag, or Android background activity launch restrictions. **Study Lock** solves this on both platforms:

- **Android App ([`android-app/`](./android-app/))**: Uses an instant `AccessibilityService` (`TYPE_WINDOW_STATE_CHANGED` + live `windows` / `rootInActiveWindow` inspection + 350ms active-screen watchdog) combined with a `TYPE_ACCESSIBILITY_OVERLAY` blocker and `GLOBAL_ACTION_HOME` kick, plus a clock-tamper-resistant monotonic timer (`elapsedRealtime()` + `bootCount`) and foreground countdown service.
- **Laptop Browser Extension ([`browser-extension/`](./browser-extension/))**: Manifest V3 extension combining native `chrome.declarativeNetRequest` redirect rules, `chrome.tabs` navigation/SPA enforcement, `chrome.alarms` persistence, toolbar countdown badge, and a live blocked-tab countdown screen.

---

## Features

- **Targets Locked**: Instagram (`com.instagram.android`, `com.instagram.lite`, `instagram.com`) & YouTube (`com.google.android.youtube`, `youtube.com`, `youtu.be`).
- **1-Hour Default + Custom Timing**: Defaults to **1 Hour (60 min)** with quick presets (`15m`, `30m`, `1 Hr`, `2 Hr`) and `-5m / -1m / +1m / +5m` adjustments before locking.
- **Live Timing Visibility**: View exact remaining countdown (`HH:MM:SS`), start time, unlock time, progress ring, and persistent notification (Android) / toolbar badge (Desktop).
- **Strict No-Unlock Guarantee**: Once Study Mode is started, there is no cancel or unlock button anywhere in the UI until the timer reaches `00:00:00`.

---

## Project Structure

```text
distraction-lock-app/
├── android-app/              # Kotlin + Jetpack Compose Android app
│   ├── app/src/main/         # Core timer engine, AccessibilityService, ForegroundService, Compose UI
│   ├── app/src/test/         # JVM unit tests (JUnit4)
│   └── app/src/androidTest/  # Android instrumentation tests
└── browser-extension/        # Manifest V3 Chrome / Edge / Brave extension
    ├── shared/lockEngine.js  # Pure timer, URL matching, and DNR rule logic
    ├── background.js         # Service worker enforcing DNR rules, tabs, alarms & badge
    ├── popup.html / popup.js # Extension popup UI
    ├── blocked.html / .js    # Full-page blocked screen with live countdown
    └── tests/                # Node.js unit tests (node --test)
```

---

## Quick Start

### 1. Android App (Mobile)
1. Open [`android-app/`](./android-app/) in Android Studio (or build via Gradle: `./gradlew assembleDebug`).
2. Install the APK on your phone.
3. Open **Study Lock** -> tap **Enable** under *App Lock Service (Required)* -> enable **Accessibility -> Study Lock**.
   - *Android 13+ sideloaded APK note*: If grayed out as a "Restricted setting", tap **Open App Info** -> 3-dot menu (top-right) -> **Allow restricted settings**, then enable Accessibility.
4. Allow **Notifications** and **Unrestricted Battery**, pick your duration (default **1 Hour**), and tap **Turn On Study Mode**.

### 2. Browser Extension (Laptop — Chrome / Edge / Brave)
1. Open `chrome://extensions` (or `edge://extensions`).
2. Enable **Developer mode** (top-right toggle).
3. Click **Load unpacked** and select the [`browser-extension/`](./browser-extension/) folder.
4. Pin **Study Lock** to your toolbar, choose **1 Hour** (or custom timing), and click **Turn On Study Mode**.

---

## Running Tests

### Android Unit Tests
```bash
cd android-app
./gradlew testDebugUnitTest
```

### Android Instrumentation Tests (Emulator / Device)
```bash
cd android-app
./gradlew connectedDebugAndroidTest
```

### Browser Extension Unit Tests
```bash
cd browser-extension
node --test tests/*.test.js
```
