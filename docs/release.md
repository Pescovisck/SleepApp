# Releasing Rhythm on Google Play

Publishing is the only way onto a phone that blocks APK installs. Steps in order.

## 0. Before the first upload
- [ ] Confirm the app ID `com.sleepapp.rhythm` (`app/build.gradle.kts`). **It cannot change after the first upload.**
- [ ] Push this repo to GitHub and check `PRIVACY.md` is reachable at
      `https://github.com/Pescovisck/SleepApp/blob/main/PRIVACY.md` (the Play listing needs a public privacy URL).

## 1. Play Console account
- [ ] Register at play.google.com/console as a **personal** developer. One-time fee of about $25 (no recurring charge; open source makes no difference).
- [ ] Complete identity verification.
- [ ] Note: new personal accounts must run a **closed test with at least 12 testers for 14 days in a row** before they can publish publicly. Internal testing (below) has no such wait. Check Google's current rules when registering.

## 2. Create the upload key (keep it secret, back it up)
```powershell
keytool -genkey -v -keystore rhythm-upload.jks -keyalg RSA -keysize 2048 -validity 10000 -alias rhythm
```
Never commit `*.jks`. Build the signed bundle with:
```powershell
$env:RHYTHM_KEYSTORE="C:\path\to\rhythm-upload.jks"; $env:RHYTHM_KEYSTORE_PASSWORD="..."
$env:RHYTHM_KEY_ALIAS="rhythm"; $env:RHYTHM_KEY_PASSWORD="..."
.\gradlew.bat bundleRelease
```
Output: `app/build/outputs/bundle/release/app-release.aab`. Raise `versionCode` for every upload.

## 3. Play Console forms
- [ ] Store listing: text is in `fastlane/metadata/android/en-US/`. Needs a 512x512 icon, a 1024x500 feature graphic and at least 2 phone screenshots (take them from the app on your phone).
- [ ] Privacy policy URL (step 0).
- [ ] **Health apps declaration** and the Health Connect permission declaration: the app writes sleep sessions only (`WRITE_SLEEP`), no reads.
- [ ] **Foreground service declaration** (`specialUse`): "Detects when the user falls asleep and wakes up from phone signals (screen, motion, light) and saves the night to Health Connect." Record a short video of the app running if Play asks.
- [ ] Data safety form: no data collected or shared; data stays on device; writes to Health Connect at the user's request.
- [ ] Content rating questionnaire, target audience (adults), "not a medical device".

## 4. Get it onto your own phone first (no review wait)
- [ ] Testing > Internal testing > create a release, upload the `.aab`, add your Google account under testers.
- [ ] Open the opt-in link on your phone and install from Play.
- [ ] Then start the 12-tester / 14-day closed test in parallel for the public release.

## 5. Real-phone checklist (cannot be verified by the automated tests)
- [ ] Onboarding: bedtime, Health Connect permission, notification permission and battery settings all work, and the work-managed phone does not block any of them.
- [ ] Home timeline: drag the top and bottom edges of last night (snaps to 15 min), and the new times appear in Google Health. On a fresh install the dashed "Drag to add last night" block can be dragged to create a night.
- [ ] One real night, phone on the side table: a session starts about when you fall asleep and stops when you pick the phone up. Export the signal log from Settings and check it if the times are off. Tune `MOVING_STD` and `DARK_LUX` in `SignalSampler` and `DetectorConfig` in `SleepDetector`.
- [ ] Wheel style (Settings > Home style): turn the circle round once, release, and it settles on the next day; drag both sleep handles on the circle and the wake handle under the curve; switch back to Timeline and the same night is shown.
- [ ] Thread style (Settings > Home style): scroll back a few days and forward to tomorrow, drag a capsule's top and bottom handles, tap a capsule for exact times, and "Back to now" returns to the present.
- [ ] Battery drain overnight is small (check Settings > Battery).
- [ ] Restart the phone mid-evening: tracking resumes (notification returns).
- [ ] Turn Health Connect permission off, sleep a night, turn it back on: the night appears in Health Connect once.
