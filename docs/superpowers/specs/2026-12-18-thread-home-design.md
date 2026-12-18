# Thread home style: design

Third home style, chosen in Settings > Appearance > Home style next to Timeline and Wheel (`HomeStyle.THREAD`). Extends `2026-12-17-home-redesign-design.md` and `2026-12-18-spiral-wheel-home-design.md`. Nothing in the other two styles changes. Branch: `feature/thread-style`. Mock: `docs/design/thread-home-mock.html` (the "2 · Thread" phone) and the refined proposal in the brainstorm session (`home-thread.html`, copied to `docs/design/thread-proposal-mock.html`).

## Why

The timeline reads like a calendar; the wheel is distinctive but asks you to turn a dial. The thread keeps the easy vertical scroll through time and makes the energy rhythm the main picture instead of a curve laid next to a grid.

## Goals

- One vertical thread through the days; its thickness and colour are the energy (fat and amber at the peak, thin and dim in the dip).
- Sleep is where the thread goes hollow: an indigo capsule you drag by its ends.
- Peak, Dip and Second wind are beads on the thread with their times.
- Scroll back up to 7 days and forward to tomorrow, with the date always visible.

## Non-goals

- Any change to the timeline or wheel styles, detection, Health Connect rules, onboarding or theme.
- Several sleeps per day (same rule as the wheel: the latest night ending on a date).
- A separate screen for editing: tapping a capsule opens the existing exact-times dialog.

## Approaches considered

1. **Restyle the timeline.** Cheapest, but still a grid with blocks: it would not feel different.
2. **One lazily composed list item per day** (LazyColumn). Scales to many days, but the thread must stay continuous across items and day-boundary handling gets fiddly for 10 days.
3. **One tall Canvas inside a scroll container, the thread drawn as a single polygon. Chosen.** 10 days at 28 dp per hour is about 6700 dp and a few thousand points: trivial to draw, keeps the thread continuous, and reuses the wheel's pure day model.

## Screen

- **Header (pinned):** big duration in Roboto Flex, one context line, chips for sleep debt and energy. It describes the **focus day**: the day under the upper third of the viewport, so it follows the scroll (and says "Today" or "Yesterday, Thu 17 Dec" etc. via `dayLabel`).
- **Thread area (scrolls):** window from the start of day -7 to the end of day +2, 28 dp per hour. Opens with now a third of the way down; a "Back to now" chip appears when you scroll away.
  - **Hour marks:** small ticks and two digit labels every 3 hours down the left edge (kept on purpose for precise timing).
  - **Day boundaries:** a dashed line across at each midnight with a tag (`dayLabel`: "Today, Fri 18 Dec") on the right.
  - **Thread:** half width `5 + 0.17 * energy` dp (about 5 to 22 dp), colour from `energyColor`; energy for a day is anchored to that day's wake (existing `energyAt`). Inside a sleep capsule the thread thins to a 3 dp line.
  - **Sleep capsule:** rounded, hollow (deep indigo fill, indigo border) from the night's start to its end, with the duration in Roboto Flex inside once it is tall enough. Recorded: solid border. Missing: dashed, "Drag to add". Planned (tomorrow, and today before a night can have ended): faint dashed, not editable. Sleeping: to now, only the end handle once 90 minutes have passed.
  - **Badges and handles:** start and end time pills on the capsule's right border, grab pills with the grip icon on its left border, in the capsule's own colours (the same design as the timeline).
  - **Beads:** a ring on the thread at Peak, Dip and Second wind of every day with "Name HH:mm". Only the focus day also shows the short hint ("best focus", "low, take a walk", "good for admin").
  - **Now:** coral line across and dot on the thread, label "now HH:mm".

## Interaction

- Vertical drag scrolls. A drag that starts within 28 dp of a capsule handle edits instead: 15 minute snap, 1 h 30 to 16 h, end never after now, translucent bordered capsule while held, header, thread and beads follow live, one write on release (`saveNight`; for a sleeping night `onEndSleep`). Edit state is hoisted so a night changing underneath never stops the drag (the bug fixed earlier in `TimelineHome`).
- Tap on a capsule: `NightDialog` (Delete only for a recorded night).
- Accessibility: custom actions on each capsule ("Bedtime/Wake up 15 minutes earlier/later"); the thread region has a content description naming the focus day and its sleep.

## Data and logic

- Reuse `wheelState(...)`, `WheelDay`, `DayNight`, `moveStart`, `moveEnd`, `adjustTimes`, `saveNight`, `energyAt`, `energyMarkers`, `dayLabel`. Add a `ThreadViewModel` only if its flow differs; otherwise reuse `WheelViewModel`.
- New pure functions with JVM tests: `threadY(windowStart, instant, dpPerHour)` and its inverse, `threadHalfWidth(level)`, `focusOffset(scrollDp, viewportDp, dpPerHour)` (day index under the upper third, clamped to -7..2), and the hour tick list.

## Constraints

- minSdk 28, Compose only, no new dependencies. Smooth scrolling at 60 fps.
- Reuses the dark theme, Roboto Flex and the press-morph buttons already in the app.

## Left to the builder

Exact pixel sizes, bead label placement collisions near the capsule, thread gradient details, the size at which the duration text fits inside a capsule.

## Open risks

- Label collisions where a bead, a badge and a day tag fall close together (the mock overlaps the day tag and the 23:30 badge): offset them horizontally in the build.
- Ten days of continuous drawing: if scrolling drops frames, draw only the visible range using the scroll offset.
