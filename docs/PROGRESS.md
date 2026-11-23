# Progress

## Current milestone

Milestone 16 complete: GitHub Actions now provides a clean CI build for pull
requests and `main`, plus a tag-gated signed release workflow that verifies the
certificate, application ID, zero-network permission boundary, and checksums
before publishing APK/AAB assets. Pull request #1 and the resulting `main` CI
run passed. Tag `v1.9` produced the first signed GitHub Release on 2026-11-23;
the downloaded release assets were independently reverified after publication.

Milestone 15 complete: version 1.9 fixes security-audit findings 1, 2, 3, 4, 6,
8, and 9. Android TTS now fails closed unless an explicitly selected voice is
advertised as local; untrusted input, analysis work, and ML caching are bounded;
the build uses API 37 and patched Gradle/AGP/Kotlin versions with strict locks
and artifact verification; the stable application ID and external release
signing policy are enforced. All 107 JVM/Robolectric tests, formatting, lint,
debug build, Gradle `check`, strict offline configuration, APK inspection, and
repository security scans pass. On 2026-11-16, all six bundled-ML
instrumentation tests and the foreground playback smoke tests also passed on a
physical Xiaomi M2002J9G running Android 12 (API 31). Pronunciation quality is
still a human listening check rather than an ADB-verifiable result.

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
- Added fixed version 1.2 defaults for a dark Material 3/window theme and silent
  emoji; no settings storage or screen was introduced.
- Added a provider-neutral `speakEmoji` request option and a pure UTF-16
  length-preserving emoji filter covering common symbols, modifiers, flags,
  keycaps, variation selectors, tags, and ZWJ sequences.
- Made emoji-only speech complete silently without submitting blank text to the
  TTS engine.
- Added asynchronous language analysis and a replaceable detector boundary.
- Integrated bundled ML Kit Language Identification 17.0.6 for exact lexical
  ranges, restricted predictions to `ru`/`uk` and `en`/`de`, cached repeated
  samples, and retained strong-script and deterministic fallbacks.
- Added ViewModel analysis generation/cancellation so a stale ML result cannot
  replace a newer share while displaying the exact new text immediately.
- Explicitly removed ML Kit's transitive Internet and network-state permissions;
  AAPT confirms neither permission exists in the final APK.
- Added ML, defaults, emoji, renderer, provider, and rapid-share tests; 69
  JVM/Robolectric tests now pass.
- Bumped the debug application to version code 3 / version name 1.2 and
  completed milestone 8 acceptance criteria.
- Reproduced the reported environment on a connected Xiaomi M2002J9G: Google
  TTS was selected with `ru-RU` as its default locale.
- Confirmed the failure-domain distinction: the reported Latin ranges resolve
  to `en-US`, while the engine accepted but audibly ignored their `LocaleSpan`
  inside a Russian-baseline utterance.
- Retried unresolved lexical samples with nearby same-script phrase context so
  terms such as `Share Sheet` receive more ML evidence without submitting a
  mixed-script sentence.
- Split Android size chunks at existing locale segment boundaries, explicitly
  called `setLanguage()` for every playback unit, retained `LocaleSpan`, and
  kept callback order, source reconstruction, Stop/Continue, and rate offsets.
- Added the exact reported sentence to analyzer and fake-engine JVM regressions;
  the playback test verifies `ru-RU`, `en-US`, `ru-RU`, `en-US` ordering and
  byte-for-byte source reconstruction.
- Added a real bundled-model instrumentation regression using AndroidX Test
  JUnit 1.3.0 and Runner 1.7.0. It passed on the Android 12 phone and confirmed
  both `Android Studio` and `Share Sheet` as English ranges.
- Bumped the application to version code 4 / version name 1.3 and completed
  milestone 9 acceptance criteria with 71 JVM/Robolectric tests and one device
  test passing.
- Reproduced the new report with the real bundled ML Kit model: the Russian
  tail after `добавила` contained an isolated `uk-UA` segment before the fix.
- Added a sequence-level analyzer correction that smooths only an isolated
  ML-only switch between agreeing same-script neighbors without crossing a
  sentence boundary.
- Preserved explicit deterministic evidence and multiword language islands;
  replacements are calculated before mutation to prevent cascading changes.
