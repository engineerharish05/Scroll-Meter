# Security policy

ScrollMeter is a free, open source digital wellbeing app. It has no internet permission and keeps all data on your phone, but security reports are still welcome.

## Supported versions

Only the latest release gets security fixes. Please update to the [latest release](https://github.com/engineerharish05/Scroll-Meter/releases/latest) before reporting.

| Version | Supported |
| --- | --- |
| Latest release (1.0.x) | Yes |
| Older releases | No |

## Report a vulnerability

Please do not open a public issue for a security problem.

- Use [GitHub private vulnerability reporting](https://github.com/engineerharish05/Scroll-Meter/security/advisories/new) (Security tab, then **Report a vulnerability**), or
- email **rishinnovations@gmail.com** with the subject "ScrollMeter security".

Include what you found, the steps to reproduce it, the app version and your Android version. Screenshots or a short screen recording help.

## What to expect

- A reply within 7 days.
- A fix or a clear plan within 30 days for confirmed issues, sooner for serious ones.
- Credit in the release notes if you want it.

ScrollMeter is built by one person, so these are best efforts, not guarantees.

## What counts

Examples of things to report:

- The app making a network connection, or any build that asks for the internet permission
- Data leaving the phone, or readable by another app
- The accessibility service being abused, or reading or storing more than the counts it needs
- Leaked signing keys or secrets in the repo or workflows
- Problems in the release build or the GitHub Actions workflows

Not security issues: Reels or Shorts not being counted after an Instagram or YouTube update (please open a normal [bug report](.github/ISSUE_TEMPLATE/bug_report.md)), and anything that needs a rooted phone or physical access to an unlocked phone.

## How the app limits risk

- No internet permission. CI fails the build if it appears.
- The accessibility service only reads the Instagram and YouTube screens to count Reels, Shorts and scrolls. It does not store what you watch, type or see.
- Data is stored locally and you can export or delete it in the app. See the [privacy policy](docs/PRIVACY.md).
- Release builds are signed, and the signing key is never stored in the repo.
