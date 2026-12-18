# Wheel Home Style Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Add a second home style, the wheel (circle at rest, spiral tunnel while travelling, unrolled day below), chosen in Settings, without touching the existing timeline style.

**Architecture:** Pure-Kotlin wheel math and a pure `wheelState(...)` builder (JVM-tested), a `WheelViewModel` flow like `HomeViewModel`, and Compose Canvas screens. A `HomeStyle` DataStore setting routes `RhythmUi` between `HomeScreen` and the new `WheelHomeScreen`. Editing reuses `moveStart`, `moveEnd`, `adjustTimes`, `saveNight` and `NightDialog`.

**Tech Stack:** Kotlin, Compose (BOM 2024.12.01), DataStore, JUnit/Robolectric.

**Spec:** `docs/superpowers/specs/2026-12-18-spiral-wheel-home-design.md` (extends `2026-12-17-home-redesign-design.md`). Mocks: `docs/design/spiral-wheel-mock.html`.

## Global Constraints

- No `android.*` in `com.sleepapp.rhythm.domain`. minSdk 28. No new dependencies.
- Window: 7 days back, 2 ahead (`WHEEL_DAYS_BACK = 7`, `WHEEL_DAYS_AHEAD = 2`). One finger revolution = one day, clockwise = forward.
- Midnight at the top, clockwise. Angle for hour `h`: `h / 24 * 2π - π/2`.
- Perspective: radius `R / (1 + 0.85 * open * depth)`; at `open = 0` every ring has radius `R` (a true circle).
- Handle grab zone 28 dp. Open animation 180 ms; settle glide 450 ms ease-out.
- Default home style stays `TIMELINE`. Night rules unchanged: 15 min snap, 1 h 30 to 16 h, end never after now.
- Commit messages end with `Co-Authored-By: Claude Sonnet 5.5 <noreply@anthropic.com>`; commits use `-c user.name="SleepApp Dev" -c user.email="dev@sleepapp.local"`. Work on branch `feature/spiral-timeline`.
- Build/test: `export JAVA_HOME= ANDROID_HOME=D:/Android/Sdk; ./gradlew.bat testDebugUnitTest lintDebug --console=plain`.

## Review Focus

- Wrapping a finger across the 6 o'clock / 12 o'clock angle jump must not jump a day (Task 2).
- A fling past the window ends clamped at -7 / +2, never beyond (Task 2).
- Day with two sessions ending the same date, or a session ending exactly at midnight: the later end wins, date is by local zone (Task 3).
- DST days (23 or 25 hours): hour-to-angle uses clock hours, not elapsed hours (Task 3).
- Today before a night can have ended is Planned, not an editable Missing block (Task 3).

---

### Task 1: Home style setting and routing

**Files:**
- Modify: `data/SettingsRepository.kt`, `testing/Fakes.kt`, `data/StorageTest.kt`, `ui/SettingsScreen.kt`, `ui/RhythmUi.kt`
- Create: `ui/WheelHomeScreen.kt` (placeholder: Scaffold with top bar and the text "Wheel")

**Interfaces:**
- Produces: `enum class HomeStyle { TIMELINE, WHEEL }`; `SettingsRepository.homeStyle: Flow<HomeStyle>` (default TIMELINE) and `suspend fun setHomeStyle(s: HomeStyle)`; `SettingsScreen(..., homeStyle: HomeStyle, onHomeStyle: (HomeStyle) -> Unit, ...)`.

- [ ] **Step 1: Failing test** in `StorageTest`: fresh settings emit `HomeStyle.TIMELINE`; after `setHomeStyle(WHEEL)` it emits `WHEEL`. Add `homeStyle`/`setHomeStyle` to `FakeSettings`.
- [ ] **Step 2: Run** `--tests "*StorageTest"` → Expected: compile FAIL.
- [ ] **Step 3: Implement** the DataStore key `"home_style"` (unknown value → TIMELINE), a "Home style" row under Appearance with a two-option dialog (Timeline, Wheel), and routing in `RhythmUi` (`when (homeStyle)`; the Wheel branch calls `WheelHomeScreen(onSettings = ...)` placeholder).
- [ ] **Step 4: Run** full unit tests and lint → Expected: PASS. Commit "add home style setting".

### Task 2: Wheel math

**Files:**
- Create: `domain/WheelMath.kt`; Test: `domain/WheelMathTest.kt`

