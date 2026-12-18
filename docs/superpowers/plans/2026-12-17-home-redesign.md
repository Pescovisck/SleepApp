# Home Timeline and Brand Redesign Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Replace the card-based home with a draggable 24 h timeline, add dark-by-default theming with a toggle, Material icons, Roboto Flex numbers and press-morph buttons.

**Architecture:** Pure-Kotlin timeline math in `domain/Timeline.kt` (axis, snapping, clamping, missing-night rule) with JVM tests; `HomeState` grows a `night` model the UI renders; a Compose `TimelineHome` draws and drags it, writing through the existing `SessionRepository` + `syncPending`. Theme mode is a DataStore setting read by `RhythmTheme`.

**Tech Stack:** Kotlin, Compose Material3 (BOM 2024.12.01), DataStore, Room, JUnit/Robolectric, Roboto Flex variable font (OFL).

**Spec:** `docs/superpowers/specs/2026-12-17-home-redesign-design.md` (extends `2026-12-17-sleep-app-design.md`).

## Global Constraints

- No `android.*` imports in `com.sleepapp.rhythm.domain`.
- minSdk 28, compile/target 36. Material3 stable APIs only (no Expressive preview APIs).
- Snap 15 min; night length min 1 h 30, max 16 h; end never after now.
- Missing night: no session ended within the last 36 h and none in progress. Placeholder is 7 h long, starting at the latest usual-bedtime occurrence `b` with `b + 7 h <= now`.
- Axis: starts at the hour floor of the night's start minus 1 h, length 30 h.
- Colors: energy `#F3C969`, now line `#FF8A7A`. Default theme mode Dark; options Dark / Light / System. Dynamic color stays on at API 31+.
- Roboto Flex start axes: `wdth` 50, `slnt` -10, `wght` 500, `opsz` 144. Everything else Roboto/system.
- Commit messages end with `Co-Authored-By: Claude Sonnet 5.5 <noreply@anthropic.com>`; use `-c user.name="SleepApp Dev" -c user.email="dev@sleepapp.local"`.
- Build/test pattern: `export JAVA_HOME= ANDROID_HOME=D:/Android/Sdk; ./gradlew.bat testDebugUnitTest lintDebug --console=plain`.

## Review Focus

- Night crossing midnight or DST change: block position and duration still correct (Task 1, 3 tests).
- Drag past limits: start dragged after end - 90 min, end beyond now, duration over 16 h clamp rather than throw (Task 1).
- Only one session in range and it is AUTO/old: placeholder not shown; session older than 36 h: placeholder shown (Task 1, 3).
- Currently asleep with `sessionStart` set: no placeholder, block ends at now (Task 3).
- Drag release writes exactly once and `syncPending` runs; a failing Health Connect write keeps the session pending (existing `syncPending`; Task 4 test via `FakeSink.failNext`).

---

### Task 1: Timeline math

**Files:**
- Create: `app/src/main/java/com/sleepapp/rhythm/domain/Timeline.kt`
- Test: `app/src/test/java/com/sleepapp/rhythm/domain/TimelineTest.kt`

**Interfaces:**
- Produces:
  - `data class TimelineAxis(val start: Instant, val end: Instant)` with `fun minutesFromStart(t: Instant): Long` and `fun instantAt(minutes: Long): Instant`.
  - `fun timelineAxis(nightStart: Instant, zone: ZoneId): TimelineAxis`
  - `fun snapToQuarter(t: Instant): Instant` (nearest 15 min, ties up)
  - `fun needsPlaceholder(sessions: List<SleepSession>, sleepingSince: Instant?, now: Instant): Boolean`
  - `fun placeholderNight(now: Instant, usualBedtime: LocalTime, zone: ZoneId): SleepSession` (id `"manual-<startMillis>"`, source MANUAL)
  - `fun moveStart(night: SleepSession, proposed: Instant): SleepSession`
  - `fun moveEnd(night: SleepSession, proposed: Instant, now: Instant): SleepSession`