- Changed Android playback submission from callback-driven next-unit calls to
  an upfront ordered queue: one `QUEUE_FLUSH`, followed by `QUEUE_ADD` units.
- Documented that prequeuing removes the app-side callback gap but cannot
  remove engine-added utterance silence, and that Android's per-locale default
  voices cannot guarantee one cross-language timbre.
- Bumped the application to version code 5 / version name 1.4 and completed
  milestone 10 acceptance criteria with 75 JVM/Robolectric tests and two device
  tests passing.
- Reproduced that the previous renderer supplied neither a decimal `TtsSpan`
  nor an explicit pause unit for `PlayStation 5 — 5,03 ГБ`.
- Added bounded comma/point decimal recognition and exact-range
  `TtsSpan.DecimalBuilder` metadata while excluding dotted versions such as
  `1.2.3`.
- Split em/en dashes into source-backed 300 ms `playSilentUtterance` units,
  retaining ordered queue modes, progress ranges, completion, stop, and safe
  rejection behavior.
- Kept displayed text, `SpeechDocument`, punctuation, and all UTF-16 offsets
  unchanged; the semantic adaptation exists only inside the Android provider.
- Bumped the application to version code 6 / version name 1.5 and completed
  milestone 11 acceptance criteria with 79 JVM/Robolectric tests and two device
  tests passing.
- Recorded milestone 12 architecture, lifecycle, permission, risk, acceptance,
  and device-verification decisions before application code changed.
- Moved language analysis, `SpeechCoordinator`, provider, and active state from
  `ReaderViewModel` into a service-owned `SpeechPlaybackController`.
- Added a non-exported started-and-bound `SpeechPlaybackService` with
  `mediaPlayback` type, `START_NOT_STICKY`, synchronous foreground promotion,
  and one service-scoped resource teardown path.
- Replaced ViewModel ownership with a local bound client. Activity recreation
  and ViewModel clearing now unbind UI without closing active Android TTS.
- Added a privacy-safe ongoing notification with Stop/Continue and Replay;
  neither notification content nor action `PendingIntent`s include source text.
- Added Android audio-focus ownership, safe focus-denial UI state, transient
  loss continuation from the retained source offset, and terminal focus release.
- Avoided `POST_NOTIFICATIONS` by updating the active notification through the
  foreground-service API rather than ordinary notification posting.
- Added five service regressions covering foreground start/privacy, retained
  offsets, notification controls, transient focus changes, denied focus, and
  service-owned provider teardown. The full JVM/Robolectric suite now has 84
  passing tests.
- Bumped the application to version code 7 / version name 1.6. AAPT confirms
  only the two required foreground-service platform permissions and no Internet,
  network-state, notification, wake-lock, storage, microphone, or other runtime
  permission.
- Added a pure two-state Russian/Ukrainian sequence decoder with token evidence,
  sentence priors, and explicit penalties for unsupported locale transitions.
- Retained every accepted `ru` and `uk` ML candidate score instead of discarding
  the runner-up, so close predictions can follow sentence context.
- Made unique Russian/Ukrainian characters authoritative, reduced the switch
  penalty at quotes and clause punctuation, reset context at sentence endings,
  and kept Latin analysis independent.
- Replaced the old one-token-only correction with symmetric regressions for
  Russian and Ukrainian sentences, one-to-three-word false islands, close
  candidate scores, strong quoted insertions, unique letters, sentence resets,
  detector failure, source preservation, and existing English/German behavior.
- Bumped the application to version code 8 / version name 1.7. The full local
  suite initially had 91 passing JVM/Robolectric tests.
- The first expanded device run confirmed complete Russian and Ukrainian
  sentences but showed that real ML Kit classified isolated `перша` and `мова`
  too weakly for the quote-boundary penalty alone.
- Added cached local ML priors for multiword groups between quotation/clause
  boundaries. The real model identifies `перша мова` as Ukrainian, and the
  decoder now preserves that insertion without any word-specific exception.
- Added one JVM regression and four new device regressions. The final suites
  have 92 JVM/Robolectric tests and six connected Android tests.
- Limited continuation preflight to locale segments after the retained source
  offset, so already-read languages cannot block Continue or a rate change.
- Cached successful locale and local-voice checks for one Android TTS engine
  lifetime; engine recreation clears the cache.
