# Progress

## Current milestone

Milestone 6 — final verification and documentation (next).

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

## Current failures

None. During milestone 4, Android framework `SpannableString` use in provider
tests initially ran under JVM Android stubs; moving those tests to the existing
Robolectric SDK 35 runner fixed the test environment without weakening the
assertions.

## Decisions made

- Use one app module and enforce architecture with package/import boundaries.
- Support `ru-RU`, `uk-UA`, `en-US`, and `de-DE` with deterministic analysis.
- Use SDK 36 and JDK 17; run Robolectric Android tests against SDK 35.
- Use no Android permissions and disable backup.
- Keep toolchains and all machine paths outside Git.

## Remaining work

- Complete milestone 6 final verification and documentation.
- Run device tests if `adb` reports an available device.

## Blockers

No implementation blocker. No device or emulator was detected during initial
environment inspection; this will be rechecked during final validation.

## Next action

Run the complete verification matrix, inspect the merged manifest/APK and final
diff, recheck `adb`, finish setup/device-validation documentation, and record
all final results.
