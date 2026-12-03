# Play Console answers for ScrollMeter (keep in sync with the code)

**Package name:** com.rishinnovations.scrollmeter (permanent once uploaded)
**Privacy policy URL:** host PRIVACY_POLICY.md publicly (GitHub Pages: Settings > Pages, then use that URL). Add your real email first.

## AccessibilityService declaration (NOT an accessibility tool: do not set isAccessibilityTool)
- Core functionality: detect when a short-video feed is shown to count videos and, if the user enables it, show a pause screen over the feed.
- Data accessed: foreground app package, view IDs, scroll events, selected tab labels (Reels/Shorts). Not stored beyond counts; password fields skipped.
- Data shared: none. No network use.
- Prominent disclosure: in-app dialog `AccessibilityDisclosureDialog` shown before opening Accessibility settings (both entry points).
- Add a short demo video (screen recording) showing the disclosure, consent, and feature, since Play asks for one.

## Other permissions
- SYSTEM_ALERT_WINDOW: floating counter + pause screen. Explain in the listing.
- PACKAGE_USAGE_STATS: optional foreground detection. Needs a declaration of core purpose.
- FOREGROUND_SERVICE_SPECIAL_USE: declare the subtype text from the manifest.

## Data safety form
- Data collected: none. Data shared: none. Data processed on device only. Encrypted in transit: not applicable (no network). Users can request deletion: uninstall.
- If you later add Play Billing, purchase data is handled by Google Play.

## Store listing honesty
Describe it as a wellbeing/self-monitoring app. Don't use the word "accessibility tool" and don't claim affiliation with Instagram/YouTube/Facebook (use the names only descriptively).
