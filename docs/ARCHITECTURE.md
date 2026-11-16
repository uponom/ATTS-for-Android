# Architecture

## Pipeline

`Intent` -> share adapter -> exact-text validation -> asynchronous hybrid
language analysis -> `SpeechDocument` -> `SpeechCoordinator` -> selected
provider -> range-preserving speech filtering/rendering -> session events ->
UI state.

The single app module uses package boundaries rather than speculative Gradle
modules. Pure Kotlin domain, analysis, chunking, and coordination code remains
independent of Android TTS and can be extracted later without redesign.

## Domain model and invariants

`SpeechDocument` owns the exact original `String`. `SpeechSegment` stores an
end-exclusive UTF-16 source range, a BCP-47 locale tag, confidence, and a set of
detection reasons. Segments are immutable, ordered, nonempty, nonoverlapping,
contiguous, and cover the whole string. Text is never reconstructed from
tokens. Semantic segment types are intentionally omitted because version 1 has
no consumer for them.

The intake stage rejects blank input, input longer than 100,000 UTF-16 code
units, and input containing more than 20,000 Cyrillic/Latin/neutral script
runs. It checks the `CharSequence` length before creating a `String` and repeats
validation at the service-command boundary. Accepted characters are copied
exactly without trimming, normalization, or reconstruction. Android offsets
and `LocaleSpan` use UTF-16 indices, so the analyzer and chunker use the same
coordinate system and avoid splitting a surrogate pair.

## Hybrid language analysis

The scanner separates Cyrillic, Latin, and neutral runs while retaining exact
ranges. Ukrainian-only letters (`і`, `ї`, `є`, `ґ`) and Russian-only markers
(`ы`, `э`, `ё`, `ъ`) provide strong evidence. Small fixed word lists provide
additional Russian/Ukrainian and English/German evidence. Shared or unknown
words inherit the nearest classified run of the same script, preferring the
left on a tie. Cyrillic without evidence defaults to `ru-RU`; Latin defaults to
`en-US`.

Version 1.2 keeps these rules as the deterministic fallback and adds an
asynchronous `LanguageAnalyzer`. `MlLanguageAnalyzer` sends individual lexical
ranges to the replaceable `LanguageDetector`, accepts only `ru`/`uk` for
Cyrillic and `en`/`de` for Latin, applies a 0.35 confidence threshold, caches
repeated samples up to 2,048 distinct entries per analysis, and uses nearby
same-script context for any unresolved token. Once that bound is reached,
uncached samples use deterministic fallback rather than increasing memory or
model calls. The complete analysis runs on one limited-parallelism background
dispatcher; service/UI state remains main-thread confined.
The phrase retry added in version 1.3 gives terms such as `Share Sheet` more
evidence without submitting a mixed-script sentence. Strong Ukrainian,
Russian, and German characters remain authoritative. Neutral ranges and
merging still preserve complete UTF-16 source coverage.

Version 1.4 adds a conservative sequence-level correction after ML decisions.
An isolated ML-only switch is replaced with the shared locale of its nearest
same-script neighbors when no sentence boundary intervenes. A switch is kept
when deterministic rules provide explicit language evidence or when two or
more adjacent lexical ranges form a genuine language island. Replacements are
calculated from the original decision sequence and applied together so one
correction cannot cascade into another. The correction reason remains in the
domain model for testability without storing or logging source text.

Version 1.7 supersedes that one-token correction for Russian and Ukrainian
with sentence-scoped sequence decoding. For each Cyrillic sentence, the
analyzer retains both supported ML candidate scores rather than only the
winner, obtains a separate prior from the sentence's Cyrillic lexical content,
and combines those signals with deterministic evidence. A small dynamic
program chooses the highest-scoring `ru-RU`/`uk-UA` path while charging for
each locale transition. Quotation marks, colons, semicolons, brackets, and
long dashes split soft-boundary groups and reduce that transition cost. Each
multiword soft-boundary group receives a separate cached ML prior; this lets a
phrase such as `перша мова` survive even when its isolated words and the whole
sentence lean Russian. Russian- and Ukrainian-only characters remain
authoritative. Word list matches contribute evidence but are no longer
unconditional permission for a one-word switch. Sentence-ending punctuation
resets the decoder, and Latin tokens remain outside this Cyrillic context
model. Only locale decisions change: token ranges, neutral text, original
text, and UTF-16 coverage remain untouched.

