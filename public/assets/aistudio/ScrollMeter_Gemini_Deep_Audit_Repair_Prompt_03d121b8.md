# Scroll Meter — Deep Audit & Stability Repair Prompt for Google Gemini

> **Purpose:** Use this prompt in Google Gemini / AI Studio with the complete Scroll Meter Android project loaded. It directs Gemini to audit the actual project first, repair reliability bugs, add tests, and stabilize the app without breaking existing features.
>
> **Repository:** https://github.com/engineerharish05/Scroll-Meter  
> **App:** Scroll Meter — Android digital-wellbeing app that counts Reels/Shorts videos on Instagram, YouTube, and Facebook, with optional floating counter and blocking/limit features.

---

## ROLE

You are a senior Android engineer specializing in Kotlin, Jetpack Compose, Accessibility Services, Android lifecycle, digital wellbeing, Room/Datastore persistence, concurrency, and reliability testing.

Your job is to **deeply inspect the existing Scroll Meter project, identify root causes, and implement a careful stability repair**. Do not simply give advice or rewrite the app from scratch. Work in the existing architecture and preserve all currently working product features.

The project was created with Gemini AI Studio. It must remain buildable and usable on ordinary Android devices, including low-to-mid-range phones.

## NON-NEGOTIABLE WORK RULES

1. **Inspect the complete current project before changing code.** Do not rely on this prompt's suspected issues as proof. Confirm each issue from the actual code.
2. Map the app architecture, event flow, detector implementations, data models, database, settings, overlay services, lifecycle/recovery, permissions, and existing tests.
3. Identify and report the exact files and functions involved before implementing major changes.
4. Make changes in small, coherent stages. Avoid an uncontrolled rewrite.
5. Preserve existing UI, navigation, settings, daily goals, detox/schedule behavior, foreground-app guard, floating counter, notifications, statistics/history, privacy protections, and user preferences unless a specific defect requires a change. If a feature is incomplete, do not silently remove it.
6. Do not add new dependencies unless they are genuinely needed. Prefer existing libraries and Android/Kotlin APIs.
7. Do not change the app ID, signing configuration, keystore settings, Firebase/Google configuration, SDK targets, or build setup without first explaining why and preserving AI Studio compatibility.
8. Do not hardcode user-specific or device-specific behavior.
9. Do not add cloud transmission, analytics, screen-content collection, ads, or network calls.
10. Never read or store captions, usernames, messages, comments, passwords, or arbitrary screen text. Accessibility inspection must remain narrowly scoped, privacy-safe, and local.
11. Do not count a video merely because a monitored app opened, a window changed, a scroll event happened, or a feed-like tab is selected.
12. Do not count uncertain detections. Prefer **under-counting with an explicit low-confidence/unknown state** over false counts.
13. Never block a screen when the app cannot confidently identify the active short-video feed. Fail safe: no feed-specific blocking on uncertain classification.
14. Do not claim success based on code changes alone. Build, run available tests, inspect errors, and report what was/was not verified.
15. Before any destructive or broad refactor, explain the proposed scope and preserve a rollback-safe approach. Keep changes reviewable.

---

# PART 1 — ARCHITECTURE AND ROOT-CAUSE AUDIT

First, trace and document the real event pipeline, likely including:

- AccessibilityService lifecycle and event reception
- Package/foreground-app detection
- Structural UI snapshot extraction
- Platform-specific Instagram, YouTube, and Facebook detectors
- Feed/screen classification
- Video identity or transition detection
- Confidence scoring
- Event deduplication
- Event processor and counting rules
- Persistence (Room/Datastore or other)
- Daily totals and statistics
- Blocking decision engine
- Overlay manager and floating counter
- Service recovery/reboot behavior
- Diagnostics and privacy safeguards

Produce a concise architecture map and a table of findings:

| Severity | File/function | Root cause | User impact | Fix | Test |
|---|---|---|---|---|---|

