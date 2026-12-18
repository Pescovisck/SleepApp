# Thread Home Style Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Add the thread as a third home style: one scrolling vertical thread through the days whose thickness is energy, with draggable sleep capsules, beads for Peak/Dip/Second wind, hour marks, day tags and a now line.

**Architecture:** Pure thread math in `domain/ThreadMath.kt` (JVM-tested); the screen reuses `WheelViewModel`/`WheelState` (days -7..+2 with their night and wake), `moveStart`/`moveEnd`, `saveNight`, `NightDialog`, `energyAt`/`energyMarkers`, `dayLabel`. One tall Canvas inside a scroll container draws everything; a stable overlay handles handle-drags.

**Tech Stack:** Kotlin, Compose Canvas, existing domain code.

**Spec:** `docs/superpowers/specs/2026-12-18-thread-home-design.md`.

## Global Constraints

- No `android.*` in `domain`. minSdk 28. No new dependencies. Window = days -7..+2 (`WHEEL_DAYS_BACK`, `WHEEL_DAYS_AHEAD`).
- 28 dp per real hour. Thread half width `5 + 0.17 * level` dp. Handle grab zone 28 dp. Hour marks every 3 local hours.
- Night rules unchanged: 15 min snap, 1 h 30 to 16 h, end never after now. Edit drag state must not be keyed on the night.
- Commits end with `Co-Authored-By: Claude Sonnet 5.5 <noreply@anthropic.com>`; use `-c user.name="SleepApp Dev" -c user.email="dev@sleepapp.local"`. Branch `feature/thread-style`.
- Test: `export JAVA_HOME= ANDROID_HOME=D:/Android/Sdk; ./gradlew.bat testDebugUnitTest lintDebug --console=plain`.

## Review Focus

- DST days (23 or 25 hours): y positions use real elapsed hours; tick labels use local clock hours (Task 2).
- Focus day at the very top and bottom of the scroll clamps to -7 and +2 (Task 2).
- A night spanning midnight is drawn once, on the day it ends, but its capsule crosses the day line (Task 3).
- Dragging while a save lands underneath keeps following the finger (Task 4).

---

### Task 1: THREAD style option

**Files:** Modify `data/SettingsRepository.kt` (enum), `ui/SettingsScreen.kt` (label), `ui/RhythmUi.kt` (route), `data/StorageTest.kt`; Create `ui/ThreadHomeScreen.kt` (placeholder).

**Interfaces:** Produces `HomeStyle.THREAD`; `ThreadHomeScreen(state: WheelState, zone, onNightChanged, onEndSleep, onEditNight, onSettings)` (same parameters as `WheelHomeScreen`).

- [ ] **Step 1:** Extend the storage test: `setHomeStyle(THREAD)` then `homeStyle.first() == THREAD`. Run `--tests "*StorageTest"` → Expected: compile FAIL.
- [ ] **Step 2:** Add `THREAD` to `HomeStyle`, the label "Thread", routing in `RhythmUi` (reuse the wheel state and the wheel editing dialog), placeholder screen.
- [ ] **Step 3:** Run full tests and lint → PASS. Commit "thread style option".

### Task 2: Thread math

**Files:** Create `domain/ThreadMath.kt`; Test `domain/ThreadMathTest.kt`

**Interfaces:** Produces `const val THREAD_DP_PER_HOUR = 28.0`; `fun threadY(windowStart: Instant, t: Instant): Double` (dp, real elapsed hours times 28); `fun threadInstant(windowStart: Instant, y: Double): Instant` (inverse, to the millisecond); `fun threadHalfWidth(level: Int): Double`; `fun threadFocusOffset(windowStart: Instant, scrollDp: Double, viewportDp: Double, today: LocalDate, zone: ZoneId): Int`; `fun threadHourMarks(from: Instant, to: Instant, zone: ZoneId): List<Instant>` (every local 3 hours, 00, 03, ... 21).

- [ ] **Step 1: Failing tests:** `threadY` of start is 0 and of +1 h is 28.0; `threadInstant(threadY(t)) == t`; across the 2026-10-25 Berlin autumn change a day's end minus start is 25 h, so `threadY` differs by 700; `threadHalfWidth(0) == 5.0`, `(100) == 22.0`; focus offset: scroll 0 with viewport 600 is day -7; scroll for `today` mid-day gives 0; huge scroll clamps to 2; hour marks for one UTC day are 8 instants at 00, 03, ... 21; for a Berlin autumn-change day they are labelled by local hours (first is local 00:00).
- [ ] **Step 2:** Run `--tests "*ThreadMathTest"` → compile FAIL. **Step 3:** Implement. **Step 4:** Run → PASS. Commit "thread math".

### Task 3: The thread screen (read-only)

**Files:** Modify `ui/ThreadHomeScreen.kt`; Create `ui/ThreadCanvas.kt`

- [ ] **Step 1:** Header from the focus day (`WheelHeader`-like: duration, context line, chips), reusing `nightSession`, `isEditable`, `dayLabel`. Scroll container with a tall Canvas: hour marks and labels at the left, dashed midnight lines with day tags at the right, the thread as per-15-minute quads (half width `threadHalfWidth`, colour `energyColor`, energy per day anchored to that day's `wake`), thin indigo line inside sleep spans, capsules (recorded solid, missing dashed, planned faint dashed, sleeping to now) with the duration text when tall enough, beads (ring plus "Name HH:mm"; hint text only on the focus day), coral now line and dot with "now HH:mm". Opens with now a third of the way down; a "Back to now" chip when scrolled away.
- [ ] **Step 2:** `./gradlew.bat testDebugUnitTest lintDebug installDebug`; switch Home style to Thread on the emulator and screenshot (top, now, bottom). Commit "thread screen".

### Task 4: Editing

**Files:** Modify `ui/ThreadHomeScreen.kt`, `ui/ThreadCanvas.kt`

- [ ] **Step 1:** Time badges (right border) and grab pills (left border) on each editable capsule. A stable overlay `pointerInput` (positions in content coordinates, not the moving edge): a down within 28 dp of a handle starts an edit, consumes the drag so the page does not scroll, proposes `threadInstant(windowStart, y - grab)`, applies `moveStart`/`moveEnd`, hoisted preview (state not keyed on the night), translucent bordered capsule while held, header/thread/beads follow live, commit once on release (`onNightChanged`, or `onEndSleep` for a sleeping night). Tap on a capsule calls `onEditNight(session, canDelete)`.
- [ ] **Step 2:** Semantics: custom actions on each editable capsule region ("Bedtime/Wake up 15 minutes earlier/later") for the focus day, and a content description for the thread region.
- [ ] **Step 3:** Run tests, lint, install; on the emulator hold and drag a capsule edge with `adb shell input motionevent`, screenshot while held and after. Commit "thread editing".

### Task 5: Polish and docs

- [ ] **Step 1:** Fix label collisions seen on the emulator, update `README.md` (third style) and `docs/release.md` (real-phone check), update `docs/superpowers/backlog.md` (thread done).
- [ ] **Step 2:** Run `./gradlew.bat testDebugUnitTest lintDebug assembleDebug assembleRelease --console=plain` → BUILD SUCCESSFUL. Commit and push the branch.
