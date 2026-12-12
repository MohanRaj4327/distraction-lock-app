import {
  DEFAULT_DURATION_MINUTES,
  MAX_DURATION_MINUTES,
  MIN_DURATION_MINUTES,
  clampDurationMinutes,
  evaluateLockState,
  formatDurationLabel,
  formatRemainingTime
} from "./shared/lockEngine.js";

const CIRCUMFERENCE = 2 * Math.PI * 74;

const statusPill = document.getElementById("statusPill");
const setupCard = document.getElementById("setupCard");
const activeCard = document.getElementById("activeCard");
const durationDisplay = document.getElementById("durationDisplay");
const unlockPreview = document.getElementById("unlockPreview");
const startBtn = document.getElementById("startBtn");
const confirmBox = document.getElementById("confirmBox");
const confirmText = document.getElementById("confirmText");
const cancelConfirmBtn = document.getElementById("cancelConfirmBtn");
const confirmLockBtn = document.getElementById("confirmLockBtn");
const countdownDisplay = document.getElementById("countdownDisplay");
const progressCircle = document.getElementById("progressCircle");
const detailDuration = document.getElementById("detailDuration");
const detailStart = document.getElementById("detailStart");
const detailEnd = document.getElementById("detailEnd");
const igStatus = document.getElementById("igStatus");
const ytStatus = document.getElementById("ytStatus");
const presetButtons = Array.from(document.querySelectorAll(".preset-btn"));

let selectedMinutes = DEFAULT_DURATION_MINUTES;
let currentSnapshot = null;
let tickInterval = null;

function formatClockTime(epochMs) {
  return new Date(epochMs).toLocaleTimeString([], { hour: "2-digit", minute: "2-digit" });
}

function updateSetupUI() {
  const label = formatDurationLabel(selectedMinutes);
  durationDisplay.textContent = label;
  unlockPreview.textContent = `Will stay locked until ${formatClockTime(Date.now() + selectedMinutes * 60_000)}`;
  startBtn.textContent = `Turn On Study Mode (${label})`;

  presetButtons.forEach((btn) => {
    const mins = Number(btn.dataset.minutes);
    btn.classList.toggle("active", mins === selectedMinutes);
  });
}

function setSelectedMinutes(mins) {
  selectedMinutes = clampDurationMinutes(
    Math.min(MAX_DURATION_MINUTES, Math.max(MIN_DURATION_MINUTES, mins))
  );
  confirmBox.classList.add("hidden");
  updateSetupUI();
}

function renderSnapshot(snapshot) {
  currentSnapshot = snapshot;

  if (snapshot && snapshot.isLocked) {
    statusPill.textContent = "LOCKED";
    statusPill.className = "pill pill-locked";
    setupCard.classList.add("hidden");
    activeCard.classList.remove("hidden");

    const totalMinutes = Math.round(snapshot.totalDurationMs / 60_000);
    countdownDisplay.textContent = formatRemainingTime(snapshot.remainingMs);
    progressCircle.style.strokeDashoffset = String(CIRCUMFERENCE * (1 - snapshot.progressFraction));
    detailDuration.textContent = formatDurationLabel(totalMinutes);
    detailStart.textContent = formatClockTime(snapshot.lockStartWallMs);
    detailEnd.textContent = formatClockTime(snapshot.lockEndWallMs);

    igStatus.textContent = "LOCKED";
    igStatus.classList.add("locked");
    ytStatus.textContent = "LOCKED";
    ytStatus.classList.add("locked");

    startLiveTicker();
  } else {
    statusPill.textContent = "READY";
    statusPill.className = "pill pill-ready";
    activeCard.classList.add("hidden");
    setupCard.classList.remove("hidden");

    igStatus.textContent = "READY";
    igStatus.classList.remove("locked");
    ytStatus.textContent = "READY";
    ytStatus.classList.remove("locked");

    stopLiveTicker();
    updateSetupUI();
  }
}

function startLiveTicker() {
  if (tickInterval) return;
  tickInterval = setInterval(() => {
    if (!currentSnapshot || !currentSnapshot.isLocked) {
      stopLiveTicker();
      return;
    }
    const updated = evaluateLockState(
      {
        isLocked: true,
        durationMs: currentSnapshot.totalDurationMs,
        lockStartWallMs: currentSnapshot.lockStartWallMs,
        lockEndWallMs: currentSnapshot.lockEndWallMs
      },
      Date.now()
    );
    if (!updated.isLocked) {
      chrome.runtime.sendMessage({ type: "GET_SNAPSHOT" }, (resp) => {
        renderSnapshot(resp?.snapshot || updated);
      });
    } else {
      renderSnapshot(updated);
    }
  }, 250);
}

function stopLiveTicker() {
  if (tickInterval) {
    clearInterval(tickInterval);
    tickInterval = null;
  }
}

document.getElementById("stepMinus5").addEventListener("click", () => setSelectedMinutes(selectedMinutes - 5));
document.getElementById("stepMinus1").addEventListener("click", () => setSelectedMinutes(selectedMinutes - 1));
document.getElementById("stepPlus1").addEventListener("click", () => setSelectedMinutes(selectedMinutes + 1));
document.getElementById("stepPlus5").addEventListener("click", () => setSelectedMinutes(selectedMinutes + 5));

presetButtons.forEach((btn) => {
  btn.addEventListener("click", () => setSelectedMinutes(Number(btn.dataset.minutes)));
});

startBtn.addEventListener("click", () => {
  const label = formatDurationLabel(selectedMinutes);
  const endStr = formatClockTime(Date.now() + selectedMinutes * 60_000);
  confirmText.textContent = `Lock Instagram & YouTube until ${endStr} (${label})? Once locked, you CANNOT unlock early.`;
  confirmBox.classList.remove("hidden");
});

cancelConfirmBtn.addEventListener("click", () => {
  confirmBox.classList.add("hidden");
});

confirmLockBtn.addEventListener("click", () => {
  confirmBox.classList.add("hidden");
  chrome.runtime.sendMessage(
    { type: "START_STUDY_MODE", durationMinutes: selectedMinutes },
    (resp) => {
      if (resp?.snapshot) {
        renderSnapshot(resp.snapshot);
      }
    }
  );
});

chrome.runtime.sendMessage({ type: "GET_SNAPSHOT" }, (resp) => {
  renderSnapshot(resp?.snapshot || null);
});