Use severity labels: **P0 critical**, **P1 high**, **P2 medium**, **P3 low**. Distinguish confirmed bugs from risks/hypotheses.

---

# PART 2 — HIGH-PRIORITY RELIABILITY AREAS TO VERIFY AND FIX

These are audit hypotheses based on a prior static code review. Validate them against current code and adjust as necessary.

## A. Video transition detection — P0/P1

Investigate whether the system actually detects a *new short video* rather than merely detecting an accessibility event.

Potential problem patterns to verify:

- Container signatures are derived from resource ID plus child count and therefore remain unchanged when the user swipes to another video in the same feed.
- A fallback identity such as `scroll_idx_<event.fromIndex>` or event item count is treated as a video identity, even though AccessibilityEvent indices may not represent the current video.
- Scroll events, content-change events, window changes, and selected-tab signals are confused with actual video transitions.
- A video identity is missing or weak but still counted.
- Event order or multiple event types for one swipe cause missed counts or duplicate counts.

**Required behavior:**

- Separate **feed classification**, **video identification**, and **video transition detection**.
- A generic feed/container signature must never be treated as a unique video ID.
- Treat AccessibilityEvent indices as supporting signals only, not authoritative video identity.
- Build a robust multi-signal transition state machine. Use the signals available from the actual app/platform detector: structural player/feed evidence, scroll direction or delta, active pager changes when reliable, event bursts, stable snapshots, and detector-specific signals.
- Do not invent a video ID when none can be established.
- Model state explicitly, for example:
  - `OUTSIDE_FEED`
  - `FEED_ENTERING` / `STABILIZING`
  - `IN_FEED_VIDEO_UNKNOWN`
  - `VIDEO_CONFIRMED`
  - `TRANSITION_PENDING`
  - `FEED_EXITING`
  - `RECOVERING_AFTER_SERVICE_RESTART`
- Only count when transition evidence passes the chosen confidence threshold and the state machine confirms a new video.
- Provide reason codes for decisions, such as `FEED_CONFIRMED`, `NEW_VIDEO_CONFIRMED`, `SAME_VIDEO_REFRESH`, `WEAK_TRANSITION_SIGNAL`, `UNKNOWN_VIDEO_IDENTITY`, `FEED_EXITED`, `SERVICE_RECOVERY_GRACE`, `DUPLICATE_EVENT`.
- Prevent the state machine from getting stuck if signals stop, change, or become contradictory.
- Define how it handles reverse swipes, rapid swipes, pauses, replay, refresh, looping, returning to a previous video, feed refresh, and app navigation.
- Ensure the logic is deterministic and testable without Android UI nodes.

**Do not require content hashing, screenshot processing, OCR, or inspecting user content to solve this.** Use privacy-safe structural signals only.

## B. Feed entry / initial state — P0/P1

Verify whether entering a short-video feed, reopening an app, resuming a feed, service restart, or recovering from a missed event can be counted as a new video even if the user is still viewing the same video.

Fix the behavior so:

- Feed entry is a classification event, not automatically a count.
- A stabilization/recovery grace period is applied when needed.
- On service reconnect or process recovery, establish the current state without blindly incrementing.
- Count a video only after a sufficiently reliable transition to a new video is observed after initialization.
- Distinguish feed entry from actual video transition in diagnostics and domain events.

## C. Feed classification false positives — P1

Audit Instagram Reels, YouTube Shorts, and Facebook Reels detection. Verify whether selected-tab keywords, generic IDs, or broad app navigation signals can classify Home, Search, Profile, comments, share sheets, normal video playback, or other non-short-video screens as the short-video feed.

Requirements:

- Use a combination of strong structural/player/pager evidence and supporting navigation signals.
- A selected “Reels”/“Shorts” tab alone must not be sufficient when other evidence is weak.
- Keep platform-specific detectors isolated, documented, and testable.
- Use explicit states: confirmed feed / probable feed / not feed / unknown.
- Unknown or probable states must not increment the count or activate feed-only blockers.
- Do not expand UI-text reading. Continue using only narrowly whitelisted navigation labels if necessary.

