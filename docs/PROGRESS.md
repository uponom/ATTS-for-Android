# Progress

## Current milestone

Milestone 11 complete: version 1.5 gives long dashes a deterministic 300 ms
pause and supplies semantic decimal metadata for comma/point forms. The exact
`PlayStation 5 — 5,03 ГБ` share is installed and launched on the connected
Android 12 phone; audible decimal wording and pause quality remain listening
checks because the installed engine produces the final audio.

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
- Support `ru-RU`, `uk-UA`, `en-US`, and `de-DE` with hybrid bundled-ML
  analysis and deterministic fallback.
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
- Treat an isolated ML-only switch between agreeing neighbors as weak sequence
  evidence, while retaining explicit deterministic markers and multiword
  switches. This targets short-token ML ambiguity without a word-specific fix.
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

## Remaining work

- Listen to the installed version 1.5 reading `PlayStation 5 — 5,03 ГБ` and
  confirm that the 300 ms dash pause is natural and that the selected engine
  verbalizes the decimal separator/fraction.
- Continue the broader manual checklist for missing voices, other engines, and
  very long live playback where useful.
- For a genuinely consistent timbre across all languages, implement the first
  BYOK cloud provider using one multilingual voice rather than heuristically
  matching unrelated Android locale voices.
- Consider a separate, compatibility-reviewed dependency/toolchain upgrade
  before starting the next product release.

## Blockers

No implementation blocker. A device is attached and real bundled-model
classification passed. ADB cannot judge actual pronunciation, transition
prosody, or audible emoji silence; those remain human listening checks.

## Next action

Have the user listen to the already installed and opened version 1.5. If the
engine ignores `TtsSpan.DecimalBuilder`, add a documented locale-aware spoken
fallback at rendering time; otherwise retain the platform semantic form.

## Final verification record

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
