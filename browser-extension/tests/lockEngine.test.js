import test from "node:test";
import assert from "node:assert/strict";
import {
  DEFAULT_DURATION_MINUTES,
  buildDeclarativeRules,
  clampDurationMinutes,
  evaluateLockState,
  formatBadgeText,
  formatDurationLabel,
  formatRemainingTime,
  matchLockedUrl,
  startStudyLock
} from "../shared/lockEngine.js";

test("startStudyLock defaults to 60 minutes and sets exact boundaries", () => {
  const now = 1_700_000_000_000;
  const { record, snapshot, alreadyLocked } = startStudyLock(null, DEFAULT_DURATION_MINUTES, now);

  assert.equal(alreadyLocked, false);
  assert.equal(record.isLocked, true);
  assert.equal(snapshot.isLocked, true);
  assert.equal(snapshot.totalDurationMs, 3_600_000);
  assert.equal(snapshot.remainingMs, 3_600_000);
  assert.equal(snapshot.lockEndWallMs, now + 3_600_000);
  assert.equal(snapshot.progressFraction, 1);
});

test("cannot overwrite or shorten an already-active study lock", () => {
  const start = 1_700_000_000_000;
  const first = startStudyLock(null, 60, start);

  // Attempt to start a 1-minute lock 2 minutes later
  const later = start + 120_000;
  const second = startStudyLock(first.record, 1, later);

  assert.equal(second.alreadyLocked, true);
  assert.equal(second.snapshot.isLocked, true);
  assert.equal(second.snapshot.totalDurationMs, 3_600_000);
  assert.equal(second.snapshot.remainingMs, 58 * 60_000);
});

test("evaluateLockState expires automatically once timer completes", () => {
  const start = 1_700_000_000_000;
  const { record } = startStudyLock(null, 60, start);

  const mid = evaluateLockState(record, start + 30 * 60_000);
  assert.equal(mid.isLocked, true);
  assert.equal(mid.remainingMs, 30 * 60_000);
  assert.equal(mid.expired, false);

  const done = evaluateLockState(record, start + 60 * 60_000);
  assert.equal(done.isLocked, false);
  assert.equal(done.remainingMs, 0);
  assert.equal(done.expired, true);
});

test("evaluateLockState clamps remainingMs if clock moves backward", () => {
  const start = 1_700_000_000_000;
  const { record } = startStudyLock(null, 60, start);
  const movedBack = evaluateLockState(record, start - 500_000);

  assert.equal(movedBack.isLocked, true);
  assert.equal(movedBack.remainingMs, 3_600_000);
});

test("matchLockedUrl blocks Instagram, YouTube, and youtu.be including subdomains", () => {
  assert.deepEqual(matchLockedUrl("https://www.instagram.com/reels/abc"), {
    blocked: true,
    appName: "Instagram",
    domain: "instagram.com"
  });
  assert.deepEqual(matchLockedUrl("https://instagram.com"), {
    blocked: true,
    appName: "Instagram",
    domain: "instagram.com"
  });
  assert.deepEqual(matchLockedUrl("https://www.youtube.com/watch?v=123"), {
    blocked: true,
    appName: "YouTube",
    domain: "youtube.com"
  });
  assert.deepEqual(matchLockedUrl("https://m.youtube.com/"), {
    blocked: true,
    appName: "YouTube",
    domain: "youtube.com"
  });
  assert.deepEqual(matchLockedUrl("https://youtu.be/dQw4w9WgXcQ"), {
    blocked: true,
    appName: "YouTube",
    domain: "youtu.be"
  });
});

test("matchLockedUrl allows non-distraction sites and internal browser URLs", () => {
  assert.equal(matchLockedUrl("https://github.com/MohanRaj4327/distraction-lock-app").blocked, false);
  assert.equal(matchLockedUrl("https://developer.android.com").blocked, false);
  assert.equal(matchLockedUrl("https://notyoutube.com/watch").blocked, false);
  assert.equal(matchLockedUrl("chrome://extensions").blocked, false);
  assert.equal(matchLockedUrl("chrome-extension://abcdef/blocked.html?app=YouTube").blocked, false);
  assert.equal(matchLockedUrl("not-a-url").blocked, false);
});

test("buildDeclarativeRules creates main_frame redirect rules for all locked domains", () => {
  const rules = buildDeclarativeRules("chrome-extension://testid/blocked.html");
  assert.equal(rules.length, 3);
  assert.equal(rules[0].condition.urlFilter, "||instagram.com");
  assert.equal(rules[0].action.type, "redirect");
  assert.equal(rules[0].action.redirect.url, "chrome-extension://testid/blocked.html?app=Instagram");
  assert.deepEqual(rules[0].condition.resourceTypes, ["main_frame"]);
});

test("formatting and clamping helpers behave accurately", () => {
  assert.equal(clampDurationMinutes(0), 1);
  assert.equal(clampDurationMinutes(9999), 720);
  assert.equal(clampDurationMinutes("bad"), 60);

  assert.equal(formatRemainingTime(3_600_000), "01:00:00");
  assert.equal(formatRemainingTime(3_599_000), "00:59:59");
  assert.equal(formatRemainingTime(1), "00:00:01");
  assert.equal(formatRemainingTime(0), "00:00:00");

  assert.equal(formatDurationLabel(60), "1 Hour");
  assert.equal(formatDurationLabel(120), "2 Hours");
  assert.equal(formatDurationLabel(15), "15 Min");
  assert.equal(formatDurationLabel(90), "1h 30m");

  assert.equal(formatBadgeText(3_600_000), "1h");
  assert.equal(formatBadgeText(59 * 60_000), "59m");
  assert.equal(formatBadgeText(30_000), "30s");
  assert.equal(formatBadgeText(0), "");
});