- Added a 200 ms transient retry and a bounded 500 ms engine recreation path
  for ambiguous all-locale failures and post-preflight `setLanguage` failures.
- Split missing language data, unsupported locale, missing local voice,
  temporary TTS service failure, request rejection, and synthesis failure into
  separate sanitized provider errors.
- Added start-reason metadata for new share, Continue, Replay, rate change, and
  audio-focus recovery without persisting shared text or source offsets.
- Added one replace-only diagnostic record with provider/operation/error/locale
  metadata, copy and Clear controls, scheduled seven-day expiry, and malformed
  or expired-record pruning at load.
- Added provider/cache/recovery/remaining-locale/callback, controller privacy,
  audio-focus reason, and persistent-retention regressions. The full local
  suite now has 101 passing JVM/Robolectric tests.
- Bumped the application to version code 9 / version name 1.8.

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
- `./gradlew ktlintFormat` — passed for version 1.2.
- Focused ML analyzer, emoji filter, renderer, provider, and ViewModel tests —
  passed.
- `./gradlew ktlintCheck testDebugUnitTest` — passed (69 tests, zero
  failures/errors).
- `./gradlew lintDebug assembleDebug` — passed after correcting the dark window
  theme for minSdk 26; version 1.2 APK created.
- `./gradlew check assembleDebug` — passed after all milestone 8 changes.
- `aapt2 dump badging` — confirmed version code 3, version name 1.2, minSdk 26,
  target SDK 36, and no Internet/network-state/platform runtime permission.
- ML Kit/core import-boundary, logging, secret, credential, signing-file,
  generated-output, and machine-path scans — no prohibited matches.
- Final version 1.2 `adb devices -l` — passed; no devices attached.
- Focused ML analyzer and Android provider regressions — passed after first
  confirming that each new test failed against the old behavior.
- Replaced an initial unbounded provider-test wait that left one Gradle worker
  busy with finite callback assertions, then stopped the affected build daemons;
  no production process or source behavior was involved.
- `./gradlew ktlintCheck testDebugUnitTest` — passed (71 tests, zero
  failures/errors).
- `./gradlew lintDebug assembleDebug` — passed; lint reports 0 errors and nine
  informational dependency/toolchain warnings.
- `./gradlew check assembleDebug` — passed after all version 1.3 changes.
- Initial `connectedDebugAndroidTest` attempts exposed and resolved an MIUI
  installation confirmation and the missing test-only runner dependency.
- `./gradlew connectedDebugAndroidTest` — passed one real-model test on
  M2002J9G / Android 12.
- `./gradlew installDebug` — passed and installed version 1.3 on the phone.
- A cold `ACTION_SEND` smoke test with the reported sentence — launched in
  989 ms; app-scoped error logcat was empty.
- `aapt2 dump badging`/`dump permissions` — confirmed version 1.3, minSdk 26,
  target SDK 36, and no Internet/network-state/platform runtime permission.
- New analyzer/provider regressions first failed against the old behavior, then
  passed after contextual smoothing and upfront TTS queuing were implemented.
- `./gradlew ktlintCheck testDebugUnitTest` — passed for version 1.4 (75 tests,
  zero failures/errors).
- `./gradlew connectedDebugAndroidTest` — passed two real-model tests on
  M2002J9G / Android 12, including the exact `просили` report.
- `./gradlew lintDebug assembleDebug` — passed; version 1.4 APK created, with
  zero lint errors and the same nine informational version warnings.
- `./gradlew check assembleDebug` — passed after all milestone 10 changes.
- AAPT inspection confirmed version code 5 / name 1.4, minSdk 26, target SDK
  36, and no Internet/network-state/platform runtime permission.
- `adb install -r` installed version 1.4; the exact reported `ACTION_SEND`
  cold-start launched in 1,005 ms and app-scoped error logcat was empty.
- New decimal-span and dash-pause regressions first failed against version 1.4,
  then passed after the semantic renderer/provider changes.
- `./gradlew ktlintCheck testDebugUnitTest` — passed for version 1.5 (79 tests,
  zero failures/errors).
- `./gradlew lintDebug assembleDebug` and `./gradlew check assembleDebug` —
  passed; lint reports zero errors and nine informational version warnings.
- `./gradlew connectedDebugAndroidTest` — passed two real-model tests again on
  M2002J9G / Android 12.