**Interfaces:**
- Produces: `const val WHEEL_DAYS_BACK = 7`, `WHEEL_DAYS_AHEAD = 2`; `fun hourToAngle(hours: Double): Double`; `fun angleToHour(angle: Double): Double` (0 until 24); `fun angleDeltaDays(previous: Double, current: Double): Double` (signed shortest way, one turn = 1.0, clockwise positive); `fun clampCamera(cam: Double): Double` (to -7..2); `fun settleTarget(cam: Double, velocityDaysPerSecond: Double): Int`; `fun tunnelRadius(depth: Double, open: Double, radius: Double): Double`; `fun tunnelOpacity(depth: Double, open: Double, front: Boolean): Double`.

- [ ] **Step 1: Failing tests:** `hourToAngle(0) == -π/2`, `(6) == 0`, `(12) == π/2`; `angleToHour(hourToAngle(h)) == h` for 0, 6, 13.5, 23.75; `angleDeltaDays(π - 0.1, -π + 0.1) ≈ 0.2 / 2π` and the reverse is negative; `clampCamera(-9) == -7`, `(5) == 2`; `settleTarget(0.4, 0) == 0`, `(0.4, 2.0) == 1`, `(1.9, 5.0) == 2`, `(-6.8, -5.0) == -7`; `tunnelRadius(1.0, 0.0, 100.0) == 100.0`, `tunnelRadius(1.0, 1.0, 100.0) ≈ 100 / 1.85`; `tunnelOpacity(2.0, 0.0, false) == 0.0`, `(any, any, true) == 1.0`, `tunnelOpacity(3.0, 1.0, false)` in `(0, 1)` and smaller than at depth 1.
- [ ] **Step 2: Run** `--tests "*WheelMathTest"` → Expected: compile FAIL.
- [ ] **Step 3: Implement.** `settleTarget = round(cam + velocity * 0.2)` clamped; opacity `open * max(0.15, 1 - depth * 0.27)` for non-front.
- [ ] **Step 4: Run** → Expected: PASS. Commit "wheel math".

### Task 3: Day model and wheel state

**Files:**
- Create: `ui/WheelState.kt`; Test: `ui/WheelStateTest.kt`

**Interfaces:**
- Consumes: `SleepSession`, `placeholderNight`-style rules, `sleepDebt`, `defaultWake`.
- Produces: `sealed interface DayNight { Recorded(session); Sleeping(since: Instant); Missing(placeholder: SleepSession); Planned(session: SleepSession) }`; `data class WheelDay(val offset: Int, val date: LocalDate, val night: DayNight, val wake: Instant)`; `data class WheelState(val days: List<WheelDay>, val debt: Duration, val now: Instant)` with `fun day(offset: Int): WheelDay`; `fun wheelState(sessions: List<SleepSession>, need: Duration, now: Instant, zone: ZoneId, usualBedtime: LocalTime, sleepingSince: Instant?): WheelState`.

- [ ] **Step 1: Failing tests** (UTC, now = 2026-12-18 14:00, bedtime 23:00, need 8 h): offsets -7..2 present in order; a session ending 2026-12-18 07:00 → today `Recorded` with `wake` = its end; two sessions ending the same date → the later end wins; a past day without a session → `Missing` with a 7 h placeholder starting at 23:00 the evening before; tomorrow → `Planned` from today 23:00 to +8 h and `wake` = planned end; today with no session and now = 05:00 → `Planned` (placeholder would end after now); today with `sleepingSince` → `Sleeping` and `wake` = next 07:00 after it; a session ending 00:00 sharp belongs to that new date.
- [ ] **Step 2: Run** `--tests "*WheelStateTest"` → Expected: compile FAIL.
- [ ] **Step 3: Implement** per the rules above; date of a session = its end's local date; placeholder for `date` starts at `(date - 1).atTime(usualBedtime)`.
- [ ] **Step 4: Run** → Expected: PASS. Commit "wheel state".

### Task 4: View model and the wheel at rest

**Files:**
- Create: `ui/WheelViewModel.kt` (+ `ui/WheelViewModelTest.kt`), `ui/WheelCanvas.kt` (drawing), `ui/DayCurve.kt` (unrolled day)
- Modify: `ui/WheelHomeScreen.kt`, `ui/RhythmUi.kt`

**Interfaces:**
- Consumes: Tasks 1 to 3.
- Produces: `class WheelViewModel(sessions, settings, clock, zone, ticks)` with `val state: Flow<WheelState>` (sessions since `now - 12 days`, detector state for sleeping); `@Composable fun WheelHomeScreen(state: WheelState, zone, onNightChanged: (SleepSession) -> Unit, onEndSleep: (Instant) -> Unit, onEditNight: (SleepSession) -> Unit, onSettings: () -> Unit)`.