- [ ] **Step 1: Write failing tests in `TimelineTest.kt`** (zone `Europe/Berlin`, fixed `now`):
  - `snapToQuarter(22:07) == 22:00`, `(22:08) == 22:15`, `(22:22:30) == 22:30`.
  - `timelineAxis(23:10)` starts 22:00 and is 30 h long; `minutesFromStart(23:10) == 70`; `instantAt(70)` round-trips.
  - Axis across DST end (night starting 2026-10-24 23:10 Berlin): `end - start == 30 h` in real time.
  - `needsPlaceholder`: false when a session ended 10 h before now; true when the latest ended 40 h before; false when `sleepingSince != null`; true for an empty list.
  - `placeholderNight(now = 10:00, bedtime = 23:00)` starts 23:00 the previous day and lasts 7 h; with `now = 05:00` the previous-day 23:00 would end at 06:00 (after now), so it starts 23:00 the day before that. Assert both.
  - `moveStart` clamps: proposed later than `end - 90 min` → start `end - 90 min`; proposed earlier than `end - 16 h` → `end - 16 h`; result is snapped; source becomes EDITED (stays MANUAL if it was MANUAL); id unchanged.
  - `moveEnd` clamps to `now`, to `start + 90 min`, to `start + 16 h`.
- [ ] **Step 2: Run** `./gradlew.bat testDebugUnitTest --tests "*TimelineTest" --console=plain` → Expected: compile FAIL (symbols missing).
- [ ] **Step 3: Implement** `Timeline.kt` per the signatures. Floor to hour in `zone` via `atZone(zone).truncatedTo(HOURS)`; placeholder search steps back whole days from `now`'s date.
- [ ] **Step 4: Run** same command → Expected: all PASS.
- [ ] **Step 5: Commit** `git add app/src/main/java/com/sleepapp/rhythm/domain/Timeline.kt app/src/test/java/com/sleepapp/rhythm/domain/TimelineTest.kt` — "add timeline math".

### Task 2: Theme mode setting and dark-by-default theme

**Files:**
- Modify: `data/SettingsRepository.kt`, `ui/Theme.kt`, `MainActivity.kt`, `ui/SettingsScreen.kt` (Appearance row only), `ui/RhythmUi.kt`
- Modify (tests): `testing/Fakes.kt`, `data/StorageTest.kt`

**Interfaces:**
- Produces: `enum class ThemeMode { DARK, LIGHT, SYSTEM }` in `data/SettingsRepository.kt`; `SettingsRepository.themeMode: Flow<ThemeMode>` (default DARK) and `suspend fun setThemeMode(m: ThemeMode)`; `RhythmTheme(mode: ThemeMode, content)`.

- [ ] **Step 1: Failing test** in `StorageTest`: fresh settings emit `ThemeMode.DARK`; after `setThemeMode(SYSTEM)` it emits `SYSTEM`. Add `themeMode` to `FakeSettings` (MutableStateFlow(DARK)).
- [ ] **Step 2: Run** `--tests "*StorageTest"` → Expected: FAIL (compile).
- [ ] **Step 3: Implement** stored as string key `"theme_mode"`, unknown value falls back to DARK. `RhythmTheme`: dark = mode DARK or (SYSTEM and system dark); light schemes only for LIGHT / SYSTEM-light. `MainActivity` collects `themeMode` and passes it to `RhythmTheme`; set status/nav bar icon contrast through `enableEdgeToEdge` style matching mode.
- [ ] **Step 4: Appearance row** in Settings (above Health Connect): `SettingsItem` with summary of current mode opening a 3-option dialog; wire `onThemeMode` in `RhythmUi`.
- [ ] **Step 5: Run** `./gradlew.bat testDebugUnitTest --console=plain` → Expected: all PASS. Commit "add theme mode".

### Task 3: Brand assets: icons, Roboto Flex, press-morph button

**Files:**
- Create: `app/src/main/res/drawable/ic_*.xml` (bedtime, alarm, favorite, notifications, battery, share, info, settings, palette, add, edit, delete), `app/src/main/res/font/roboto_flex.ttf`, `ui/Brand.kt`
- Modify: `ui/Components.kt` (`SettingsItem` takes `@DrawableRes icon: Int`), `ui/SettingsScreen.kt`, `ui/OnboardingScreen.kt`, `ui/OnboardingStep.kt` if it carries icons

