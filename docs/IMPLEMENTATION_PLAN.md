# Implementation plan

This is the living milestone plan for version 1. Milestones are sequential;
each completed milestone has a local commit on `main`. Current verification
details and any blockers live in [`PROGRESS.md`](PROGRESS.md).

## Milestone 0: repository, toolchain, and documentation — complete

**Dependencies:** writable workspace, Git, network access for the isolated
toolchain download.

**Work:** initialize `main`, create repository hygiene files, install JDK 17,
Android SDK 36/build-tools 36.0.0/platform-tools, add Gradle 9.5.0 wrapper, and
create all required documents.

**Risks:** incompatible Java/AGP/Gradle versions, machine paths or downloaded
tools entering Git, accidental secret/signing-file inclusion.

**Acceptance:** Git and wrapper work; required SDK packages and documents
exist; ignore rules cover build output, local SDK paths, IDE state, credentials,
and signing material.

**Verification:** `java -version`, `sdkmanager --list_installed`,
`./gradlew --version`, `git status`, repository secret/path scan.

## Milestone 1: Android scaffold — complete

**Dependencies:** milestone 0 toolchain.

**Work:** create the single `app` module, Kotlin DSL builds, version catalog,
Compose theme, resources, `singleTask` Activity, launcher and `ACTION_SEND`
`text/plain` filters, TTS service query, no-permission manifest, ktlint, and
baseline test configuration.

**Risks:** manifest export mistakes, version incompatibility, unnecessary
dependencies or permissions.

**Acceptance:** package `com.example.multilingualttsreader`, minSdk 26,
target/compile SDK 36, Java 17, `allowBackup=false`, visible share target, and a
buildable debug APK.

**Verification:** `./gradlew ktlintCheck testDebugUnitTest lintDebug
assembleDebug`; inspect the source and merged manifests.

## Milestone 2: intake and four-language analysis — complete

**Dependencies:** milestone 1 module and JVM/Robolectric test setup.

**Work:** implement safe share extraction, immutable domain ranges, identity
normalization, deterministic `ru-RU`/`uk-UA`/`en-US`/`de-DE` analysis, context
inheritance, merging, and exact long-text chunking.

**Risks:** UTF-16 offset corruption, punctuation/whitespace loss, Russian and
Ukrainian ambiguity, surrogate-pair splitting, excessive language switching.

**Acceptance:** segments are contiguous and cover the exact original string;
chunks concatenate to that string, stay within their limit, and preserve code
points; tests cover all four languages, mixed text, ambiguity, punctuation,
emoji, offsets, and boundary strategies.

**Verification:** focused analysis/intake tests followed by `./gradlew
ktlintCheck testDebugUnitTest lintDebug assembleDebug`.

## Milestone 3: provider boundary and coordination — complete

**Dependencies:** milestone 2 domain document.

**Work:** define the focused provider/session contracts and typed safe errors;
implement the coordinator, fake provider, automatic start, replacement,
generation-based stale-event rejection, stop, replay, rate changes, and close.

**Risks:** lifecycle races, non-idempotent stop, stale callbacks mutating a new
session, provider-specific concepts leaking into the domain.

**Acceptance:** fake-provider tests demonstrate preparation/start/completion,
all errors including missing `uk-UA`, stop/replay, speaking-rate restart, rapid
replacement, stale suppression, and resource closure.

**Verification:** focused coordinator/fake tests followed by the standard
format, unit, lint, and assemble commands.

## Milestone 4: Android TTS provider — complete

**Dependencies:** milestones 2 and 3 plus Android `TextToSpeech`.

**Work:** add a testable engine adapter, lazy initialization, local
locale/voice preflight, chunk rendering with rebased `LocaleSpan` ranges,
dominant locale, callback-driven ordering, degraded plain-text fallback, stop,
and shutdown.

**Risks:** engine-specific span behavior, missing language data, synchronous
request rejection, stale utterance callbacks, improper shutdown.

**Acceptance:** renderer tests verify exact spans including adjacent Russian
and Ukrainian; fake-engine tests verify initialization, availability, missing
voices, ordering, fallback, failure, stop, completion, and stale callbacks.

