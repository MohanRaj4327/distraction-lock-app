export const DEFAULT_DURATION_MINUTES = 60;
export const MIN_DURATION_MINUTES = 1;
export const MAX_DURATION_MINUTES = 720;
export const PRESET_DURATIONS_MINUTES = [15, 30, 60, 120];

export const LOCKED_DOMAINS = [
  { domain: "instagram.com", appName: "Instagram", ruleId: 101 },
  { domain: "youtube.com", appName: "YouTube", ruleId: 102 },
  { domain: "youtu.be", appName: "YouTube", ruleId: 103 }
];

export const INACTIVE_SNAPSHOT = Object.freeze({
  isLocked: false,
  remainingMs: 0,
  totalDurationMs: 0,
  lockStartWallMs: 0,
  lockEndWallMs: 0,
  progressFraction: 0,
  expired: false
});

/**
 * Checks whether a URL belongs to Instagram or YouTube (including subdomains).
 */
export function matchLockedUrl(urlString) {
  if (!urlString || typeof urlString !== "string") {
    return { blocked: false, appName: null, domain: null };
  }

  let parsed;
  try {
    parsed = new URL(urlString);
  } catch {
    return { blocked: false, appName: null, domain: null };
  }

  if (parsed.protocol !== "http:" && parsed.protocol !== "https:") {
    return { blocked: false, appName: null, domain: null };
  }

  const host = parsed.hostname.toLowerCase();
  for (const entry of LOCKED_DOMAINS) {
    if (host === entry.domain || host.endsWith(`.${entry.domain}`)) {
      return { blocked: true, appName: entry.appName, domain: entry.domain };
    }
  }

  return { blocked: false, appName: null, domain: null };
}

/**
 * Clamps durationMinutes into [MIN_DURATION_MINUTES, MAX_DURATION_MINUTES].
 */
export function clampDurationMinutes(durationMinutes) {
  const num = Number(durationMinutes);
  if (!Number.isFinite(num)) return DEFAULT_DURATION_MINUTES;
  return Math.min(MAX_DURATION_MINUTES, Math.max(MIN_DURATION_MINUTES, Math.round(num)));
}

/**
 * Evaluates persisted lock state against the current wall-clock timestamp.
 */
export function evaluateLockState(rawState, nowWallMs = Date.now()) {
  if (!rawState || !rawState.isLocked || !rawState.durationMs || rawState.durationMs <= 0) {
    return { ...INACTIVE_SNAPSHOT, expired: false };
  }

  const rawRemaining = rawState.lockEndWallMs - nowWallMs;
  const remainingMs = Math.max(0, Math.min(rawState.durationMs, rawRemaining));

  if (remainingMs <= 0) {
    return { ...INACTIVE_SNAPSHOT, expired: true };
  }

  return {
    isLocked: true,
    remainingMs,
    totalDurationMs: rawState.durationMs,
    lockStartWallMs: rawState.lockStartWallMs,
    lockEndWallMs: rawState.lockEndWallMs,
    progressFraction: Math.max(0, Math.min(1, remainingMs / rawState.durationMs)),
    expired: false
  };
}

/**
 * Starts a strict Study Mode lock. If an active lock is already running,
 * returns the existing active state unchanged so it cannot be shortened or bypassed.
 */
export function startStudyLock(existingRawState, durationMinutes = DEFAULT_DURATION_MINUTES, nowWallMs = Date.now()) {
  const current = evaluateLockState(existingRawState, nowWallMs);
  if (current.isLocked) {
    return {
      record: existingRawState,
      snapshot: current,
      alreadyLocked: true
    };
  }

  const clampedMinutes = clampDurationMinutes(durationMinutes);
  const durationMs = clampedMinutes * 60_000;
  const record = {
    isLocked: true,
    durationMs,
    lockStartWallMs: nowWallMs,
    lockEndWallMs: nowWallMs + durationMs
  };

  return {
    record,
    snapshot: evaluateLockState(record, nowWallMs),
    alreadyLocked: false
  };
}

/**
 * Formats remaining milliseconds as HH:MM:SS (rounding partial seconds up).
 */
export function formatRemainingTime(remainingMs) {
  if (!remainingMs || remainingMs <= 0) return "00:00:00";
  const totalSeconds = Math.ceil(remainingMs / 1000);
  const hours = Math.floor(totalSeconds / 3600);
  const minutes = Math.floor((totalSeconds % 3600) / 60);
  const seconds = totalSeconds % 60;
  return [hours, minutes, seconds].map((v) => String(v).padStart(2, "0")).join(":");
}

export function formatDurationLabel(minutes) {
  const hrs = Math.floor(minutes / 60);
  const mins = minutes % 60;
  if (hrs > 0 && mins > 0) return `${hrs}h ${mins}m`;
  if (hrs > 0) return hrs === 1 ? "1 Hour" : `${hrs} Hours`;
  return `${mins} Min`;
}

export function formatBadgeText(remainingMs) {
  if (!remainingMs || remainingMs <= 0) return "";
  const totalSeconds = Math.ceil(remainingMs / 1000);
  if (totalSeconds >= 3600) {
    const hrs = Math.floor(totalSeconds / 3600);
    const mins = Math.floor((totalSeconds % 3600) / 60);
    return mins > 0 ? `${hrs}h${mins}` : `${hrs}h`;
  }
  if (totalSeconds >= 60) {
    return `${Math.ceil(totalSeconds / 60)}m`;
  }
  return `${totalSeconds}s`;
}

/**
 * Builds Chrome declarativeNetRequest redirect rules for all locked domains.
 */
export function buildDeclarativeRules(blockedPageBaseUrl) {
  return LOCKED_DOMAINS.map((entry) => ({
    id: entry.ruleId,
    priority: 1,
    action: {
      type: "redirect",
      redirect: {
        url: `${blockedPageBaseUrl}?app=${encodeURIComponent(entry.appName)}`
      }
    },
    condition: {
      urlFilter: `||${entry.domain}`,
      resourceTypes: ["main_frame"]
    }
  }));
}