- AAPT confirmed version code 6 / name 1.5, minSdk 26, target SDK 36, and no
  Internet/network-state/platform runtime permission.
- `adb install -r` installed version 1.5; exact `ACTION_SEND` cold-start for
  `PlayStation 5 — 5,03 ГБ` launched in 981 ms and app-scoped error logcat was
  empty.
- Focused `SpeechPlaybackServiceTest` — passed (5 tests) after fixing a
  foreground-start/initial-state ordering race exposed by the first assertion.
- `./gradlew ktlintCheck testDebugUnitTest` — passed for version 1.6 (84 tests,
  zero failures/errors).
- `./gradlew lintDebug assembleDebug` — passed for version 1.6; lint reports
  zero errors and eleven informational version warnings.
- `./gradlew check assembleDebug` — passed after all feasible milestone 12 code
  and documentation changes.
- AAPT manifest/APK inspection confirmed version code 7 / name 1.6, minSdk 26,
  target SDK 36, non-exported `mediaPlayback` service, required FGS permissions,
  and no Internet/network-state/notification/wake-lock permission.
- `adb devices -l` found M2002J9G / Android 12.
- `./gradlew connectedDebugAndroidTest` did not run tests because MIUI rejected
  installation of the test APK with `INSTALL_FAILED_USER_RESTRICTED`.
- Two direct `adb install -r app-debug.apk` attempts were also rejected with
  `INSTALL_FAILED_USER_RESTRICTED: Install canceled by user`.
- After the phone was unlocked, `adb install -r` succeeded and
  `./gradlew connectedDebugAndroidTest` passed both bundled-model tests on
  M2002J9G / Android 12. The connected suite passed again after the final
  foreground-lifetime fix.
- A 4,720-character mixed-language cold share launched in 911 ms on version
  1.6. The first dumpsys review exposed `isForeground=true` but
  `startRequested=false`, proving an intermediate-state `stopSelf()` race.
- Added a failing `isStoppedBySelf` regression, then kept the foreground-start
  guard until analysis/error/coordinator activation. The focused service test,
  all 84 JVM/Robolectric tests, lint, build, and check passed afterward.
- Reinstalled the corrected APK and repeated the long share. Before screen-off,
  dumpsys showed `isForeground=true`, `startRequested=true`, notification ID
  1001 and two controls. After 1 minute 38 seconds it showed the same PID and
  started foreground service while power state was `mWakefulness=Dozing`.
- App-scoped error logcat for the long foreground run was empty. Android 12's
  activity-manager CLI has no command for removing one task from Recents, so
  that UI gesture and audible continuity remain explicit human checks rather
  than being misrepresented as automated.
- Focused `MlLanguageAnalyzerTest` — passed all 17 sentence/context regressions.
- `./gradlew ktlintCheck testDebugUnitTest` — passed for version 1.7 (92 tests,
  zero failures/errors).
- `./gradlew lintDebug assembleDebug` — passed; lint reports zero errors and
  the same eleven informational dependency/toolchain warnings.
- `./gradlew check assembleDebug` — passed after milestone 13 code and
  documentation changes.
- AAPT confirmed version code 8 / name 1.7 and only the two required foreground
  service permissions plus the AndroidX app-signature receiver permission; no
  Internet, network-state, notification, wake-lock, storage, or microphone
  permission is packaged.
- The first expanded `connectedDebugAndroidTest` run exposed one genuine quoted
  phrase failure; the test remained and passed after local phrase priors were
  implemented.
- Final `connectedDebugAndroidTest` — six tests passed on M2002J9G / Android 12:
  prior English/Russian regressions, full Russian and Ukrainian sentences,
  quoted Ukrainian phrase evidence, and end-to-end quote preservation.
- `adb install -r` installed the final APK. Cold Russian share and repeated
  Ukrainian/quoted mixed shares launched successfully; the service remained
  bound and app-scoped error logcat was empty.
- `git diff --check`, production logging, credential/path, domain-import, and
  generated-output scans passed.
- Focused coordinator, Android provider, playback service, ViewModel, and
  diagnostic-store tests — passed for version 1.8.
- `./gradlew ktlintCheck testDebugUnitTest` — passed for version 1.8 (101
  tests, zero failures/errors).
