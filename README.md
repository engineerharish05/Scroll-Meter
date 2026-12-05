# ScrollMeter

A digital wellbeing app for Android 14+ that counts Reels and Shorts. Native Kotlin and Jetpack Compose.
No account, no internet permission, counts stay on the phone. Free and open source, GPL-3.0.

## What is in the app

- Reel, Short and scroll counting in Instagram and YouTube, watch time and an estimate of data used
- Analytics for day, week and month, with busiest hours
- Daily, hourly and session limits with cooldown; cover the Reels or Shorts button, go back, or both
- A draggable floating counter
- Limit streaks, a calendar, six badges and shareable PNG or JPG cards
- Two home screen widgets, CSV and JSON export, delete all data
- Light, dark and system themes

CI runs the unit tests, lint and screen tests on Android 14, 15 and 16 emulators. Detection depends on
view ids inside Instagram and YouTube, which change with their updates and must be checked on real phones.

## Install the test APK

1. Open the Actions tab, pick the latest "Build and test APK" run and download `ScrollMeter-debug-apk`.
2. Unzip it and install `app-debug.apk`.
3. If accessibility is greyed out: App info, three dots, Allow restricted settings.
4. Turn on ScrollMeter in Accessibility settings.

Debug builds from different runs can have different signing keys. If an update will not install,
uninstall the old build first.

## Build

`gradle :domain:test :app:assembleDebug` with JDK 17, Gradle 8.13 and the Android SDK.

## Credits

Player view ids come from [Nudge](https://github.com/astraedus/nudge) (GPL-3.0).

Bug reports: rishinnovations@gmail.com