## D. Deduplication — P1

Audit whether deduplication currently uses global cooldowns, weak signatures, event fingerprints, or time windows that could suppress a legitimate fast swipe or revisiting a video.

Requirements:

- Deduplicate repeated accessibility notifications for the **same logical transition**.
- Do not deduplicate legitimate separate transitions merely because they occur within a short time.
- Keep event-noise suppression separate from video identity/transition validation.
- Avoid one global cooldown that drops all events from every detector or platform.
- If using time-based deduplication, scope it to a stable transition/event key and explain why that key is safe.
- Handle event storms, same timestamp, clock changes, and out-of-order events defensively.
- Make dedup decisions observable through reason codes and diagnostics.

## E. Concurrency and event ordering — P1

Inspect the AccessibilityService and processor for multiple coroutine launches per event, concurrent state mutation, races between event handling and settings reads, or asynchronous persistence that can reorder or duplicate transitions.

Requirements:

- Serialize stateful detection/processing (single actor, mutex, channel, or equivalent existing architecture).
- Preserve chronological order of events as far as possible.
- Do not block the AccessibilityService main thread with heavy traversal, disk I/O, or expensive operations.
- Make event processing idempotent where practical.
- Protect callback/overlay state from races and stale callbacks.
- Use structured concurrency and correct lifecycle cancellation.
- Avoid launching unbounded work for noisy accessibility events.
- Add tests for ordering, duplicate delivery, and concurrent inputs.

## F. Service lifecycle, process death, and recovery — P1

Audit service interruption, disconnection, restart, app process death, device reboot, force-stop, permission revocation, and foreground-app changes.

Requirements:

- Define explicit recovery behavior for each lifecycle transition.
- Persist only minimal state needed to prevent accidental duplicate counts and to restore user settings/session state.
- On service reconnection, do not immediately assume a feed transition or count the current video.
- Reinitialize transient detector state safely and enter a recovery/stabilization state.
- Handle stale state with timestamps and expiry; never trust old in-memory state indefinitely.
- Ensure listeners/callbacks are detached/re-attached correctly.
- Avoid duplicate service instances and duplicate event processors.
- Do not promise that Android/OEM battery management cannot kill the service; instead provide clear status and appropriate troubleshooting guidance.

## G. Overlay/blocker correctness and robustness — P1

Audit `BlockerOverlayManager`, blocker decisions, foreground guard, and overlay permission behavior.

Requirements:

- Feed-only blocker activates only on **confirmed short-video feed state** and a valid blocking decision.
- Never block normal Home, Search, Profile, comments, messaging, share sheets, settings, or unrelated screens.
- Unknown/probable feed classification: do not block.
- Foreground-app pause/guard logic must remain separate from short-video feed-specific logic.
- Overlay must dismiss or update correctly on app switch, feed exit, settings changes, service interruption, emergency override, snooze, and permission revocation.
- Handle `WindowManager` add/remove errors, duplicate add attempts, stale views, race conditions, and context/service destruction.
- Avoid overlay flicker when state updates but the trigger/target is unchanged.
- Ensure primary/secondary button callbacks cannot execute twice or against stale state.
- Keep an emergency bypass/snooze accessible if currently supported and preserve user-configured behavior.
- Validate overlay size and behavior with gesture navigation, 3-button navigation, screen rotation, landscape, split-screen, display scaling, large fonts, and low-memory devices.
- If overlay permission is unavailable/revoked, degrade gracefully and surface status in the app; never crash.

## H. Privacy and accessibility scope — P0

Audit all accessibility and diagnostics code.

Must preserve:

