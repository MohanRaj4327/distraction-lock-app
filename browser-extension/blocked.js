import { evaluateLockState, formatRemainingTime } from "./shared/lockEngine.js";

const params = new URLSearchParams(window.location.search);
const appName = params.get("app") || "This Site";

const blockedTitle = document.getElementById("blockedTitle");
const blockedCountdown = document.getElementById("blockedCountdown");
const unlockAtText = document.getElementById("unlockAtText");
const closeTabBtn = document.getElementById("closeTabBtn");

blockedTitle.textContent = `${appName} is Locked`;

let activeRecord = null;

function formatClockTime(epochMs) {
  return new Date(epochMs).toLocaleTimeString([], { hour: "2-digit", minute: "2-digit" });
}

function renderTick() {
  if (!activeRecord) return;
  const snapshot = evaluateLockState(activeRecord, Date.now());
  if (!snapshot.isLocked) {
    blockedTitle.textContent = "Study Mode Complete";
    blockedCountdown.textContent = "00:00:00";
    unlockAtText.textContent = "Instagram & YouTube are now unlocked.";
    return;
  }

  blockedCountdown.textContent = formatRemainingTime(snapshot.remainingMs);
  unlockAtText.textContent = `Unlocks at ${formatClockTime(snapshot.lockEndWallMs)}`;
}

chrome.runtime.sendMessage({ type: "GET_SNAPSHOT" }, (resp) => {
  const snapshot = resp?.snapshot;
  if (snapshot && snapshot.isLocked) {
    activeRecord = {
      isLocked: true,
      durationMs: snapshot.totalDurationMs,
      lockStartWallMs: snapshot.lockStartWallMs,
      lockEndWallMs: snapshot.lockEndWallMs
    };
    renderTick();
    setInterval(renderTick, 250);
  } else {
    blockedTitle.textContent = "Study Mode Complete";
    blockedCountdown.textContent = "00:00:00";
    unlockAtText.textContent = "You can now open Instagram or YouTube.";
  }
});

closeTabBtn.addEventListener("click", () => {
  chrome.tabs.getCurrent((tab) => {
    if (tab && tab.id) {
      chrome.tabs.remove(tab.id);
    } else {
      window.location.href = "about:blank";
    }
  });
});