**Verification:** provider/renderer tests under Robolectric SDK 35, then the
standard format, unit, lint, and assemble commands.

## Milestone 5: Activity, ViewModel, and UI — complete

**Dependencies:** working coordinator and Android TTS provider.

**Work:** connect `onCreate` and `onNewIntent` through a retained ViewModel;
show exact text and speech state; add safe messages, Stop, Replay, and a
0.5x–2.0x rate slider; prevent stale process restoration from auto-replaying.

**Risks:** duplicate speech after recreation, process-death replay, UI/source
text divergence, active speech leaking past ViewModel cleanup.

**Acceptance:** ViewModel/Robolectric tests cover cold share, direct launch,
invalid and repeated shares, controls, Activity recreation, process
restoration, and cleanup; UI and APK compile; backups remain explicitly
disabled on all supported Android versions.

**Verification:** focused UI/lifecycle tests followed by `./gradlew ktlintCheck
testDebugUnitTest lintDebug assembleDebug`.

## Milestone 6: final verification — complete

**Dependencies:** all functional milestones complete.

**Work:** run the complete check matrix; inspect the APK and merged manifest;
review imports, lifecycle, security, dependencies, logging, text preservation,
dead code, and Git state; recheck `adb`; finish setup and device documentation.

**Risks:** physical-engine behavior cannot be inferred from Robolectric;
version-availability lint notices can change after the approved toolchain is
pinned; no connected device means actual audio remains unverified.

**Acceptance:** `ktlintCheck`, 52 unit/Robolectric tests, lint, assemble, and
`check` pass; APK contains the share target and no Internet/platform runtime
permissions; security/import scans are clean; device limitations and
version-only lint notices are recorded; working tree is clean after the final
local commit.

**Verification:** `./gradlew ktlintCheck`, `./gradlew testDebugUnitTest`,
`./gradlew lintDebug`, `./gradlew assembleDebug`, `./gradlew check`, `adb
devices`, AAPT manifest inspection, `rg` security/import scans, `git diff
--check`, and `git status`.

## Milestone 7: playback continuation from device feedback — complete

**Dependencies:** version 1 provider/session boundary and Android API 26
`UtteranceProgressListener.onRangeStart`.

**Work:** add provider-neutral progress ranges and request start offsets; map
Android chunk-local timing back to source offsets; make rate changes resume at
the current range; turn Stop into Stop/Continue while keeping Replay as an
explicit start from offset zero; document timing and language-engine limits.

**Risks:** some TTS engines do not emit range timing, callbacks arrive from
multiple threads, the current word can be repeated, and invalid offsets must
never split a UTF-16 surrogate pair.

**Acceptance:** coordinator, chunker, fake-engine, provider, and ViewModel tests
cover offset preservation, Stop/Continue, rate continuation, Replay reset,
source-range mapping, chunk fallback, Unicode boundaries, stale events, and
resource cleanup; all format, 57 unit/Robolectric tests, lint, assemble, and
check tasks pass.

**Verification:** focused playback tests, then `./gradlew ktlintCheck
testDebugUnitTest`, `./gradlew lintDebug assembleDebug`, `./gradlew check`, APK
manifest inspection, security scans, local commit, and push to `origin/main`.

## Milestone 8: dark defaults, silent emoji, and local ML detection — complete

**Dependencies:** completed version 1.1, bundled ML Kit Language Identification
`17.0.6`, and the existing deterministic segmenter as an offline fallback.

**Work:** make the Material 3 dark color scheme the unconditional default;
add provider-neutral `speakEmoji=false` request behavior and replace emoji with
same-length whitespace only at synthesis rendering time; add an asynchronous
language-analysis boundary backed by bundled on-device ML Kit; classify
individual Cyrillic/Latin lexical ranges while restricting results to the four
supported locales; preserve strong script evidence and deterministic fallback;
serialize rapid share analysis in the ViewModel; bump the app to version 1.2.