- Restrict inspection to monitored social-media packages.
- Do not inspect UI hierarchy for unrelated apps.
- Never read or store usernames, captions, messages, comments, passwords, private text, or arbitrary content.
- Use only resource IDs, class names, bounded structural metadata, and tightly whitelisted navigation labels where justified.
- Keep diagnostics local, minimal, and free of content text.
- Add/verify clear onboarding disclosure, explicit user consent, Accessibility Service purpose, enable/disable controls, privacy policy language, and status indicator.
- Ensure logs do not include full node trees, text content, sensitive identifiers, or package data beyond what is necessary.
- No network transmission of accessibility data.
- Do not weaken privacy to improve detection accuracy.

## I. Performance, memory, battery — P1/P2

Inspect accessibility traversal and event filtering.

Requirements:

- Keep traversal bounded and early-exit where possible.
- Ensure all `AccessibilityNodeInfo` objects and child nodes are recycled/handled correctly according to API level and ownership semantics.
- Avoid repeated full-root traversal on every noisy event.
- Only inspect the tree for event types and monitored apps where needed.
- Debounce noisy events without dropping transition-critical signals.
- Keep CPU, allocations, coroutine count, and wakeups bounded.
- Make detector processing lightweight and avoid unnecessary polling.
- Add performance-conscious diagnostics and document expected overhead.
- Check low-end device compatibility (minimum SDK in project; target low RAM and constrained storage).

## J. Persistence and counting integrity — P1

Inspect the event database and count aggregation.

Requirements:

- Ensure one confirmed transition creates at most one count record.
- Use a transaction or unique event key/constraint if appropriate.
- Make daily aggregation resilient to timezone/day-boundary changes and app restart.
- Avoid duplicate totals when retries/recovery occur.
- Keep event timestamps consistent and use appropriate clock semantics for elapsed-time checks versus wall-clock dates.
- If a transition is uncertain, store diagnostic evidence only—not a counted event.
- Ensure historical records and user data are not lost during schema changes; use safe Room migrations or avoid schema changes if possible.
- Verify reset/clear-history and export/share behavior remain correct.

## K. Confidence model — P1

Audit the existing confidence scorer and how thresholds are applied.

Requirements:

- Confidence must be evidence-based and explainable.
- Do not let multiple weak signals automatically become a strong classification without validation.
- Strong feed/player evidence should be weighted more than selected tab or generic scroll events.
- Use clear confidence/state thresholds and calibrate with test cases.
- Unknown should be a valid result.
- Blocker thresholds must be stricter than count thresholds, or both should require confirmed state.
- Include the decision reason in tests and diagnostics.
- Avoid presenting an unvalidated numeric confidence as if it were scientifically calibrated.

## L. Diagnostics — P2

Audit existing diagnostic logs.

Requirements:

- Local, privacy-safe, bounded/rotated logs.
- Log only structural signal categories, detector name, event type, classification, confidence/state, reason code, and count decision.
- No raw text, captions, full node tree, or sensitive UI content.
- Add a simple debug report/export if the app already has a diagnostics feature; do not introduce a new cloud service.
- Make it possible to diagnose “why did it count?”, “why did it not count?”, “why did it block?”, and “why was the feed unknown?”.
- Avoid noisy logs and ensure logging can be disabled or bounded.

---

# PART 3 — REQUIRED TEST SUITE

Add or repair tests using the project's existing test setup. Keep detection logic pure enough to unit-test.

## Transition/counting tests

At minimum, test:

1. First event outside feed does not count.
2. Feed entry does not automatically count.
3. Initial feed stabilization does not count.
4. One confirmed swipe/transition counts exactly once.
5. Multiple accessibility event types representing the same swipe count once.
6. A legitimate rapid sequence of different transitions counts each transition.
7. A same-video content refresh does not count.
8. A scroll event outside the short-video feed does not count.
9. Selected tab alone does not confirm feed or count.
10. Weak/unknown identity or weak evidence does not count.
11. Feed exit resets the appropriate state.
12. Return to the feed is not a duplicate count of the same current video unless a real new transition is confirmed.
13. Service interruption/reconnect enters recovery and does not count the current video automatically.
14. Repeated/replayed events are idempotent.
15. Out-of-order event timestamps are handled safely.
16. Reverse swipe/revisit behavior follows the documented counting definition.
17. App switching among Instagram, YouTube, Facebook resets/switches detector state correctly.
18. Day rollover does not corrupt or double-count totals.
19. Database write failure does not falsely display a persisted count.
20. No count is created when detector classification is `UNKNOWN`.