The production detector wraps [bundled ML Kit Language Identification 17.0.6](https://developers.google.com/ml-kit/language/identification/android).
The bundled model avoids a first-use model download and works offline. ML Kit
assumes each submitted string has one language and cannot directly segment a
mixed sentence, which is why range tokenization remains application-owned. A
detector exception, unsupported result, or low confidence never blocks speech;
the existing deterministic document supplies the fallback decision. Nearest
same-script and neutral-context lookups are precomputed with forward and reverse
passes rather than repeated list scans. This keeps adversarially alternating,
limit-sized input linear in the number of script runs outside the bounded ML
calls.

## Provider boundary

The provider API exposes identity, availability, capabilities, locale/voice
inventory, a request, a stoppable session, and typed events. A session promises
only stop and terminal completion/error. Delivery mode and capabilities record
whether a provider plays directly or produces audio, and whether it supports
multilingual input, streaming, SSML, or optional controls.

Android TTS is a direct-playback provider. A future cloud module can implement
provider-specific synthesis and compose it with an audio player behind the
same session boundary. The common interface will not gain pause/resume or
provider-specific settings until a real provider requires them.

Version 1.8 adds provider-neutral error operation, sanitized technical-code,
and bounded recovery-count metadata. Android-specific numeric/status meanings
remain inside the Android provider. `LANG_MISSING_DATA`, a persistently
unsupported locale, a missing local voice, and a temporary TTS service failure
therefore reach the UI as distinct typed errors without exposing source text.

## Android TTS rendering and fallback

The chunker uses the engine maximum and prefers paragraph, line, sentence, then
whitespace boundaries. Within each size-limited chunk, version 1.4 creates
locale-homogeneous playback units at the existing `SpeechSegment` boundaries.
Before each unit it calls `setLanguage()` explicitly and then `setVoice()` with
the exact preflighted voice whose Android metadata reports
`isNetworkConnectionRequired == false`. It then renders the unit as a
`SpannableString` with its exact rebased `LocaleSpan`. All units are submitted
before playback begins: the first uses `QUEUE_FLUSH` and the rest use
`QUEUE_ADD`. Android therefore owns the ordered queue and the app no longer
waits for an `onDone` round trip before submitting the next language. Required
locales are checked before playback; engine calls are made on the main thread
and tracked with unique utterance IDs. Completion and errors still advance
through ordered callbacks, preserving provider-neutral source progress.

`SpeechRequest.speakEmoji` is provider-neutral and defaults to false. Before an
Android chunk is submitted, `EmojiSpeechFilter` replaces emoji code units,
variation selectors, modifiers, flags, keycaps, tags, and ZWJ sequence parts
with spaces. The filtered string has the same UTF-16 length as the displayed
source, so `LocaleSpan` and progress ranges stay valid. Whitespace-only chunks
complete without a TTS call; the source `SpeechDocument` is never modified.

If a spanned call is rejected synchronously, the provider retries that playback
unit once as plain text using its explicit locale and publishes a degraded
warning. Initialization, locale, voice, submission, synthesis, and lifecycle
failures remain distinct and sanitized. Prequeuing removes the application's
callback gap, but each language remains a separate utterance and the engine can
still add boundary silence.

Successful locale and local-voice checks are cached only for the lifetime of
the current Android TTS engine. A continued request supplies only locales whose
segments intersect the unread source range. When every checked locale returns
the platform's ambiguous `LANG_NOT_SUPPORTED` result, the provider waits 200
ms and checks again. If the connection still appears unavailable, it shuts
down that `TextToSpeech` instance, waits 500 ms, initializes a new one, and
performs one final preflight. A `setLanguage` failure after a successful
preflight follows the same bounded recovery path. Missing language data and a
single unsupported locale are not hidden by retry or fallback.

An empty voice inventory, absence of a locale-matching local voice, or rejection
of the selected local voice is terminal and occurs before `speak()`. This is a
fail-closed policy: the provider does not silently fall back to an engine
default that might require network access. The Android TTS engine is an
external process selected by the device owner, so its implementation remains a
platform trust boundary; the app can enforce advertised metadata and call
ordering but cannot prove how a malicious or defective engine handles text.

The platform voice model does not expose a portable promise that one voice
identity covers all four locales, so explicit switching can also change
timbre. Keeping one persona while changing language is a capability for a
future provider with a true multilingual voice; it cannot be claimed or
reliably emulated by the current Android provider.

## Speech semantics for punctuation and numbers

The exact `SpeechDocument` remains untouched. During Android rendering,
version 1.5 recognizes bounded decimal forms with one comma or point separator
and applies
[`TtsSpan.DecimalBuilder(integerPart, fractionalPart)`](https://developer.android.com/reference/android/text/style/TtsSpan.DecimalBuilder)
to the exact UTF-16 range. A dotted version such as `1.2.3` is deliberately
excluded. This metadata asks the installed engine to synthesize a decimal
rather than silently discarding the separator; the final localized phrase
remains engine-dependent.

An em dash or en dash becomes its own source-backed Android playback unit using
[`playSilentUtterance(300 ms)`](https://developer.android.com/reference/android/speech/tts/TextToSpeech#playSilentUtterance(long,%20int,%20java.lang.String)).
Text before and after it remains in ordered speech units, while the dash itself
is not submitted as speech. The silent unit has a unique utterance ID and source
range, participates in completion/error/stop callbacks, and uses `QUEUE_ADD`
like other noninitial units. This makes the minimum pause deterministic without
changing displayed text, source offsets, Stop/Continue, or Replay behavior.

## Playback position and continuation

`SpeechEvent.Progress` carries provider-neutral source ranges. Android TTS
maps `UtteranceProgressListener.onRangeStart` offsets from the active chunk
back to the original document. The coordinator stores only the latest source
offset: Stop retains it, Continue issues a new `SpeechRequest` at that offset,
Replay resets it to zero, and an in-progress rate change reissues the request
at the retained offset.

This is coordinator-level continuation, not a claim that Android TTS supports
native pause/resume; its `stop()` API discards the active utterance and queue.
The current range can be repeated. Engines only invoke `onRangeStart` when they
provide timing information, so `onStart` records the current chunk boundary as
a deterministic fallback.

Language classification and pronunciation remain separate failure domains.
The Android provider now explicitly selects every detected locale, while a
future multilingual cloud voice may accept the complete document and preserve
cross-language prosody without per-range playback boundaries.

## Lifecycle and state

Version 1.6 gives a non-exported `SpeechPlaybackService` sole ownership of the
language analyzer, coordinator, Android TTS provider, and active state. It is a
started-and-bound foreground service of type `mediaPlayback`: started state
protects active speech when no Activity is visible, while a local binder lets
the ViewModel observe state without copying playback ownership into the UI.

One `singleTask` Activity forwards both `onCreate` and `onNewIntent` to its
ViewModel. Valid shares, Replay, and Continue go through explicit service
commands. The service posts a privacy-safe notification and promotes itself
before running asynchronous analysis or TTS. The ViewModel binds and unbinds
with its own lifetime; `onCleared` disconnects the client but does not close the
service runtime. Activity recreation therefore cannot stop or duplicate speech.

The coordinator still stops the old session before replacement and rejects
stale provider events with generation IDs. Language analysis has a separate
generation and cancellable job, so a late ML result cannot replace a newer
share. The exact newly received text is displayed while analysis is pending.
When playback completes or fails, the service leaves the foreground and drops
its started lifetime; it remains bound only while UI exists. `onDestroy` is the
single place that closes the analyzer, coordinator, and Android TTS provider.
Process death or force-stop does not persist text or resume old speech.

Android 14+ requires `FOREGROUND_SERVICE`,
`FOREGROUND_SERVICE_MEDIA_PLAYBACK`, and the manifest service type
`mediaPlayback`. These are normal permissions. No wake lock is held: the first
implementation relies on foreground process importance and the TTS engine's
audio path, then verifies real screen-off behavior before considering a more
power-intensive permission. No shared text appears in the notification,
PendingIntent extras, logs, exceptions, saved state, or persistent storage.

The service requests audio focus with media usage and speech content before a
new share, Replay, or Continue. User Stop abandons focus. A transient loss stops
the current Android TTS queue and a later gain reissues the request from the
last provider-reported source range; permanent loss leaves playback stopped.
A denied request becomes a sanitized playback error and never starts synthesis.
The service notification is updated by repeating `startForeground()` with the
same ID, not by ordinary notification posting, so version 1.6 does not need the
Android 13 `POST_NOTIFICATIONS` runtime permission.

Each coordinator start records a non-text reason: new share, user Continue,
Replay, rate change, or audio-focus recovery. On a terminal provider error the
controller combines that reason with the provider's sanitized error metadata.
`AndroidFailureDiagnosticStore` persists exactly one record in private
`SharedPreferences`; every new record clears and replaces the previous one.
It schedules deletion at seven days and also prunes an expired or malformed
record when recreated. The UI exposes expand, copy, and Clear actions. Shared
text, source offsets, credentials, stack traces, and provider request bodies
are excluded by construction.

## Defaults and future settings

`AppDefaults` currently fixes dark theme on and emoji speech off. The platform
window theme is dark too, avoiding a light launch flash before Compose. No
user-setting storage or settings screen is added. A future settings milestone can replace
these constants with an immutable settings state without changing language
analysis or provider contracts.

## BYOK extension

The first cloud provider should be a separate source-level module implementing
`SpeechProvider`. Its provider-specific synthesizer may return an audio stream
or file and compose that with an audio-player session; the analysis document,
coordinator, and UI state do not change.

Future provider settings pass nonsecret configuration directly but store BYOK
credentials through a narrow secret-store boundary backed by Android Keystore
encryption. The settings layer retains only an opaque credential reference;
the provider resolves and decrypts it only when starting a request and does not
copy it into the provider-neutral model. Secret values and text must never
enter logs, URLs, exceptions, crash reports, backups, or diagnostic exports.
Cloud modules must declare Internet use explicitly and document transport and
retention behavior. There is no dynamic code loading, generic request builder,
or developer-owned API key.

## Dependency decisions

The build targets API 37 with Gradle 9.8.2, Android Gradle Plugin 9.5.1, and
Kotlin 2.4.21. The Gradle distribution has a pinned SHA-256 checksum. Strict
dependency locks cover the application configurations and settings catalog;
strict verification records dependency checksums and public signing keys. A
dependency update is therefore an explicit reviewed repository change rather
than dynamic version drift. Release signing uses an external dedicated upload
keystore supplied through environment variables, and release packaging is
blocked when the complete signing configuration is absent. No private signing
key or password belongs in the source tree.

- AndroidX Activity, Lifecycle, and Compose implement the minimal UI and
  retained state without a DI or navigation framework.
- Kotlin coroutines provide structured provider/session events and `StateFlow`.
- Bundled ML Kit Language Identification 17.0.6 provides the requested
  on-device statistical model; Android has no comparable platform model. It
  increases the debug APK from about 12 MB to about 18 MB but avoids a runtime
  model download and requires no API key.
- [ML Kit privacy documentation](https://developers.google.com/ml-kit/terms)
  says input text and inference output remain on-device,
  while diagnostic/utilization metrics and identified languages may be
  collected. The library's transitive `INTERNET` and `ACCESS_NETWORK_STATE`
  declarations are removed in the app manifest and verified on the final APK.
- ktlint is build-only formatting enforcement.
- Robolectric is test-only and covers Android Intent/span behavior without a
  device; pure logic uses ordinary JVM tests.
- AndroidX Test JUnit 1.3.0 and Runner 1.7.0 are test-only and run the
  bundled-model regression on a real Android runtime; they add no production
  code or permission.