**Dependency decision:** use `com.google.mlkit:language-id:17.0.6` because the
platform has no comparable language-identification model. The bundled variant
is chosen over the Google Play Services variant so first use is offline and
does not wait for a model download. It increases APK size but requires no API
key, account, backend, or Internet permission. No coroutine Task adapter is
added; the small bridge uses Kotlin suspension directly.

**Risks:** ML Kit assumes each submitted sample contains one language and does
not segment a mixed sentence; single words can have low confidence; analysis
is asynchronous and stale results must not replace a newer share; emoji
filtering must not change UTF-16 offsets; a TTS engine can still ignore correct
`LocaleSpan` ranges.

**Acceptance:** exact displayed text and source ranges remain unchanged; common
emoji, modifiers, flags, keycaps, and ZWJ sequences are absent from submitted
speech text; punctuation and line breaks remain; dark colors are used
regardless of system theme; fake-detector tests cover all four languages,
unsupported/low-confidence predictions, ML failure fallback, repeated tokens,
and rapid replacement; 69 JVM/Robolectric tests pass; the merged APK has no
Internet permission; all format, unit, lint, assemble, and check tasks pass.

**Verification:** focused ML/filter/ViewModel tests, then `./gradlew
ktlintCheck testDebugUnitTest`, `./gradlew lintDebug assembleDebug`, `./gradlew
check`, AAPT manifest inspection, APK size/hash comparison, dependency and
security scans, device checklist update, local commit, and push to
`origin/main`.

## Milestone 9: reliable mixed-language playback — complete

**Dependencies:** version 1.2 hybrid analysis, source-range speech segments,
Android TTS callback sequencing, and AndroidX Test JUnit 1.3.0/Runner 1.7.0 as
test-only device infrastructure.

**Work:** retry unresolved lexical samples using a nearby same-script phrase;
retain exact offsets and deterministic fallback; split size-limited Android TTS
chunks at detected locale boundaries; call `setLanguage()` for each resulting
playback unit while retaining `LocaleSpan`; add the reported Russian/English
sentence as JVM and real bundled-model device regressions; bump to version 1.3.

**Root cause:** the reported `Share Sheet` range already defaulted to `en-US`,
but the connected phone used Google TTS with a `ru-RU` default and pronounced
the whole accepted spanned request with that baseline voice. Android documents
`setLanguage()` as the explicit next-utterance locale mechanism, while
`LocaleSpan` behavior is engine-dependent.

**Risks:** explicit language boundaries can add a short audible pause; ML Kit
still assumes each sample has one language; frequent genuine language switches
must remain ordered and must not break Stop/Continue progress offsets.

**Acceptance:** the exact reported sentence produces alternating `ru-RU`,
`en-US`, `ru-RU`, `en-US` playback units whose concatenation equals the source;
the real bundled model identifies both `Android Studio` and `Share Sheet` as
English on a connected device; all unit, format, lint, build, check, and device
tests pass; the final APK retains the zero-network manifest.

**Verification:** focused analyzer/provider tests, `./gradlew ktlintCheck
testDebugUnitTest`, `./gradlew lintDebug assembleDebug`, `./gradlew check`,
`./gradlew connectedDebugAndroidTest`, AAPT/security scans, install/share smoke
test on the connected phone, local commit, and push to `origin/main`.

## Milestone 10: contextual switch smoothing and queued transitions — complete

**Dependencies:** version 1.3 hybrid analyzer, locale-homogeneous Android TTS
units, and the connected real-model device regression.

**Work:** reproduce the reported false Ukrainian `просили` range; add a
sequence-level correction for an isolated ML-only language switch surrounded
by the same locale; preserve strong deterministic evidence and multiword
language islands; submit all locale units to Android TTS up front using
`QUEUE_FLUSH` followed by `QUEUE_ADD`; document the remaining platform limits
around utterance-boundary silence and per-locale voice identity; bump to 1.4.

**Root causes:** ML Kit evaluates short lexical samples independently and can
assign a high-confidence Ukrainian result to an ambiguous Russian word. The
previous provider also waited for `onDone` before submitting the next locale,
adding an avoidable callback/scheduling gap. Different timbres are not a
classification bug: Android `setLanguage()` selects the installed engine's
default voice for each locale.

