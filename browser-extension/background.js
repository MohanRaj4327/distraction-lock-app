import {
  LOCKED_DOMAINS,
  buildDeclarativeRules,
  evaluateLockState,
  formatBadgeText,
  matchLockedUrl,
  startStudyLock
} from "./shared/lockEngine.js";

const STORAGE_KEY = "studyLockState";
const ALARM_END = "study-lock-end";
const ALARM_TICK = "study-lock-tick";

async function loadRawState() {
  const result = await chrome.storage.local.get(STORAGE_KEY);
  return result[STORAGE_KEY] || null;
}

async function clearStoredState() {
  await chrome.storage.local.remove(STORAGE_KEY);
}

function getBlockedUrl(appName) {
  const base = chrome.runtime.getURL("blocked.html");
  return appName ? `${base}?app=${encodeURIComponent(appName)}` : base;
}

async function applyDeclarativeRules(enable) {
  const ruleIdsToRemove = LOCKED_DOMAINS.map((d) => d.ruleId);
  if (enable) {
    const addRules = buildDeclarativeRules(chrome.runtime.getURL("blocked.html"));
    await chrome.declarativeNetRequest.updateDynamicRules({
      removeRuleIds: ruleIdsToRemove,
      addRules
    });
  } else {
    await chrome.declarativeNetRequest.updateDynamicRules({
      removeRuleIds: ruleIdsToRemove
    });
  }
}

async function redirectOpenLockedTabs() {
  const tabs = await chrome.tabs.query({});
  for (const tab of tabs) {
    if (!tab.id || !tab.url) continue;
    const match = matchLockedUrl(tab.url);
    if (match.blocked) {
      await chrome.tabs.update(tab.id, { url: getBlockedUrl(match.appName) }).catch(() => {});
    }
  }
}

async function updateBadge(snapshot) {
  if (!snapshot.isLocked) {
    await chrome.action.setBadgeText({ text: "" });
    return;
  }
  await chrome.action.setBadgeBackgroundColor({ color: "#F59E0B" });
  await chrome.action.setBadgeText({ text: formatBadgeText(snapshot.remainingMs) });
}

async function scheduleAlarms(snapshot) {
  await chrome.alarms.clear(ALARM_END);
  await chrome.alarms.clear(ALARM_TICK);

  if (snapshot.isLocked) {
    chrome.alarms.create(ALARM_END, { when: snapshot.lockEndWallMs });
    chrome.alarms.create(ALARM_TICK, { periodInMinutes: 1 });
  }
}

async function syncLockEnforcement() {
  const raw = await loadRawState();
  const snapshot = evaluateLockState(raw, Date.now());

  if (!snapshot.isLocked) {
    if (snapshot.expired) {
      await clearStoredState();
    }
    await applyDeclarativeRules(false);
    await scheduleAlarms(snapshot);
    await updateBadge(snapshot);
    return snapshot;
  }

  await applyDeclarativeRules(true);
  await updateBadge(snapshot);
  await redirectOpenLockedTabs();
  return snapshot;
}

chrome.runtime.onInstalled.addListener(() => {
  syncLockEnforcement();
});

chrome.runtime.onStartup.addListener(() => {
  syncLockEnforcement();
});

chrome.alarms.onAlarm.addListener((alarm) => {
  if (alarm.name === ALARM_END || alarm.name === ALARM_TICK) {
    syncLockEnforcement();
  }
});

chrome.tabs.onUpdated.addListener(async (tabId, changeInfo, tab) => {
  const candidateUrl = changeInfo.url || tab.url;
  if (!candidateUrl) return;

  const match = matchLockedUrl(candidateUrl);
  if (!match.blocked) return;

  const raw = await loadRawState();
  const snapshot = evaluateLockState(raw, Date.now());
  if (!snapshot.isLocked) {
    if (snapshot.expired) await syncLockEnforcement();
    return;
  }

  await chrome.tabs.update(tabId, { url: getBlockedUrl(match.appName) }).catch(() => {});
});

chrome.tabs.onActivated.addListener(async ({ tabId }) => {
  const tab = await chrome.tabs.get(tabId).catch(() => null);
  if (!tab?.url) return;

  const match = matchLockedUrl(tab.url);
  if (!match.blocked) return;

  const raw = await loadRawState();
  const snapshot = evaluateLockState(raw, Date.now());
  if (!snapshot.isLocked) {
    if (snapshot.expired) await syncLockEnforcement();
    return;
  }

  await chrome.tabs.update(tabId, { url: getBlockedUrl(match.appName) }).catch(() => {});
});

chrome.runtime.onMessage.addListener((message, _sender, sendResponse) => {
  if (message?.type === "START_STUDY_MODE") {
    (async () => {
      const existing = await loadRawState();
      const result = startStudyLock(existing, message.durationMinutes, Date.now());
      if (!result.alreadyLocked) {
        await chrome.storage.local.set({ [STORAGE_KEY]: result.record });
      }
      await applyDeclarativeRules(true);
      await scheduleAlarms(result.snapshot);
      await updateBadge(result.snapshot);
      await redirectOpenLockedTabs();
      sendResponse({ snapshot: result.snapshot });
    })();
    return true;
  }

  if (message?.type === "GET_SNAPSHOT") {
    (async () => {
      const snapshot = await syncLockEnforcement();
      sendResponse({ snapshot });
    })();
    return true;
  }

  return false;
});
