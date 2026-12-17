# SleepApp: design

Date: 2026-12-17. Status: approved by the owner on 2026-12-17 (usual bedtime asked at first launch, no fixed default window).

## Intent and why

An open-source, free, ad-free Android sleep app that gives the "Rise experience" and saves the data to Health Connect, so it appears in Google Health beside exercise data.

The owner's current situation:
- **Rise** tracks well. The phone sits on the side table, and sessions start and stop at about the right times with no input. It also gives a daily energy rhythm and a sleep-debt figure. It does not write to Health Connect.
- **Sleep for Android** writes to Health Connect but does not stop on its own. The owner has to tap Save on waking, forgets, and sessions run on for hours.

The owner can't sideload APKs (employer restriction), so the app must be distributed through Google Play. They chose to open-source it and publish it for everyone.

## Goals

1. **Automatic sessions.** Sleep starts and ends with no taps and no wearable. The phone stays on the side table.
2. **Health Connect.** Every night is saved as a sleep session that Google Health can read.
3. **Sleep debt.** A rolling figure, shown on the home screen.
4. **Energy rhythm.** A curve of highs and lows across the day, based on the wake-up time and the debt.
5. **Distributable.** Passes Play review (health data declaration, privacy policy). Reaches the owner's phone first through Play internal testing.

## Non-goals (v1)

- iOS, wearables, smart alarm, sleep stages, snoring or sleep-talking audio.
- Accounts, cloud sync, analytics, ads, in-app purchases.
- Reading other apps' Health Connect data. Reading back its own records (to avoid duplicates after a reinstall) is the only exception.

## Anti-goals (failure even if it technically works)

- A session that runs on for hours after waking (the problem with the current app).
- Daytime idle phone time recorded as sleep.
- Any data leaving the device.
- Microphone permission. It would add a privacy review and battery cost.

## Approaches considered

- **A. Phone-behavior signals (chosen by the owner).** Screen off, charging, phone still, dark room. No microphone, low battery cost, closest to Rise. Weakness: cannot tell lying awake from sleeping, so a one-tap correction is needed.
- **B. Google's Sleep API.** Ready-made estimate, but opaque and not tunable, and its long-term support needs checking. Kept as a possible later signal.
- **C. Microphone and sound.** Potentially more accurate, but heavy on battery and on Play privacy review. Deferred.

## Design

**Platform (my calls):** native Android in Kotlin with Jetpack Compose, minimum Android 9 (Health Connect is built in from Android 14 and is a Play-installable app before that). Apache 2.0 licence, public GitHub repo. All data stored on the device.

**Detection.** Sleep is inferred from: screen off, phone still, room dark, no interaction, and (as a supporting signal only) charging. Detection is active only in a night window around the user's usual bedtime, so it does not run all day. At first launch the app asks "What time do you usually go to bed?" and starts the window from that answer (a few hours either side, my call). It then adjusts the window from the nights it records, and the user can change the time in settings. A session starts after a sustained quiet stretch and ends when the phone is picked up, the screen is turned on and used, or the room gets light in the morning. The session start is set back to when the quiet stretch began, not when it was confirmed. A hard maximum session length stops runaway sessions.

**Corrections.** A morning notification shows last night's times with a one-tap edit. If the owner says "I couldn't sleep", the start moves later. A manual "I'm going to sleep now" and "I'm up" are available as overrides.

**Health Connect.** Each finished night is written as one sleep session (start, end, no stages). Records are tied to the app's own ID so edits replace the earlier record and a reinstall does not duplicate nights.

**Home screen.**
```
 Last night      7h 12m    23:20 to 06:32
 Sleep debt      2h 05m    (last 14 nights)
 Today's energy  [curve across the day, "now" marker]
                 peak ~10:00   dip ~14:30   second wind ~18:00
```

**Sleep debt.** Rolling 14 nights. Each night adds max(0, need minus actual). The sleep need starts at 8h and the owner can change it. (My call; Rise's exact method is not public.)

**Energy curve.** Anchored on the wake-up time, with a short groggy start, a morning peak a few hours after waking, an afternoon dip, an evening second wind and a wind-down. The amplitude shrinks as debt grows. (My call: an approximation based on general circadian research, not Rise's proprietary model.)

## Constraints

- Distribution is through Google Play only. Registration is a one-time fee of about $25, with no recurring charge. New personal accounts need a closed test with at least 12 testers for 14 days before public release (verify current rules when registering). Internal testing (up to 100 listed accounts, no review) is the route to the owner's phone first.
- Play requires a health data declaration and a privacy policy for Health Connect permissions.
- Android limits background work, so the night-window design has to survive battery optimisation and a phone restart, tested on the owner's real phone.
- The owner's phone is managed by an employer. Whether it blocks any needed permissions is not known until tried.

## Left to the builder

Exact thresholds and timings for detection, how to keep it alive in the background (foreground service or alternatives), the storage format, the visual design, and the release checklist.

## Risks

- **Detection accuracy** is the main risk and can only be judged over real nights. Plan for a debug log of signals per night so thresholds can be tuned.
- **Play account timeline.** The 14-day closed test could delay public release. It does not delay the owner's own use through internal testing.