**Interfaces:**
- Produces: `fun robotoFlex(wdth: Float = 50f, slnt: Float = -10f, wght: Int = 500): FontFamily`; `@Composable fun MorphButton(onClick, modifier, content: @Composable RowScope.() -> Unit)` (tonal, corner 16.dp at rest → 50 % while pressed, spring `dampingRatio 0.5, stiffness 400`); `StepTitle` and `SettingsItem` render a drawable instead of an emoji string.

- [ ] **Step 1: STOP and ask the user before downloading** `RobotoFlex[GRAD,XOPQ,XTRA,YOPQ,YTAS,YTDE,YTFI,YTLC,YTUC,opsz,slnt,wdth,wght].ttf` from the `google/fonts` GitHub repo (`ofl/robotoflex`, OFL license). State filename, source, approx 1.7 MB. Save as `res/font/roboto_flex.ttf`; add the OFL text to `docs/licenses/RobotoFlex-OFL.txt` and mention in README.
- [ ] **Step 2: Icons.** Add the vector drawables (24 dp, `?attr/colorControlNormal` tint left to `Icon`) from Material Symbols Rounded (Apache 2.0). Replace every emoji in `SettingsScreen` and `OnboardingScreen`, including "✓" text marks (use a check icon). Add content descriptions or `null` for decorative icons.
- [ ] **Step 3: Brand.kt**: `Font(R.font.roboto_flex, variationSettings = FontVariation.Settings(FontVariation.width(wdth), FontVariation.slant(slnt), FontVariation.weight(wght), FontVariation.Setting("opsz", 144f)))`; `MorphButton` uses `interactionSource.collectIsPressedAsState()` and `animateDpAsState` on the corner size. Use it for onboarding Next/Back and dialog confirms replacing `TonalButton`.
- [ ] **Step 4: Verify** `./gradlew.bat testDebugUnitTest lintDebug assembleDebug --console=plain` → Expected: BUILD SUCCESSFUL, no lint errors; `grep -rP "[\x{1F300}-\x{1FAFF}\x{2600}-\x{27BF}]" app/src/main/java` returns nothing. Commit "material icons, Roboto Flex, press-morph buttons".

### Task 4: Home state with night model

**Files:**
- Modify: `ui/HomeState.kt`
- Test: `app/src/test/java/com/sleepapp/rhythm/ui/HomeViewModelTest.kt`

**Interfaces:**
- Consumes: Task 1 functions; `SettingsRepository.usualBedtime`, `loadDetectorState()`.
- Produces: `sealed interface NightBlock { data class Recorded(val session: SleepSession) ; data class Sleeping(val since: Instant); data class Missing(val placeholder: SleepSession) }`; `HomeState` gains `night: NightBlock`, `axis: TimelineAxis`; `HomeViewModel(sessions, settings, clock, zone, ticks: Flow<Unit> = every 30 s)` re-reads detector state on every tick and session change.

- [ ] **Step 1: Failing tests** (extend existing, update existing constructions): recorded last night → `Recorded`, axis starts 1 h before it; empty repo with bedtime 23:00 → `Missing` with 7 h placeholder; `FakeSettings.state = DetectorState(asleep = true, sessionStart = t)` → `Sleeping(t)` and axis anchored on `t`; session ended 40 h ago → `Missing`.
- [ ] **Step 2: Run** `--tests "*HomeViewModelTest"` → Expected: FAIL.
- [ ] **Step 3: Implement.** `homeState` gets `usualBedtime: LocalTime` and `sleepingSince: Instant?` parameters; energy wake stays as today (`Sleeping`/`Missing` → default wake).
- [ ] **Step 4: Run** same → Expected: PASS; then whole suite PASS. Commit "home state night model".

### Task 5: Timeline home screen, drag, tap dialog

**Files:**
- Create: `ui/TimelineHome.kt` (header, hour grid, night block, curve, now line, chips, tonight marker), `ui/NightDialog.kt`
- Modify: `ui/HomeScreen.kt` (replace body, remove sleep/up buttons), `ui/RhythmUi.kt` (drop `Page.EDIT`, pass handlers), `monitor/NightMonitorService.kt` (optional `EXTRA_AT` millis on `ACTION_FORCE_END`)
- Delete: `ui/EditSessionScreen.kt`, `ui/EnergyChart.kt` if unused
- Test: `ui/NightEditsTest.kt` (new, pure helpers), keep `SessionEditsTest`