- [ ] **Step 1: Failing test** `WheelViewModelTest`: with a `FakeRepo` holding last night and `FakeSettings` state asleep, `state.first()` has today `Sleeping`; without it `Recorded`.
- [ ] **Step 2: Run** → Expected: FAIL. **Step 3: Implement** the view model (combine like `HomeViewModel`).
- [ ] **Step 4: Resting circle.** `WheelCanvas`: ring with hour ticks and 00/06/12/18 labels, the sleep arc for the selected day's night (Recorded solid, Missing dashed with "Drag to add", Planned faint dashed, Sleeping to now), the energy colour along the ring (width `2.4 + energy * 0.085`, colour from `#3B3F8F` to amber `#F3C969`), coral now dot on today, the day name and date in the centre, handles on both arc ends. `DayCurve`: the selected day 00 to 24 horizontally: energy curve (existing `energyCurve` anchored at `day.wake`), sleep band, Peak/Dip/Second wind markers with times, now line on today, badge with the wake time. Header: duration and context line, chips for debt and energy. A "Back to today" chip when the selected offset is not 0.
- [ ] **Step 5: Editing on the circle.** Drag a handle (zone 28 dp) with `angleToHour` of the finger: the wake handle proposes `date.atStartOfDay + hour`, the bedtime handle proposes `(hour > 12 ? date - 1 : date).atStartOfDay + hour`; apply `moveStart` / `moveEnd`; preview state while held (translucent arc with border, header and curve follow live); commit once on release through `onNightChanged`; for `Sleeping`, `onEndSleep`. Tapping the arc calls `onEditNight` which opens `NightDialog`. Hoist the preview/drag state so it survives recomposition (do not key it on the night; see the bug fixed in `TimelineHome`).
- [ ] **Step 6: Wire** in `RhythmUi`: `WheelViewModel`, `saveNight`, dialog.
- [ ] **Step 7: Run** `./gradlew.bat testDebugUnitTest lintDebug installDebug` and check on the emulator (set Settings > Home style > Wheel): circle shows, dragging a handle follows the finger and commits. Commit "wheel at rest".

### Task 5: Travelling through days

**Files:** Modify `ui/WheelHomeScreen.kt`, `ui/WheelCanvas.kt`; Create `ui/WheelTravel.kt` (state holder).

**Interfaces:**
- Consumes: Task 2 math, Task 4 canvas.
- Produces: `class WheelTravel` holding `cam: Float`, `open: Float`, `selectedOffset: Int`, with `onDragStart/onDrag(angleDelta)/onRelease(velocity)`; the selected offset is the nearest day.

- [ ] **Step 1: Gesture.** In the wheel canvas, a drag that starts on the ring body (not within 28 dp of a handle) turns the wheel: angle of the finger around the centre, `angleDeltaDays` between events accumulated into `cam` (clamped). On start animate `open` 0 to 1 (180 ms); on release estimate velocity from the last events, `settleTarget`, animate `cam` to it (450 ms, `FastOutSlowInEasing`) and `open` back to 0.
- [ ] **Step 2: Tunnel drawing.** For each hour step (0.1 h) of days from `cam - 0.7` to `cam + 4`: position from `hourToAngle` and `tunnelRadius(depth, open, R)`, width `(2 + energy * 0.075) * radius / R`, colour as at rest (sleep stretches in the sleep colour, thicker), opacity `tunnelOpacity`. Day dates along the 12 o'clock ray, the front day's bold. Wall rings at each midnight. Hour ticks, handles and the now dot fade out as `open` rises. The lower half dims to 35 % with "Let go to settle on <date>".
- [ ] **Step 3: Header and curve follow `selectedOffset`;** "Back to today" returns with a 600 ms glide.
- [ ] **Step 4: Run** tests, lint, install; on the emulator drag around the ring with `adb shell input motionevent` steps and screenshot while held and after release. Expected: tunnel while held, a perfect circle after release on the nearest day. Commit "wheel travel".

### Task 6: Wake handle on the unrolled day, accessibility, polish

**Files:** Modify `ui/DayCurve.kt`, `ui/WheelCanvas.kt`, `README.md`, `docs/release.md`

- [ ] **Step 1:** Dragging the wake badge/handle on `DayCurve` horizontally edits the end of the night through the same `moveEnd` path with the same live preview.
- [ ] **Step 2:** Semantics: custom actions on the arc ("Start/End 15 minutes earlier/later", "Previous day", "Next day"); a content description summarising the day.
- [ ] **Step 3:** Update `README.md` (home styles) and add to `docs/release.md` a real-phone check for the wheel (turn, release, edit, switch style).
- [ ] **Step 4:** Run `./gradlew.bat testDebugUnitTest lintDebug assembleDebug assembleRelease --console=plain` → Expected: BUILD SUCCESSFUL. Commit and push the branch.
