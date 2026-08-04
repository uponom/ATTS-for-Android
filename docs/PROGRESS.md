# Progress

## Current milestone

Version 1.1 playback-continuation milestone complete. Physical-device
revalidation remains manual.

## Completed work

- Initialized a local Git repository on branch `main`.
- Downloaded and verified Android command-line tools 22.0.
- Installed isolated Temurin JDK 17.0.20+8.
- Accepted Android SDK licenses and installed platform-tools, platform 36, and
  build-tools 36.0.0.
- Created the required product, architecture, implementation, repository, and
  progress documentation.
- Generated and verified the Gradle 9.5.0 wrapper with a pinned distribution
  SHA-256 checksum.
- Completed milestone 0 acceptance criteria.
- Added the single-module Kotlin/Compose Android project, version catalog,
  Material 3 empty-state screen, share-target manifest, and zero-permission
  application configuration.
- Completed milestone 1 acceptance criteria and produced a debug APK.
- Added exact shared-text extraction with a thin Android Intent adapter.
- Added immutable provider-neutral locale, range, segment, and document models.
- Added deterministic Russian/Ukrainian and English/German segmentation with
  context inheritance and exact punctuation/whitespace preservation.
- Added range-preserving long-text chunking with Unicode-safe hard boundaries.
- Completed milestone 2 acceptance criteria with 19 passing JVM/Robolectric
  tests.
- Added the minimal provider identity, capabilities, availability, voice,
  request, session, event, warning, and sanitized error contracts.
- Added a single-thread-confined speech coordinator with automatic start,
  replacement generations, completion/failure states, idempotent stop, replay,
  rate normalization/restart, and lifecycle closure.
- Added a controllable fake provider and 11 orchestration tests; 30 tests now
  pass in total.
- Added the platform `TextToSpeech` engine adapter and a fake engine boundary.
- Added locale and offline-voice preflight for all requested languages,
  including `uk-UA`.
- Added exact chunk rendering with source-relative `LocaleSpan` ranges,
  dominant-locale selection, ordered callback-driven playback, a single
  plain-text degraded fallback, stop, stale-callback rejection, and shutdown.
- Completed milestone 4 acceptance criteria with 41 passing JVM/Robolectric
  tests.
- Added a lifecycle-retained `ReaderViewModel` that owns the coordinator and
  Android TTS provider, accepts both cold-start and replacement share intents,
  and closes speech resources when permanently cleared.
- Replaced the placeholder with a minimal Compose reader that shows the exact
  source text, speech state, safe warnings/errors, Stop, Replay, and a
  `0.5×–2.0×` rate slider committed on release.
- Prevented restored process state from replaying an old share intent while
  retaining playback across ordinary Activity configuration changes.
- Added ViewModel and Robolectric Activity coverage for direct launch,
  automatic cold-start playback, invalid shares, repeated `onNewIntent`,
  controls, recreation, process restoration, and cleanup.
- Completed milestone 5 acceptance criteria with 52 passing JVM/Robolectric
  tests.
- Added explicit pre-Android-12 and Android-12+ backup/device-transfer
  exclusions and a launcher icon; no user text or future secrets are eligible
  for backup.
- Completed the final architecture, lifecycle, dependency, security, logging,
  permission, and dead-code review.
- Inspected the built APK: it targets SDK 36 with minSdk 26, exports the
  `singleTask` share Activity for `ACTION_SEND`/`text/plain`, disables backup,
  and contains no Internet or other Android platform permission requested by
  the application.
- Completed milestone 6 acceptance criteria and all feasible version 1 work.
- Incorporated the first physical-device feedback as version 1.1.
- Added provider-neutral source progress and resumable request offsets without
  introducing provider-specific state into the domain model.
- Mapped Android `onRangeStart` callbacks from chunk-local ranges to exact
  source offsets, with the current chunk boundary as a fallback for engines
  that do not report timing.
- Changed Stop to a Stop/Continue control. Continue starts at the retained
  source range, Replay remains an explicit restart at offset zero, and a rate
  change during speech restarts synthesis at the retained range.
- Added Unicode-safe offset validation, stale progress suppression, and
  continuation tests at the chunker, coordinator, provider, and ViewModel
  boundaries.
- Documented why an on-device language model can improve classification but
  cannot make an installed TTS engine honor `LocaleSpan`.
- Bumped the debug application to version code 2 / version name 1.1.
- Completed milestone 7 acceptance criteria with 57 passing JVM/Robolectric
  tests and a new debug APK.

## Commands executed

- `git init -b main` — passed after approved sandbox escalation.
- Isolated JDK `java -version` — passed (`17.0.20+8`).
- `sdkmanager --version` — passed (`22.0`).
- Android command-line ZIP SHA-1 — matched the official package index.
- Gradle 9.5.0 distribution SHA-256 — matched the official checksum.
- `./gradlew --version` — passed (Gradle 9.5.0 on Temurin 17.0.20).
- `./gradlew ktlintCheck testDebugUnitTest lintDebug assembleDebug` — passed.
- `./gradlew ktlintCheck testDebugUnitTest` — passed (19 tests).
- `./gradlew lintDebug assembleDebug` — passed after milestone 2 changes.
- `./gradlew ktlintCheck testDebugUnitTest` — passed after milestone 3 (30 tests).
- `./gradlew lintDebug assembleDebug` — passed after milestone 3.
- `./gradlew ktlintCheck testDebugUnitTest` — passed after milestone 4 (41
  tests).