- `./gradlew lintDebug assembleDebug` — passed; version 1.8 APK created.
- `./gradlew check assembleDebug` — passed after milestone 14 code and
  documentation changes.
- AAPT confirmed version code 9 / name 1.8, minSdk 26, target SDK 36, and only
  the two foreground-service permissions plus AndroidX's signature receiver
  permission; no Internet, network-state, notification, wake-lock, storage, or
  microphone permission is packaged.
- Production logging, credential/key, machine-path, permission, and
  `git diff --check` scans passed. The debug APK is 18,198,129 bytes with
  SHA-256 `c913a34e45456dc2a526ebaa12399e5b8ae7d16c237aa765ab1f4c17eb0f3056`.
- Required an explicitly enumerated non-network Android voice per locale and
  calls `setVoice` before every speech unit; empty inventory, missing local
  voice, or selection rejection now stops before `speak` receives text.
- Added duplicate intake/service validation at 100,000 UTF-16 code units and
  20,000 script runs, exact accepted-text preservation, background analysis,
  linear context passes, binary fallback lookup, and a 2,048-entry ML cache
  limit.
- Upgraded to Gradle 9.8.2, Android Gradle Plugin 9.5.1, Kotlin 2.4.21, and
  compile/target SDK 37; pinned and verified the distribution and wrapper JAR
  SHA-256 values.
- Added strict dependency locking for the settings/application graphs and
  strict checksum/PGP verification with an armored public-key ring. A strict
  offline Gradle task succeeds without accepting an unrecorded artifact.
- Adopted application ID `io.github.uponom.multilingualttsreader`, version code
  10 / name 1.9, and external-only release signing. The release-signing guard
  fails as designed when its four environment inputs are absent.
- Focused intake/analyzer/service/provider tests passed, followed by
  `ktlintCheck`, all 107 JVM/Robolectric tests, `lintDebug`, `assembleDebug`,
  and `check`.
- AAPT confirmed version code 10 / name 1.9, minSdk 26, target/compile SDK 37,
  and only the two foreground-service permissions plus AndroidX's protected
  signature receiver permission. No Internet/network-state, notification,
  wake-lock, storage, microphone, contacts, or accessibility permission is
  packaged.
- `apksigner` verified the debug APK's v2 signature and Android Debug
  certificate. The APK is 18,172,667 bytes with SHA-256
  `81de1da75aa75cccf53b6eb843730c1c0f4a06d85f5a596489b3871f3634c383`.
- An OSV batch query for the 15 direct runtime, test, and build-tool Maven
  coordinates returned no known advisories for the selected versions.
- Added SHA-pinned GitHub Actions workflows for read-only pull-request/`main`
  CI and tag-gated release publication. GitHub requires full commit-SHA pins,
  and the `release` environment is restricted to `v*` tags and holds the
  signing material separately from the repository and pull-request workflow.
- Pull request CI run `45165313604` passed, followed by `main` CI run
  `45166300361`. Release run `45167414263` built, signed, verified, and
  published version 1.9 from commit `80e4a0f`.
- Published `Multilingual-TTS-Reader-1.9.apk` (14,497,107 bytes, SHA-256
  `8cf78ad7f9a0bde2166e5e8388fc9224470946d4f9797eb5e2b8b5b496add646`)
  and `Multilingual-TTS-Reader-1.9.aab` (11,527,343 bytes, SHA-256
  `7b3709f8f90f9a30e6bda2de7de6c367edabf7b4e998e1aaaf8f8206e623bb6b`),
  plus `SHA256SUMS.txt`, in the GitHub Release for tag `v1.9`.
- Downloaded all three published assets and reverified both checksums, the APK
  v2 signature, AAB JAR signature, stable application ID, forbidden-permission
  absence, and release certificate SHA-256
  `F6254E05A610853C27C8ABD15AD2BBB3589BFE90D8311875A01BAED53BBD78E3`.

## Current failures

None. All repository-local automated checks pass. Android lint exits
successfully with zero errors and seven version-availability warnings. Gradle
9.9.0 and several newer runtime/test dependencies are available, but the
security fix deliberately uses the reviewed Gradle 9.8.2 / AGP 9.5.1 / Kotlin
2.4.21 combination rather than expanding this milestone into unrelated
compatibility upgrades.