**Risks:** over-smoothing could erase a real one-word language switch;
prequeued callback handling must remain ordered and stoppable; an engine may
still insert silence or select unrelated voice families at locale changes.

**Acceptance:** the exact reported tail remains entirely `ru-RU` with the real
bundled model; strong single-word evidence and multiword language islands are
retained; all locale units exist in the engine queue before the first callback
with one flush followed by additions; source reconstruction, progress, Stop,
Continue, Replay, and rate behavior remain covered; format, unit, lint, build,
check, and two connected device tests pass.

**Verification:** focused analyzer/provider regressions, `./gradlew ktlintCheck
testDebugUnitTest`, `./gradlew lintDebug assembleDebug`, `./gradlew check
assembleDebug`, `./gradlew connectedDebugAndroidTest`, AAPT/security scans,
install/share smoke test, listening checklist, local commit, and push to
`origin/main`.

## Milestone 11: punctuation pauses and decimal semantics — complete

**Dependencies:** version 1.4 ordered Android TTS units, exact UTF-16 source
ranges, and Android API 21 `TtsSpan`/silent-utterance support.

**Work:** reproduce `PlayStation 5 — 5,03 ГБ`; annotate bounded comma/point
decimals with their integer and fractional parts; exclude multi-separator
versions; split em/en dashes into 300 ms source-backed silent utterances; keep
queue ordering, progress, Stop/Continue, and sanitized failures; bump to 1.5.

**Dependency decision:** use only Android platform APIs.
`TtsSpan.DecimalBuilder` supplies semantic decimal metadata and
`TextToSpeech.playSilentUtterance` supplies deterministic queueable silence, so
no text-normalization or number-to-words dependency is justified.

**Risks:** installed engines can differ in their spoken decimal grammar;
overbroad number matching could misclassify version strings; a silent-utterance
failure must terminate the session safely; fixed silence must remain natural at
different speech rates.

**Acceptance:** exact displayed text and offsets remain unchanged; `5,03` and
`5.03` carry a decimal `TtsSpan` with `5`/`03`; `1.2.3` is not marked; the dash
is replaced only in the playback queue by one 300 ms silent unit; queue modes,
source progress, completion, rejection, and prior controls remain covered; all
format, 79 unit/Robolectric tests, lint, build, check, and connected tests pass.

**Verification:** focused renderer/provider regressions, `./gradlew ktlintCheck
testDebugUnitTest`, `./gradlew lintDebug assembleDebug`, `./gradlew check
assembleDebug`, `./gradlew connectedDebugAndroidTest`, AAPT/security scans,
install and exact-share smoke test, listening checklist, commit, and push.

## Milestone 12: foreground speech playback — complete

**Dependencies:** version 1.5 provider-neutral coordinator, resumable source
offsets, Android TTS provider, and the existing single-task share Activity.

**Work:** move the language analyzer, coordinator, provider, and active speech
state out of `ReaderViewModel` into a service-owned playback controller; add a
non-exported `SpeechPlaybackService` with the `mediaPlayback` foreground type;
promote the service before analysis/synthesis starts; expose only a local bound
client to the Activity; add a privacy-safe ongoing notification with Stop or
Continue and Replay actions; retain replacement-generation and exact-text
semantics; release Android TTS only when the service is destroyed; integrate
audio focus without adding a background service, wake lock, network access, or
text persistence; bump the application to version 1.6.

**Platform decision:** use the Android framework `Service`, `AudioManager`, and
AndroidX Core notification/service compatibility APIs already supplied by the
existing dependency set. Android 14+ requires both `FOREGROUND_SERVICE` and
`FOREGROUND_SERVICE_MEDIA_PLAYBACK` manifest permissions and a declared
`mediaPlayback` type. Neither permission is runtime-granted. Version 1.6 does
not request `POST_NOTIFICATIONS`: Android permits an FGS to launch without it,
and the service notice remains visible in the system task manager on Android
13+ when notification-drawer permission is unavailable.

**Lifecycle contract:** valid share, Replay, or Continue is always routed
through `startForegroundService()` from the visible Activity or a notification
action. The service calls `startForeground()` synchronously before asynchronous
analysis. The ViewModel binds for state and commands but unbinding or Activity
recreation never closes the controller. Completion and terminal error remove
the foreground notification and stop the started-service lifetime; process
death does not restore text or restart speech.

