<p align="center"><img src="docs/images/banner.png" alt="ScrollMeter: take your time back" width="100%"></p>

<p align="center">
  <a href="https://github.com/engineerharish05/Scroll-Meter/actions"><img alt="Build" src="https://img.shields.io/badge/build-GitHub%20Actions-FF5206?style=for-the-badge&labelColor=010100"></a>
  <img alt="Android 14+" src="https://img.shields.io/badge/Android-14%2B-1CAD68?style=for-the-badge&labelColor=010100">
  <img alt="License GPL-3.0" src="https://img.shields.io/badge/license-GPL--3.0-FEC207?style=for-the-badge&labelColor=010100">
  <img alt="No internet permission" src="https://img.shields.io/badge/internet-none-1B70ED?style=for-the-badge&labelColor=010100">
</p>

**ScrollMeter** is a free, open source digital wellbeing app for Android 14 and newer. It counts the Instagram Reels
and YouTube Shorts you scroll, lets you set limits, and rewards you with streaks and badges when you stay under them.

No account. No ads. No tracking. The app has no internet permission, so your counts never leave your phone.

## Download

Get the signed APK from the [latest release](https://github.com/engineerharish05/Scroll-Meter/releases/latest) and install it on Android 14 or newer.

1. Download `ScrollMeter-<version>.apk` on your phone.
2. Open it and allow installs from your browser or file manager if Android asks.
3. Open ScrollMeter and follow the setup. It asks you to turn on the accessibility service, which is how it counts.

If Play Protect warns you, choose **More details**, then **Install anyway**. The app is open source and you can read the code here.


## Features

| | |
|---|---|
| **Counting** | Reels and Shorts, plus every scroll anywhere inside Instagram and YouTube, watch time and an estimate of data used |
| **Analytics** | Day, week and month charts, split by app, with your busiest hours |
| **Limits** | Daily, hourly and per session limits with a cooldown. Save them once a day, they stay locked until the daily reset |
| **Blocking** | Cover the Reels or Shorts button, go back automatically, or both |
| **Floating counter** | A small draggable counter over the video, size and opacity are yours to set |
| **Streaks and badges** | Limit streaks, a calendar, and Bronze, Silver, Diamond, Ruby, Emerald and Gold badges |
| **Share cards** | Export your streak as a PNG or JPG |
| **Widgets** | Four home screen widgets: streak (small and wide), dashboard (medium and large) |
| **Your data** | CSV and JSON export, delete everything in one tap |
| **Themes** | Light (default), dark and system, with accent colours |

## Screens

<p align="center">
  <img src="docs/images/screens/onboarding.png" width="22%" alt="Welcome">
  <img src="docs/images/screens/home.png" width="22%" alt="Home">
  <img src="docs/images/screens/analytics.png" width="22%" alt="Analytics">
  <img src="docs/images/screens/limits.png" width="22%" alt="Limits">
</p>
<p align="center">
  <img src="docs/images/screens/rewards.png" width="22%" alt="Rewards">
  <img src="docs/images/screens/settings.png" width="22%" alt="Settings">
  <img src="docs/images/screens/widgets-dashboard.png" width="22%" alt="Widgets">
  <img src="docs/images/screens/overlay.png" width="22%" alt="Floating counter">
</p>

## Install

1. Open the [Actions tab](https://github.com/engineerharish05/Scroll-Meter/actions), choose the latest **Build and test APK** run and download `ScrollMeter-debug-apk`.
2. Unzip it and install `app-debug.apk`.
3. If accessibility is greyed out: App info, three dots, **Allow restricted settings**.
4. Turn on ScrollMeter in Accessibility settings.

Debug builds from different runs can use different signing keys. If an update will not install, uninstall the old build first.

## How it works

ScrollMeter uses an Android Accessibility Service to read the screen layout of Instagram and YouTube and count Reels and Shorts.
It reads nothing else, stores everything in a local database, and has no network access.
Read the [privacy policy](docs/PRIVACY.md) and the [architecture notes](docs/ARCHITECTURE.md).

Detection depends on view ids inside Instagram and YouTube. They change with app updates, so it needs checking on real phones.
Please [report](.github/ISSUE_TEMPLATE/bug_report.md) anything that stops counting.

## Build

Needs JDK 17, Gradle 8.13 and the Android SDK.

```bash
./gradlew :domain:test :app:assembleDebug
```

The default branch `main` holds the app. To publish a signed release, open the Actions tab, run **Scheduled release build (APK and AAB)**,
and it attaches the APK and AAB to a new GitHub release. Setup for the signing secrets is in [docs/RELEASING.md](docs/RELEASING.md).

The `domain` module is plain Kotlin (counting, limits, streaks, badges) and has unit tests. The `app` module is Jetpack Compose.
GitHub Actions runs the tests, lint and screen tests on Android 14, 15 and 16 emulators for every push.

## Project layout

```
app/       Android app: UI (Compose), accessibility service, widgets, overlays, storage
domain/    Pure Kotlin logic with unit tests
docs/      Privacy policy, architecture notes, images
.github/   CI workflow, issue templates
```

## Support

ScrollMeter is free. If it helps you, you can [buy me a coffee](https://buymeacoffee.com/engineerharish).
Bug reports and ideas: rishinnovations@gmail.com or open an issue. See [CONTRIBUTING](CONTRIBUTING.md).

## Credits

Player view ids come from [Nudge](https://github.com/astraedus/nudge) (GPL-3.0). Typeface: Space Grotesk (SIL OFL).

## License

[GPL-3.0](LICENSE). Made by Harish P.
