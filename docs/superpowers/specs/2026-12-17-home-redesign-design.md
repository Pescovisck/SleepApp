# Home timeline and brand redesign: design

Extends `2026-12-17-sleep-app-design.md`. Everything there stands except what this document replaces: the old home screen (cards, "I'm going to sleep now" / "I'm up" buttons), the Edit screen, and the emoji icons.

## Why

The app works but looks like a form. Rise's home screen is the reference: one vertical day you read at a glance. The user wants that feel, a distinct but Material-compliant look, and fixing a wrong night by dragging it, like a calendar event.

## Goals

- Home is a vertical 24 h timeline: last night as one block at the top, the day's energy curve beside the hours, a "now" line.
- Fix or add a night by dragging; Health Connect always matches what is on screen.
- Dark by default, still tinted by the wallpaper (dynamic color).
- Material icons instead of emojis; a recognisable type and shape language.

## Non-goals

- Browsing older nights (only the last night is editable from home).
- Bundling Moltrak or any non-open font.
- Any change to detection, Health Connect writing rules, onboarding or settings structure.

## Approaches considered

1. **Timeline home with direct manipulation (chosen).** Matches the reference; no extra buttons.
2. Keep cards, add a drag handle to the "Last night" card. Smaller change, but no day view and the curve stays a thumbnail.
3. Separate "Timeline" screen behind a tab. Keeps old home, but splits the one thing the user wants to see.

## Home screen

- **Axis:** starts 1 h before last night's start (rounded down to the hour) and runs to the end of the following 24 h from that point, so the night is whole at the top and tonight is reachable by scrolling. Opens scrolled so the "now" line is near the upper third.
- **Header:** large "7h 30m" (last night's duration) in Roboto Flex; two small chips beside it: sleep debt and current energy.
- **Night block:** rounded block in the primary container color, labelled with start and end times. Top and bottom edges have grab handles.
  - Dragging an edge moves that time; snaps to **15 min**; a light haptic tick on every snap.
  - Min length 1 h 30 (same as the detector minimum); max 16 h (same as `adjustTimes`).
  - Health Connect is rewritten on release (`adjustTimes` → EDITED session → sink), not during the drag.
  - Tapping the block opens a dialog with exact start/end time pickers and Delete. This replaces the Edit screen and is the non-drag alternative.
- **Missing night:** if no session ended in the last 36 h, a dashed block "Drag to add last night" sits at the usual bedtime, 7 h long. Dragging it, or tapping it to type times, creates a MANUAL session. Until touched it writes nothing.
- **Currently asleep:** the block grows with the "now" line and is labelled "Sleeping…". Dragging its bottom edge up ends the session at that time. There is no "I'm up" button.
- **Energy curve:** amber line beside the hours, computed from the actual wake time as today; Peak, Dip and Second wind chips at their times. Past hours drawn full strength, future hours softer.
- **Now line:** coral, with a dot.
- **Tonight:** a faint dashed "Tonight ~23:00" marker at the usual bedtime. Not interactive.
- **Accessibility:** the block exposes custom actions "Start 15 min earlier/later", "End 15 min earlier/later"; minimum 48 dp touch targets on handles; content descriptions on all icons.

## Brand

- **Theme:** dark by default regardless of system. Settings gets "Appearance": Dark (default) / Light / Follow system. Dynamic color stays on (API 31+), with the fixed palette as fallback below 31. Semantic accents: sleep = primary container, energy = amber `#F3C969`, now = coral `#FF8A7A`.
- **Type:** Roboto Flex (OFL, bundled variable font) for large numbers and screen titles, set narrow and slightly slanted (start values `wdth` 40–60, `slnt` −10, `wght` 500, `opsz` 144, tuned on device). Everything else Roboto/system. Moltrak is personal-use-only, so it is not used.
- **Shape and motion:** buttons are softly rounded at rest and spring to fully round while pressed (Material 3 Expressive-style, built from `collectIsPressedAsState` + `animateDpAsState` with a spring; no preview APIs).
- **Icons:** Material Symbols Rounded as ~12 vector drawables in `res/drawable` (Apache 2.0), not the `material-icons-extended` dependency, to keep the app small. Replaces every emoji in Settings and elsewhere.

## Constraints

- Pure-Kotlin logic stays free of `android.*`; the drag math (pixel ↔ minutes, snapping, clamping, missing-night rule, axis range) lives in `domain` or a plain Kotlin helper with JVM tests.
- minSdk 28; variable font axes via `FontVariation` work there.

## Left to the builder

Exact dp sizes, spring constants, handle styling, and the final width/slant values for Roboto Flex.

## My calls (change any)

- 15 min snap, 1 h 30 min / 16 h limits.
- Dashed placeholder 7 h long at the usual bedtime.
- Edit screen removed in favor of the tap dialog.
- Icons as vector drawables rather than the extended icon library.
- No older-night browsing in this round.
