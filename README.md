# ScrollMeter

A digital wellbeing app for Android 14+ that counts Reels and Shorts. Native Kotlin and Jetpack Compose.
No account, no internet permission, counts stay on the phone. Free and open source, GPL-3.0.

## Status: Phase 0, detection test

This build only proves that detection works: it counts reels and scrolls in Instagram and YouTube
and keeps a log of view ids for tuning. Limits, blocking, streaks, rewards and widgets are not built yet.

## Install the test APK

1. Open the Actions tab, pick the latest "Build test APK" run and download `ScrollMeter-debug-apk`.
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