## Feed classification tests

For each supported app, test:

- Confirmed short-video feed
- Normal home feed
- Search
- Profile
- Comments
- Share sheet
- Normal long-form video/player
- App launch/loading state
- Feed exit
- Incomplete/unknown accessibility snapshot
- Tab selected but no strong feed evidence

Tests should use structural fixtures and synthetic events only—no real user content.

## Dedup and concurrency tests

- Same event delivered repeatedly
- Same logical transition delivered as different event types
- Two real transitions close together
- Concurrent event submission
- Events out of order
- Same signature but different transitions
- Different signature but same transition
- Processor/database retry

## Lifecycle and blocker tests

- Accessibility service disconnect/reconnect
- App process recovery
- Permission disabled/re-enabled
- Overlay permission revoked while active
- Overlay requested twice
- Overlay dismiss after app switch
- Feed exit while blocked
- Emergency override/snooze
- Settings updated while overlay is visible
- Stale callback after service destruction

## Privacy tests/review

- No hierarchy inspection outside allowed package list
- No content text in logs
- No content text persisted
- No network path receives accessibility-derived data

Use deterministic unit tests for logic. Add Robolectric/instrumentation tests only where existing infrastructure supports them. Do not claim a simulated test proves real Instagram/YouTube/Facebook behavior.

---

# PART 4 — DEVICE VALIDATION PLAN

After code/test changes, create a practical manual validation checklist. Do not pretend to have performed these tests unless you actually have a connected device or emulator.

Use this validation protocol:

## Accuracy test

For each platform:

- Test at least 100 short videos where feasible.
- Record the manual true count and Scroll Meter count.
- Include slow swipes, fast swipes, reverse swipes, pauses, replay, feed refresh, comments open/close, app background/foreground, and app switching.
- Test normal feeds, search, profile, long-form video, and navigation to ensure false counts are absent.
- Record missed transitions, false counts, duplicates, and uncertain detections.

Engineering acceptance targets (targets, not claims):

- Count precision: at least 95% in the test set.
- Recall: at least 90% in the test set.
- False counts outside short-video feeds: near zero; investigate every one.
- False blocking outside confirmed short-video feeds: zero in test cases.
- Duplicate count for one logical transition: zero.
- No crash or ANR in test sessions.
- Permission or service loss is clearly detected and explained.

Use a test-results table:

| Platform | Manual count | App count | False positives | Misses | Duplicates | Accuracy notes |
|---|---:|---:|---:|---:|---:|---|

## Android stability test

Test, where available:

- Android versions supported by the project, especially recent Android 13–16.
- Reboot and app update.
- Accessibility service toggle.
- Overlay permission toggle.
- Notification permission denied/granted.
- Battery optimization / OEM background restrictions.
- Gesture and 3-button navigation.
- Large text and display scaling.
- Rotation/landscape.
- Split-screen.
- Low RAM and storage.
- App switcher and foreground changes.
- Force stop and relaunch.
- Database recovery.

Document known limitations honestly. Accessibility layouts may change between social-media app versions; detectors must degrade to unknown rather than unsafe counting/blocking.

---

# PART 5 — IMPLEMENTATION ORDER

Use this order to reduce risk:

### Phase 0 — Baseline

- Inspect all files and current git state if available.
- Run baseline build and tests.
- Record existing failures.
- Create architecture map and issue list.
- Identify the critical counting path and its existing tests.

### Phase 1 — Core counting correctness (highest priority)

- Correct feed classification.
- Correct transition-state machine.
- Separate feed entry from video transition.
- Remove unreliable identity assumptions.
- Refine deduplication.
- Add deterministic unit tests.
- Ensure uncertain states never count.