## Decisions made

- Use one app module and enforce architecture with package/import boundaries.
- Support `ru-RU`, `uk-UA`, `en-US`, and `de-DE` with hybrid bundled-ML
  analysis and deterministic fallback.
- Use compile/target SDK 37 and JDK 17; run Robolectric Android tests against
  SDK 35.
- Declare only Android's normal `FOREGROUND_SERVICE` and
  `FOREGROUND_SERVICE_MEDIA_PLAYBACK` permissions; retain no runtime-granted,
  network, wake-lock, storage, microphone, or accessibility permissions and
  keep backup disabled.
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
- Use bundled rather than Play Services ML Kit language identification so the
  model is immediately available offline; retain deterministic fallback because
  ML Kit assumes one language per sample and short tokens can be ambiguous.
- Preserve the zero-network policy by removing ML Kit's transitive network
  permissions and verifying the packaged APK, while documenting Google's
  stated diagnostic/utilization metrics behavior.
- Keep emoji filtering out of `SpeechDocument`; replace only rendered speech
  code units with spaces so UI text and all progress offsets remain exact.
- Treat ML classification and TTS voice selection as separate boundaries:
  retain spans, but explicitly select each detected locale because accepting a
  `LocaleSpan` does not prove that an installed engine honors it.
- Prefer locale-homogeneous sequential playback over whole-sentence prosody for
  Android TTS reliability; accept a possible short boundary pause.
- Keep AndroidX Test JUnit/Runner test-only and use the bundled model itself for
  the reported phrase regression on a physical Android runtime.
- Decode Russian/Ukrainian labels across each sentence using both token
  candidate scores and a sentence prior. Charge for locale transitions, lower
  that charge at quotation/clause boundaries, and let only unique characters
  force a one-token switch; dictionary words remain evidence rather than an
  unconditional override.
- Prequeue locale units with Android `QUEUE_ADD` to remove application callback
  latency; keep separate utterances because the installed engine ignored
  mixed-language `LocaleSpan` input.
- Do not claim a uniform Android TTS voice across locales: `setLanguage()`
  selects an engine default voice per locale. A consistent persona belongs to
  a future provider with an explicit multilingual-voice capability.
- Use Android `TtsSpan.DecimalBuilder` rather than rewriting decimal text or
  adding a number-to-words dependency; preserve leading fractional zeros and
  let the selected locale/engine choose grammatical wording.
- Use a fixed 300 ms platform silent utterance for em/en dashes. This guarantees
  a minimum boundary pause while keeping the dash's source range and avoiding
  speech-text reconstruction.
- Make the foreground service the only owner of analysis, coordination, and
  Android TTS. A local binder exposes state, while ViewModel clearing only
  disconnects the UI client.
- Use the Android `mediaPlayback` service type and immediate foreground
  promotion before analysis. Keep `START_NOT_STICKY` and no persisted text so
  process death never replays an old share.
- Keep the notification generic and update it by repeating `startForeground`
  with the same ID. This satisfies lint and foreground-service behavior without
  requesting `POST_NOTIFICATIONS`; Android 13+ still exposes a denied-notification
  FGS in its task manager.
- Do not add `WAKE_LOCK` pre-emptively. Foreground process importance plus the
  Android TTS audio path is the minimal design; reconsider only if the unlocked
  physical-device screen-off test still demonstrates interruption.
- Treat simultaneous ambiguous locale failures as a possible TTS connection
  loss, but cap recovery at one delayed retry and one engine recreation.
- Cache availability only for the current engine and clear it on shutdown or
  recovery; never use the cache as proof that a replacement engine supports a
  locale.
- Persist exactly one sanitized diagnostic rather than a log. Overwrite on
  failure, expire after seven days, and never include text, offsets, stack
  traces, credentials, or provider request bodies.
- Treat advertised-local voice selection as mandatory and fail before
  synthesis rather than allowing an implicit network-capable engine default.
  The installed TTS engine remains a device-owner-selected external trust
  boundary whose honesty cannot be proven by the app.
- Bound accepted input, script-run complexity, ML prediction caching, and
  background analysis concurrency without altering accepted text or UTF-16
  offsets.
- Lock dependency resolution and verify checksums/signatures strictly; every
  update to lock or verification metadata requires provenance review.
