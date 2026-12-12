# Study Lock — Browser Extension (Chrome / Edge / Brave)

Manifest V3 extension that locks **instagram.com**, **youtube.com**, and **youtu.be** during Study Mode for **1 hour** (default) or custom duration with a live countdown and no early unlock.

## Installation (Load Unpacked)
1. Go to `chrome://extensions` or `edge://extensions`.
2. Turn on **Developer mode**.
3. Click **Load unpacked** and choose this `browser-extension/` folder.
4. Pin the **Study Lock** extension icon to your browser toolbar.

## How Blocking Works
- **`chrome.declarativeNetRequest`**: Immediately intercepts and redirects `main_frame` navigations to `instagram.com`, `youtube.com`, and `youtu.be` to `blocked.html` before the page loads — even if the service worker is idle or the browser restarts.
- **`chrome.tabs` listeners**: Redirects already-open Instagram/YouTube tabs the moment Study Mode starts, and catches SPA navigation changes.
- **`chrome.alarms` + `chrome.storage.local`**: Persists lock end time across browser restarts and updates the toolbar countdown badge automatically.

## Unit Tests
```bash
node --test tests/*.test.js
```