**Risks:** the system can still kill the process under exceptional memory or
OEM power-management pressure; Android TTS engines differ in their own
screen-off behavior; a foreground-start path must never begin speech before
the notification is posted; notification actions must not expose source text;
service/Activity races must not duplicate a share or lose the latest state.

**Acceptance:** speech ownership is service-only; Activity recreation,
backgrounding, and screen-off do not close the provider or stop an active
session; a replacement share still cancels stale analysis/session callbacks;
Stop/Continue, Replay, and rate continuation retain exact source positions;
the notification contains no shared text; the merged manifest contains only
the two required FGS permissions and no Internet/network-state permission;
focused controller/service/ViewModel regressions, all JVM/Robolectric tests,
format, lint, build, check, connected tests, install/share smoke, and a timed
screen-off playback test pass where the device environment permits.

**Verification:** focused playback-controller and service tests,
`./gradlew ktlintCheck testDebugUnitTest`, `./gradlew lintDebug assembleDebug`,
`./gradlew check assembleDebug`, `adb devices`,
`./gradlew connectedDebugAndroidTest`, AAPT permission/service inspection,
install/share/screen-off smoke testing, security scans, documentation review,
local commit, and push to `origin/main`.

## Milestone 13: sentence-aware Cyrillic language decoding — complete

**Dependencies:** version 1.6 hybrid ML analyzer, exact UTF-16 lexical ranges,
the bundled offline ML Kit detector, and the deterministic Russian/Ukrainian
fallback.

**Work:** replace isolated-token-only Russian/Ukrainian smoothing with a
sentence-scoped sequence decoder. Retain token-level ML scores, use the
difference between Russian and Ukrainian candidates, add a sentence-level
Cyrillic language prior, and apply a transition penalty so weak one-to-several
word islands do not change the TTS locale. Keep unique Russian/Ukrainian
characters authoritative, reduce the switch penalty at quotation and clause
boundaries, leave Latin-language analysis independent, and preserve every
source range and character. Bump the application to version 1.7.

**Risks:** excessive smoothing can erase a genuine short Russian/Ukrainian
quotation; weak smoothing can retain the original false switches; the generic
ML model can assign misleading confidence to closely related languages; added
sentence inference must remain cancellable, cached, offline, and free of text
logging.

**Acceptance:** a Russian sentence remains Russian when one, two, or several
weak lexical predictions say Ukrainian; the inverse behavior protects an
Ukrainian sentence from weak Russian islands; close `ru`/`uk` scores follow
sentence context; unique-letter evidence and strongly supported quoted
phrases can still switch; English/German ranges remain unchanged; exact source
coverage, cancellation, fallback, and caching invariants pass. All focused
tests, `ktlintCheck`, JVM/Robolectric tests, lint, debug build, `check`, APK
permission inspection, security scans, and real bundled-model device
regressions pass.

**Verification:** focused analyzer/decoder regressions, `./gradlew ktlintCheck
testDebugUnitTest`, `./gradlew lintDebug assembleDebug`, `./gradlew check`,
AAPT permission inspection, source/diff/security review, local commit, and
push. After the user's later authorization, run `connectedDebugAndroidTest`,
install the final APK, exercise cold and repeated share intents, and inspect
app-scoped error output.

## Milestone 14: resilient TTS recovery and bounded diagnostics — complete

**Dependencies:** version 1.7 retained source offsets, Android TTS provider,
foreground-service audio-focus recovery, and provider-neutral typed errors.

**Work:** preflight only locale segments intersecting the unread source range;
cache successful locale/voice checks for the current engine; distinguish
missing data, unsupported locale, missing local voice, and temporary service
failure; on an all-locale ambiguous failure retry after 200 ms, then recreate
the engine after 500 ms and retry once; recover a post-preflight `setLanguage`
failure through the same bounded path. Record provider, operation, sanitized
technical code, locale tags, start reason, recovery count, and timestamp in one
replace-only diagnostic record. Expose expand, copy, and Clear controls and
delete the record automatically after seven days. Bump the application to 1.8.