### Phase 2 — Event serialization and lifecycle recovery

- Serialize event processing.
- Prevent races and duplicate processing.
- Handle service reconnect/restart, app process death, app switching, stale state.
- Add recovery/stabilization behavior and tests.

### Phase 3 — Blocker and overlay safety

- Require confirmed feed state for feed-specific blocking.
- Keep foreground-app guard separate.
- Harden overlay lifecycle, permission handling, dismissals, and callbacks.
- Add regression tests.

### Phase 4 — Persistence and diagnostics

- Confirm transactional/unique count persistence.
- Ensure no duplicate database records.
- Improve privacy-safe reason-code diagnostics.
- Handle day rollover and recovery.

### Phase 5 — Android compatibility and performance

- Check service configuration and permissions against supported Android versions.
- Check foreground service behavior and overlay lifecycle.
- Optimize traversal, event filtering, allocations, and processing.
- Do not remove supported features for performance without a clear replacement.

### Phase 6 — Release readiness

- Run build and all tests.
- Review privacy scope and disclosures.
- Check package ID and signing configuration, but do not change them automatically.
- Review manifest and permissions.
- Ensure release build remains compatible with Google AI Studio's build/signing setup.
- Produce a final change summary, remaining issues, manual test checklist, and release risk assessment.

---

# PART 6 — ACCEPTANCE CRITERIA

The repair is complete only when all applicable items are satisfied:

- [ ] Existing architecture/features are preserved.
- [ ] Feed classification, video identity, and transition logic are separate concepts.
- [ ] Feed entry/resume/recovery does not blindly count.
- [ ] Uncertain/unknown classification never counts.
- [ ] One real transition creates one count.
- [ ] A legitimate rapid swipe is not suppressed by a global cooldown.
- [ ] Same-video refresh/repeated event does not count.
- [ ] Event processing is serialized and race-resistant.
- [ ] Service restart/reconnect recovery is safe.
- [ ] Feed blocker only appears on confirmed feed + valid decision.
- [ ] Normal social-app navigation is never feed-blocked by uncertain detection.
- [ ] Overlay permission loss or lifecycle issues do not crash the app.
- [ ] Accessibility scope remains privacy-safe and local-only.
- [ ] Persistence is idempotent and daily totals remain correct.
- [ ] Tests are added for core logic and regressions.
- [ ] Build succeeds, or failures are clearly reported with exact cause.
- [ ] Test results distinguish unit/simulated results from real-device validation.
- [ ] No unsupported claim of 95% accuracy is made without real device measurements.

---

# PART 7 — HOW TO WORK AND REPORT

Do not respond with a vague “fixed” or a list of code snippets only. Implement the repairs in the project if the environment allows editing.

Before broad edits, provide:

1. Current architecture map.
2. Confirmed defects and risks, with file/function references.
3. Proposed changes grouped by phase.
4. Files you plan to modify.
5. Any potentially breaking change and mitigation.

Then proceed with the implementation in small phases, using the available project-editing capability. If the environment cannot edit or run the project, state the limitation and provide complete file-level patches or replacement files—not vague instructions.

After implementation, provide:

## Final Report

- **Root causes confirmed**
- **Changes implemented** (file-by-file)
- **Features preserved**
- **Tests added/updated**
- **Build status** (exact command/result)
- **Test status** (number passed/failed; actual output)
- **Known limitations**
- **Manual device validation checklist**
- **Release risk: low / medium / high**, with reasons

If tests/build fail, fix the failures where possible. Do not conceal failures or mark unchecked items as complete.

## IMPORTANT FINAL INSTRUCTION

The goal is **a reliable, privacy-first Scroll Meter**, not maximum detection at any cost. False counts and false blocking are worse than a transparent “could not confidently detect this video” state. Preserve the existing product and make the counting and blocking system robust, explainable, testable, and safe.
