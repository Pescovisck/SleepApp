# Wheel home screen (circle at rest, spiral tunnel while travelling): design

Extends `2026-12-17-home-redesign-design.md`. The wheel is a second **home style**, chosen in Settings; the vertical timeline ("Timeline", calendar style) stays as it is and stays the default. A third style, "Thread", is a later task (see `docs/superpowers/backlog.md`). Branch: `feature/spiral-timeline`. Everything else there stands: dark by default, Roboto Flex numbers, Material icons, press-morph buttons, 15 minute snapping, live preview while dragging, exact-times dialog, Health Connect write on release.

Interactive mockups (open in a browser, Google Fonts needed): `docs/design/spiral-wheel-mock.html` (the travelling interaction, with a slider standing in for the wheel) and `docs/design/wheel-states-mock.html` (earlier sketch of resting / turning / settled).

## Why

The vertical timeline works but looks like a calendar. The user wants something with its own identity that still makes two things easy: dragging the time slept, and moving back and forward through days. A 24 hour dial suits both, but a bare dial hides the peaks and dips and cannot show neighbouring days. A permanently visible spiral fixes the days but turns into a jumble at rest.

## Goals

- At rest the home screen is a plain circle: one day, nothing competing.
- Turning the circle travels through days; the spiral exists only while travelling and a moment after.
- Peaks, dips and the second wind are always easy to read (unrolled day underneath).
- Adjusting sleep stays direct: drag the two handles on the circle, or on the unrolled day.

## Non-goals

- A spiral that stays on screen. Browsing further than about 7 days back and 2 days ahead.
- Several sleeps per day (the latest night ending on a day is that day's night, as today).
- Changing detection, Health Connect rules, onboarding, settings or the theme system.

## Approaches considered

1. **Keep the vertical timeline** (what `main` has). Familiar, already built, but generic.
2. **Dial only.** Distinct and simple. Cannot show other days; the energy shape is hard to read on a ring.
3. **Spiral always on screen** (as in the Beyond Good and Evil keyboard). Shows many days, but reads as clutter at rest.
4. **Circle at rest, tunnel spiral while travelling, unrolled day below. Chosen.** Calm at rest, the spiral appears exactly when it is needed, and the curve gives the exact numbers. Cost: the home screen and its touch handling are rebuilt.

## Screen

Top to bottom, no page scroll:

1. **Header:** big duration in Roboto Flex ("7h 30m"), one line of context ("Last night, 23:30 to 07:00"; while travelling: the day in front and how far back), chips for sleep debt and energy (energy only for today).
2. **Wheel:** about 300 dp square. Midnight at the top, clockwise. Contents at rest: hour ticks with 00/06/12/18, the sleep arc (primary container colour, two handles), the energy colour running along the ring (thin and dim when low, thick and amber when high), the coral "now" dot on today, the day name and date in the centre.
3. **Unrolled day:** the selected day from 00:00 to 24:00 as a horizontal energy curve with Peak, Dip and Second wind labelled with times, the sleep band(s), a time badge and grab handle on each sleep edge, and the coral now line on today. A "Back to today" chip appears when another day is selected.

## Interaction

- **Turn the wheel:** a circular drag on the ring body (anywhere except within 28 dp of a handle). One full revolution of the finger travels one day; clockwise moves forward in time. A fling carries on with the finger's speed.
- **Opening:** when the drag starts the view "opens" over about 180 ms: the camera moves along the axis of a cylinder and the spiral on its wall appears. One turn per day; later days are farther down the tunnel and smaller, earlier days sweep past and grow toward the edges. The day in front is bright, its date is on the 12 o'clock ray, the others fade with distance and show their dates too. The lower half dims and says which day it will settle on.
- **Settling:** on release the camera glides to the nearest day (about 450 ms, ease-out), the tunnel fades and the circle for that day remains. The unrolled day, header and chips switch to it.
- **Limits:** 7 days back, 2 days ahead. Future days show planned sleep (dashed, from the usual bedtime for the sleep need) and the predicted energy.
- **Edit sleep:** drag a handle on the circle or on the unrolled day. Same rules as now: 15 minute snap, 1 h 30 to 16 h, end never after now, translucent bordered look while held, header and curve follow live, one write on release (`saveNight`). A day with no recorded night shows a dashed "Drag to add" arc (past days only). Tapping the arc opens the exact-times dialog (Delete only for a recorded night).
- **Accessibility:** custom actions on the sleep arc ("Start/End 15 minutes earlier/later", "Previous day", "Next day"); content descriptions for the wheel summarise the day in words.

## Drawing

- Canvas. Day `k` is the turn between depth `k - cam` and `k + 1 - cam` (days, `cam` fractional). Radius for depth `t` is `R / (1 + A * open * t)` with `A ≈ 0.85` and `open` animating 0 to 1. With `open = 0` every ring has radius `R`, so rest is an exact circle.
- Angle for hour `h` of a day: `h / 24 * 2π - π/2`. Line width scales with radius and energy; opacity falls with depth ("fog"); non-front turns are multiplied by `open`.
- Sleep stretches are drawn thicker in the sleep colour; planned sleep dashed. Ticks, hour labels, handles and the now dot belong to the front ring only and fade out as `open` grows.
- About 5 days at 0.1 h steps is a few thousand segments per frame: acceptable on a Canvas; cache per-day paths if profiling says otherwise.

## Data and logic

- New pure-Kotlin day model in `domain`: for a date, the night (session whose end falls on it, else none), the wake instant (night end, else default 07:00), the planned bedtime/wake for future days, and the energy samples anchored to that wake (existing `energyCurve`, which already repeats every 24 h).
- `WheelState` holds: the list of day models for the window (-7 to +2), debt, `now` and the usual bedtime. Each day's night is one of Recorded / Sleeping / Missing / Planned (Planned for future days and for today before a night can have ended). Existing `moveStart`, `moveEnd`, `snapToQuarter`, `adjustTimes`, `saveNight`, `withPreview` are reused.
- Pure functions with JVM tests: angle ↔ time, finger angle → travelled days (including wrap-around), fling → target day (clamped to the window), perspective radius/opacity for a depth, day label (already exists), window limits.
- `Timeline.kt` axis code and `TimelineHome.kt` are removed when the wheel replaces them; `moveStart/moveEnd` stay.

## Constraints

- minSdk 28, Compose only, no new dependencies. 60 fps while travelling on a mid-range phone.
- Must work one-handed: the whole wheel and the unrolled day fit without scrolling on a 360 dp wide, 640 dp tall screen.

## Left to the builder

Exact sizes and spring constants, fling friction, how much fog, handle styling on the circle, colours for past versus future turns, and the final `A` (depth strength). Tune against the mock and on a device.

## Open risks

- Distinguishing "grab a handle" from "turn the wheel" on a small ring: the 28 dp handle zone may need tuning.
- Past days with no sleep: showing a placeholder for every empty past day could invite accidental writes; the placeholder writes nothing until it is dragged or edited.