**Privacy/storage decision:** use platform `SharedPreferences` for exactly one
small structured record. Do not store shared text, offsets, request bodies,
stack traces, credentials, or an append-only log. A new failure clears and
replaces the previous record; a scheduled expiry and load-time validation bound
retention without WorkManager, a database, a new permission, or dependency.

**Risks:** Android reports `LANG_NOT_SUPPORTED` both for genuine lack of
support and some connection failures; unbounded retry could delay real errors;
cached availability could hide a dead engine; diagnostics could accidentally
capture source content; recovery must not restart from offset zero.

**Acceptance:** Continue/rate/audio-focus recovery requests only remaining
locales and retains the current UTF-16 offset; repeated successful preflight
does not query the engine again; a temporary failure retries and recreates the
engine within fixed limits; persistent missing/unsupported data remains a
typed terminal error; Android callback service failures remain distinct from
synthesis failures; exactly one text-free diagnostic survives recreation,
expires after seven days, and clears on request; format, unit/Robolectric,
lint, debug build, Gradle `check`, permission, logging, secret, and diff checks
pass.

**Verification:** focused coordinator/provider/service/diagnostic-store tests,
`./gradlew ktlintCheck testDebugUnitTest`, `./gradlew lintDebug assembleDebug`,
`./gradlew check assembleDebug`, AAPT permission inspection, source/log/secret
scans, local commit, and push. Physical-device reproduction of a rare external
TTS process interruption remains a later manual check.

## Milestone 15: security hardening — complete

**Dependencies:** version 1.8 recovery behavior, exact-text invariants, and the
local-only Android provider.

**Work:** require an explicitly enumerated non-network Android voice before
every speech submission; reject oversized and pathologically alternating
shared input; run analysis on a bounded background dispatcher; replace repeated
context scans with linear passes; bound the per-analysis ML cache; move to API
37 and patched Gradle/AGP/Kotlin versions; pin the wrapper checksum; add strict
dependency locks and checksum/signature verification; adopt the stable
`io.github.uponom.multilingualttsreader` application ID; and make distributable
release packaging require externally supplied signing credentials. Bump the
application to 1.9.

**Risks:** an installed TTS engine is an external component and can misreport
its voice behavior; limits must not alter accepted text or UTF-16 ranges;
off-main analysis must retain cancellation and stale-result suppression;
dependency verification data can become a rubber stamp if updates are not
reviewed; an application ID or signing-key change after publication breaks the
Android update path.

**Acceptance:** no text reaches `speak()` unless the exact locale has a
successfully selected advertised-local voice; accepted input is exact and
within fixed length/script-run bounds; adversarial analysis has bounded cache
and linear context resolution; the strict locked build works offline; API 37
and patched toolchain versions build successfully; debug packaging remains
available; release packaging fails without all external signing inputs; the
final APK retains no Internet/network-state permission or signing material.

**Verification:** focused intake/analyzer/provider tests, strict offline Gradle
configuration, the standard format/unit/lint/debug/check tasks, APK manifest
and certificate inspection, wrapper/key/checksum review, secret/log scans, and
`git diff --check`. Audible voice behavior and installed-engine honesty still
require a physical device and are not claimed by local tests.

## Deliberate non-goals and unresolved assumptions

Version 1.x excludes cloud/network providers, credentials, accounts, history,
database, OCR, translation, analytics, accessibility services,
user-selectable voice configuration, native pause/resume, dynamic plugins, and
generic HTTP builders. Version 1.9 has no settings screen or user-setting
persistence: dark theme and silent emoji are deliberate defaults until that UI
is designed. The
single expiring failure diagnostic is operational state, not a user setting.
English defaults to `en-US`; `en-GB` remains a source-level extension. UI text
is English. Rate is not persisted. Actual voice quality, residual boundary
pauses, cross-locale timbre consistency, and audible emoji silence remain
dependent on the installed Android TTS engine and require physical-device
validation. A consistent multilingual persona is deferred to a provider that
exposes that capability explicitly.