- Keep release signing credentials outside Gradle/repository files and block
  distributable packaging unless the complete external configuration exists.
- Installed version 1.9 on a Xiaomi M2002J9G running Android 12 (API 31) with
  Google Speech Services as the default engine. All six real-model connected
  tests passed, and cold share, repeated share into the existing Activity,
  four-locale playback, Stop/Continue, and more than 70 seconds of screen-off
  foreground playback completed without an application error.
- Confirmed on the device that the playback notification contains only the
  application name, sanitized state, and controls; it does not contain shared
  text. The installed package requests only the two foreground-service
  permissions plus AndroidX's protected signature receiver permission.
- Removed the legacy `com.example.multilingualttsreader` installation from the
  test phone after explicit approval. Package-manager resolution now exposes
  only the stable `io.github.uponom.multilingualttsreader` share target.

## Remaining work

- Manually exercise transient audio-focus interruption, Technical details
  copy/Clear, diagnostic expiry/recreation, and audible Continue accuracy after
  a mixed-language prefix where practical.
- Reproduce an actual external TTS process loss only in a controlled device
  session. The non-destructive `am kill com.google.android.tts` attempt left the
  active process PID unchanged, so engine-death recovery is not claimed.
- Continue the broader manual checklist for missing voices, other engines,
  decimals, punctuation pauses, and very long playback where useful.
- For a genuinely consistent timbre across all languages, implement the first
  BYOK cloud provider using one multilingual voice rather than heuristically
  matching unrelated Android locale voices.
- Review the seven version-availability lint warnings in a separate
  compatibility-tested dependency update.

## Blockers

None. ADB cannot judge pronunciation quality or prove that an external TTS
engine's local-voice metadata is truthful. A safe `am kill` did not terminate
the active Google TTS process; a more disruptive `force-stop` was deliberately
not used.

## Next action

Create an independently protected offline backup of the release keystore and
its recovery information; the current protected local copy and GitHub
environment secret are not substitutes for an offline backup. Then listen to
the installed version 1.9 across all four locales. Exercise the rare TTS
interruption/recovery path only in a controlled session where force-stopping
the external engine is acceptable; fake-engine tests cover the recovery logic
without claiming that the installed engine was terminated.

## Final verification record