**Interfaces:**
- Consumes: Tasks 1, 3, 4.
- Produces: `HomeScreen(state, zone, onMoveStart: (Instant) -> Unit, onMoveEnd: (Instant) -> Unit, onEditNight: () -> Unit, onSettings: () -> Unit)`; `fun dragToInstant(axis: TimelineAxis, yPx: Float, pxPerHour: Float): Instant` (pure, tested); `NightDialog(night, zone, onSave: (SleepSession) -> Unit, onDelete: (() -> Unit)?, onDismiss)` reusing `TimeDialog` and `adjustTimes`.

- [ ] **Step 1: Failing test** `NightEditsTest`: `dragToInstant` returns axis start for y=0, +1 h for `pxPerHour`, and is monotonic; dialog helper rejects over-16 h via `adjustTimes` null.
- [ ] **Step 2: Run** `--tests "*NightEditsTest"` → Expected: FAIL.
- [ ] **Step 3: Layout.** One `verticalScroll` column, `pxPerHour` = 72 dp. Left column: hour labels. Middle: night block (primary container, rounded 20 dp, start/end labels, 48 dp handles at top/bottom edges, dashed outline and "Drag to add last night" for `Missing`, "Sleeping…" for `Sleeping`). Right: energy curve drawn in a `Canvas` over the same time scale (past full alpha, future 0.45), marker chips for Peak/Dip/Second wind, coral now line with dot, dashed "Tonight ~HH:mm" marker at the usual bedtime. Header: `Last night` / duration in `robotoFlex()` at `displayLarge`, chips for debt and current energy. On first composition scroll so now is ~⅓ from the top (`LaunchedEffect`).
- [ ] **Step 4: Drag.** `detectDragGestures` on each handle updates a local preview instant (`moveStart`/`moveEnd` result), `HapticFeedbackType.TextHandleMove` whenever the snapped value changes; `onDragEnd` calls `onMoveStart/onMoveEnd` once. Tapping the block calls `onEditNight`. Semantics: `customActions` for "Start 15 min earlier/later", "End 15 min earlier/later" calling the same handlers.
- [ ] **Step 5: RhythmUi wiring.** `onMoveStart/End`: take `Recorded.session` or the `Missing.placeholder`, apply `moveStart/moveEnd`, `graph.sessions.save`, then `syncPending(graph.sessions, graph.sink)`. For `Sleeping`, `onMoveEnd(t)` starts `NightMonitorService` with `ACTION_FORCE_END` and `EXTRA_AT = t.toEpochMilli()`; the service passes it to `NightRunner.forceEnd(at)` (default now). `onEditNight` shows `NightDialog` (Delete only for recorded; delete calls repo delete + `runCatching { sink.delete }`; placeholder save uses `adjustTimes` against the placeholder).
- [ ] **Step 6: Test sync failure.** In a unit test over the same save-then-sync helper (extract `suspend fun saveNight(repo, sink, session)` into `SessionEdits.kt`): with `FakeSink.failNext = true` the session stays in `pendingSync()`; second call syncs it.
- [ ] **Step 7: Run** `./gradlew.bat testDebugUnitTest lintDebug assembleDebug --console=plain` → Expected: PASS, BUILD SUCCESSFUL. Commit "timeline home".

### Task 6: Emulator check, docs, final polish

**Files:**
- Modify: `README.md`, `docs/release.md` (add: drag-edit check on a real phone), `app/src/main/res/values/colors.xml` if fallback palette needs adjusting

- [ ] **Step 1:** `installDebug` on the running `rhythm_test` emulator (`D:/Android/Sdk/platform-tools/adb.exe`), then screenshot home in: normal state, missing-night state (clear app data), and after dragging an edge with `adb shell input swipe`. Expected: dashed block appears on fresh start; after drag it becomes solid with times snapped to :00/:15/:30/:45; Settings → Appearance switches Dark/Light/System.
- [ ] **Step 2:** Tune Roboto Flex `wdth`/`slnt` on screen to match the approved mockup (`.superpowers/brainstorm/*/content/home-dark-b.html`); update the Global Constraint values in this plan if changed.
- [ ] **Step 3:** Run full `./gradlew.bat testDebugUnitTest lintDebug assembleDebug assembleRelease --console=plain` → Expected: BUILD SUCCESSFUL. Commit "polish home, docs".