- `./gradlew lintDebug assembleDebug` — passed after milestone 4.
- Focused ViewModel/Activity unit tests — passed after milestone 5.
- `./gradlew ktlintCheck testDebugUnitTest` — passed after milestone 5 (52
  tests).
- `./gradlew lintDebug assembleDebug` — passed after milestone 5.
- Final `./gradlew ktlintCheck testDebugUnitTest` — passed (52 tests, zero
  failures/errors).
- Final `./gradlew lintDebug assembleDebug` — passed; debug APK created.
- Final `./gradlew check` — passed.
- `aapt2 dump xmltree` and `aapt2 dump badging` — confirmed SDK values, backup
  policy, share target, and no Internet/platform permissions.
- Import-boundary, logging, secret, credential, signing-file, generated-output,
  and machine-path `rg`/Git scans — no prohibited matches.
- `adb devices -l` — passed after starting the daemon; no devices attached.
- `./gradlew ktlintFormat` — passed after the version 1.1 changes.
- `./gradlew ktlintCheck testDebugUnitTest` — passed (57 tests, zero
  failures/errors).
- `./gradlew lintDebug assembleDebug` — passed; version 1.1 debug APK created.
- Final `./gradlew check` — passed after the version 1.1 changes.
- `aapt2 dump badging` — confirmed version code 2, version name 1.1, minSdk 26,
  target SDK 36, and no application platform/runtime permission.
- Final `adb devices -l` — passed outside the sandbox; no devices attached.

## Current failures

None. Android lint exits successfully. It reports nine informational
version-availability warnings because newer SDK/Gradle/Kotlin/AndroidX releases
appeared after the approved toolchain was pinned: target/compile SDK 36 vs 37,
Gradle 9.5.0 vs 9.6.1, Compose BOM 2026.06.00 vs 2026.06.01, Core 1.18.0 vs
1.19.0, Lifecycle 2.10.0 vs 2.11.0 for three artifacts, and Kotlin Compose
plugin 2.3.21 vs 2.4.10. These are not check failures and are intentionally
deferred to a dedicated dependency-upgrade milestone.

## Decisions made

- Use one app module and enforce architecture with package/import boundaries.
- Support `ru-RU`, `uk-UA`, `en-US`, and `de-DE` with deterministic analysis.
- Use SDK 36 and JDK 17; run Robolectric Android tests against SDK 35.
- Declare no Android platform/runtime permissions and disable backup.
- Keep toolchains and all machine paths outside Git.
- Keep the AndroidX-generated app-signature
  `DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION` in the merged manifest because it
  protects non-exported dynamic receivers on older Android versions. It is not
  a platform/runtime permission and is never presented to the user.
- Represent continuation as a new provider request at a source offset rather
  than claiming native pause/resume support from Android TTS.
- Prefer the latest `onRangeStart` source range and accept repetition of the
  current word; fall back to the current chunk when an engine supplies no
  timing ranges.

## Remaining work

- Install version 1.1 and re-run the documented manual checklist on a physical
  Android device, especially Stop/Continue, rate changes, and English ranges.
- Consider a separate, compatibility-reviewed dependency/toolchain upgrade
  before starting the next product release.

## Blockers

No implementation blocker. Final `adb devices -l` returned an empty device
list, so version 1.1 continuation accuracy, actual audio output, installed
voice behavior, and engine-specific `LocaleSpan` quality were not verified end
to end by Codex.

## Next action

Install version 1.1 from `app/build/outputs/apk/debug/app-debug.apk` on an
Android 8.0+ device with the four language packs and execute the manual
checklist in `docs/PRODUCT_SPEC.md`.

## Final verification record

- Date: 2026-08-04 (Europe/Berlin).
- Automated tests: 57 passed; 0 failed; 0 errors.
- APK: `app/build/outputs/apk/debug/app-debug.apk`, approximately 12 MB.
- APK SHA-256:
  `54cc4add7896c25a1ee38372fcb777c2920c3b6c14af6058836e9b31c3b54ac5`.
- Automatically verified: extraction, four-language segmentation, exact UTF-16
  ranges and reconstruction, chunking, provider/coordinator transitions,
  continuation offsets, progress mapping, Stop/Continue, rate continuation,
  Replay reset, `LocaleSpan` rendering, Android TTS adapter behavior,
  cold/repeated intents, lifecycle retention, process restoration, controls,
  formatting, lint, compilation, manifest configuration, backup exclusions,
  and repository hygiene.
- Device-only verification still required: system Share Sheet discovery,
  audible pronunciation, continuation/rate accuracy with a real engine,
  missing installed language data, long live playback, and comparison of
  multiple TTS engines.