CI/CD addendum, 2026-11-23 (Europe/Berlin): pull request #1 CI passed in 6m03s
and the squash commit on `main` passed CI in 7m04s. The protected release job
for tag `v1.9` completed in 5m38s and published a non-draft, non-prerelease
[GitHub Release](https://github.com/uponom/ATTS-for-Android/releases/tag/v1.9)
with signed APK/AAB files and their SHA-256 manifest. Post-publication download
and verification matched the recorded hashes and trusted certificate above.

Version 1.9 final record, 2026-11-10 (Europe/Berlin): 107 JVM/Robolectric tests,
ktlint, Android lint, debug build, and Gradle `check` pass. Lint has zero errors
and seven version-availability warnings. Strict dependency verification and
locking also pass offline. The debug APK is 18,172,667 bytes with SHA-256
`81de1da75aa75cccf53b6eb843730c1c0f4a06d85f5a596489b3871f3634c383`;
`apksigner` verifies its v2 Android Debug signature. AAPT confirms application
ID `io.github.uponom.multilingualttsreader`, version code 10 / name 1.9, minSdk
26, target/compile SDK 37, and no Internet, network-state, notification,
wake-lock, storage, microphone, contacts, or accessibility permission. Local
voice enforcement, intake bounds, off-main/bounded analysis, dependency supply
chain controls, and the release-signing guard were verified automatically.

Physical-device addendum, 2026-11-16: Gradle ran six instrumentation tests on a
Xiaomi M2002J9G with Android 12 (API 31), with zero failures, errors, or skips.
The exact version 1.9 APK above installed successfully. Google Speech Services
accepted the explicit local-voice path for English, German, Russian, and
Ukrainian text; a cold share reached `Completed`, and a repeated share was
delivered to the already running Activity and reached `Speaking`. UI-driven
Stop and Continue produced `Stopped` and `Speaking` respectively. With the
speech rate set to 0.5x, playback stayed `Speaking`, the process PID remained
alive, and `SpeechPlaybackService` remained foreground after more than 70
seconds with the display in `Dozing`. The notification contained no shared
text, and app-PID error-level logcat was empty. The installed package exposes a
`text/plain` share target and has no Internet or other prohibited permission.
Audible pronunciation/voice quality and actual external-engine death recovery
remain unclaimed. The legacy application-ID package was subsequently removed;
package-manager resolution now returns only the stable application-ID share
target.

Previous version 1.8 record:

Version 1.8 final record, 2026-11-06 (Europe/Berlin): 101 JVM/Robolectric
tests, ktlint, Android lint, debug build, and Gradle `check` pass. Lint has zero
errors and eleven dependency/toolchain availability warnings. The APK is
18,198,129 bytes with SHA-256
`c913a34e45456dc2a526ebaa12399e5b8ae7d16c237aa765ab1f4c17eb0f3056`.
AAPT confirms version code 9 / name 1.8 and no Internet, network-state,
notification, wake-lock, storage, or microphone permission. Recovery, cache,
remaining-locale selection, typed errors, diagnostic privacy/retention, and
repository security were verified automatically. Connected tests were not run
for this milestone because the attached phone was explicitly identified as not
the device on which the incident occurred, and the existing instrumentation
suite does not simulate a TTS service process failure.

Previous version 1.7 record:

Version 1.7 final record, 2026-10-25 (Europe/Berlin): 92 JVM/Robolectric tests,
six connected tests on M2002J9G / Android 12, ktlint, Android lint, debug build,
and Gradle `check` pass. Lint has zero errors and eleven informational
version-availability warnings. The APK is 18,173,569 bytes with SHA-256
`75c993087990484e1af691283f8bb52168b8e0854753bda93fa87096b5900bdb`.
AAPT confirms version code 8 / name 1.7 and no Internet, network-state,
notification, wake-lock, storage, or microphone permission. Source coverage,
sentence-context decisions, fallback, cancellation, service/provider behavior,
and repository security were verified automatically. The installed app accepted
cold and repeated shares without app-scoped errors. Audible pronunciation still
requires human listening and is not claimed by the automated device run.

Previous version 1.6 record:

Version 1.6 final record, 2026-10-24 (Europe/Berlin): 84 JVM/Robolectric tests,
two connected Android 12 tests, ktlint, Android lint, debug build, and Gradle
`check` pass. The APK is 18,150,920 bytes with SHA-256
`d1460cbaf5d1af46d99eeaf95377bf1697bd5c2a452c685b7eeb69066a26d37d`.
AAPT confirms the non-exported `mediaPlayback` service and only the required FGS
platform permissions. The real-device screen-off run retained the same process,
`isForeground=true`, and `startRequested=true` for more than one minute in
`Dozing`, with empty app-scoped error logcat. Human listening remains required
for audible continuity, pronunciation, and notification/Recents interaction.

Previous version 1.5 record:

- Date: 2026-08-04 (Europe/Berlin).
- Automated JVM/Robolectric tests: 79 passed; 0 failed; 0 errors.
- Connected device tests: 2 passed; 0 failed; 0 errors on M2002J9G / Android 12.
- APK: `app/build/outputs/apk/debug/app-debug.apk`, 18,081,614 bytes.
- APK SHA-256:
  `bbf834d9e9316a7f327c3e0e01655ef56d7b9bb56760ba437903374e3c996ca8`.
- Automatically verified: extraction, four-language segmentation, exact UTF-16
  ranges and reconstruction, bundled-ML decision/fallback/phrase-context
  behavior, isolated-switch smoothing and safeguards, real-model English ranges
  and Russian `просили` context, decimal metadata/range protection,
  long-dash pause queueing and failures, stale analysis suppression, emoji
  filtering/silent completion, chunking, upfront per-range locale queueing,
  provider/coordinator transitions, continuation offsets,
  progress mapping, Stop/Continue, rate continuation, Replay reset,
  `LocaleSpan` rendering, Android TTS adapter behavior, cold/repeated intents,
  lifecycle retention, process restoration, controls, formatting, lint,
  compilation, manifest configuration, network-permission removal, backup
  exclusions, and repository hygiene.
- Human listening still required: decimal wording, long-dash and transition
  pause quality, actual pronunciation, cross-locale timbre, audible emoji
  silence, missing voice data, very long playback, and comparison of engines.
