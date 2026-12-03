<div align="center">

# Scroll Meter

### Take control of your short-form screen time.

A native Android digital-wellbeing tool that helps you notice, measure, and manage the time you spend watching Reels and Shorts.

[**Get the app**](https://github.com/engineerharish05/Scroll-Meter/releases) · [Report a bug](https://github.com/engineerharish05/Scroll-Meter/issues/new) · [Source code](https://github.com/engineerharish05/Scroll-Meter)

</div>

---

## Overview

Scroll Meter is designed to make short-form scrolling more intentional. It tracks supported short-video experiences and offers tools to set limits, build healthier habits, and reduce unwanted scrolling—without replacing the social apps you already use.

## Features

- **Short-form tracking** — track supported Reels and Shorts experiences across Instagram, YouTube, and Facebook.
- **Floating counter** — keep your scroll count visible while using supported apps.
- **Usage limits** — set a personal boundary for your short-form sessions.
- **Feed-only blocking** — use the blocker designed to restrict short-form feeds while keeping the rest of a supported app usable.
- **Detox timers** — take intentional breaks from scrolling.
- **Streaks and progress** — monitor consistency and review your usage patterns.
- **Native Android experience** — built with Kotlin and Jetpack Compose.

> Feature availability and detection accuracy can vary by app version, Android version, and accessibility settings.

## Screenshots

Screenshots will be added as the interface and release assets are finalized.

## Download

Scroll Meter is distributed through GitHub Releases.

1. Open [Releases](https://github.com/engineerharish05/Scroll-Meter/releases).
2. Download the APK attached to the latest release.
3. Open the APK on your Android device.
4. If Android asks, allow your browser or file manager to install apps for this installation.
5. Review the requested permissions before enabling them.

**Note:** Android may show a warning for APKs installed outside Google Play. Download builds only from this repository's official Releases page and review the source code.

## Permissions

Scroll Meter uses Android capabilities that are important to its core features:

| Capability | Why it is used |
| --- | --- |
| Accessibility service | Detect supported short-form feed activity and enable feed-focused blocking. |
| Usage access | Observe app usage needed for tracking. |
| Display over other apps | Show the floating counter or overlay controls. |
| Notifications | Provide relevant app notifications and foreground-service information. |
| Boot completed | Support configured behavior after the device restarts. |

Only enable permissions needed for the features you choose to use. Android settings and permission labels may differ by device manufacturer.

## Build from source

### Requirements

- Android Studio
- JDK compatible with the Gradle project
- Android SDK configured for the project

### Steps

1. Clone this repository:
   ```bash
   git clone https://github.com/engineerharish05/Scroll-Meter.git
   ```
2. Open the project in Android Studio.
3. Allow Gradle to sync.
4. Select the app configuration.
5. Build and run on an Android device or emulator.

For CI builds, use the repository's [Build APK workflow](https://github.com/engineerharish05/Scroll-Meter/actions/workflows/build-apk.yml).

## Project status

Scroll Meter is actively being improved. Issues may occur because supported social apps can change their UI or accessibility structure. Please include your device model, Android version, and the affected app version when reporting a detection or blocking issue.

## Contributing

Bug reports, reproducible issue details, and thoughtful improvements are welcome. See [CONTRIBUTING.md](CONTRIBUTING.md) before submitting a change.

## Security

Please do not publish exploit details, credentials, signing keys, or private user data in public issues. See [SECURITY.md](SECURITY.md) for responsible reporting guidance.

## Disclaimer

Scroll Meter is an independent project. It is not affiliated with, endorsed by, or sponsored by Instagram, YouTube, Facebook, Meta, or Google. Product names and trademarks belong to their respective owners.

---

<div align="center">

Built by **Harish P** · [GitHub](https://github.com/engineerharish05)

</div>
