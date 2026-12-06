# Architecture

| Module | Purpose |
|---|---|
| `domain` | Pure Kotlin: limits, streaks, badges, usage maths. Unit tested, no Android code. |
| `app` | Android app (Kotlin, Jetpack Compose, minSdk 34). |

Main parts of `app`:

- `service/ReelService` is the AccessibilityService. It detects Reels and Shorts, runs a one second ticker, enforces limits, shows overlays and sends notifications.
- `service/Overlays` draws the floating counter, the cover and the block screen as plain views.
- `data/Repo` and `data/Prefs` keep usage in SQLite and settings in SharedPreferences.
- `widget/` draws the home screen widgets as bitmaps.
- `share/ShareCard` draws the PNG and JPG share cards.
- `ui/` holds the Compose screens, a small neubrutalism kit and state based navigation.

Design: neubrutalism, Space Grotesk, hard shadows, orange, blue, yellow and cream.
