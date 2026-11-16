# Product specification

## Goal

Receive text shared through Android `ACTION_SEND` with MIME type `text/plain`,
display it unchanged, and automatically read it aloud. The same Activity must
handle both a cold start and a new share delivered to the existing task.

## Version 1 behavior

1. The app is visible in the Android Share Sheet for `text/plain`.
2. A valid nonblank `Intent.EXTRA_TEXT` is displayed exactly and spoken
   automatically.
3. The user can stop, continue, replay, and select a rate from 0.5x to 2.0x.
4. Russian, Ukrainian, English, and German may occur in the same sentence.
5. Direct launch explains that text must be sent with Android Share.
6. Missing or blank text, unavailable locale data, missing voices, TTS
   initialization errors, and synthesis failures produce concise messages that
   never include the shared text.
7. Version 1.2 uses a dark color scheme regardless of the system theme.
8. Emoji remain visible in the exact source text but are silent by default.
9. Bundled on-device ML language identification refines lexical ranges; weak,
   unsupported, or failed inference uses deterministic fallback.
10. Version 1.3 retries unresolved lexical samples with same-script phrase
    context and explicitly changes the Android TTS locale at every detected
    language boundary.
11. Version 1.4 smooths isolated weak ML switches inside stable same-script
    context and prequeues locale units to reduce app-introduced boundary delay.
12. Version 1.5 assigns a 300 ms semantic pause to long dashes and marks decimal
    numbers for locale-aware synthesis without changing their source text.
13. Version 1.6 continues active speech when the Activity is backgrounded or
    the screen is turned off by running the current session in a visible
    `mediaPlayback` foreground service. The notification contains controls but
    never includes the shared text.
14. Version 1.7 resolves Russian/Ukrainian decisions across each sentence,
    suppressing weak short language islands in either direction while
    retaining authoritative unique letters and sufficiently supported quoted
    or clause-bounded insertions. Latin ranges remain independent.
15. Version 1.8 retries temporary Android TTS disconnections, recreates the
    engine when a bounded retry fails, and continues from the retained source
    position. Continue validates only locales present in unread ranges.
16. Version 1.8 distinguishes missing language data, unsupported locales,
    missing local voices, and temporary TTS service failures. The UI can show
    and copy one sanitized last-failure record without shared text.
17. Version 1.9 accepts at most 100,000 UTF-16 code units and 20,000
    Cyrillic/Latin/neutral script runs. Oversized or pathologically alternating
    input is rejected with a text-free message before language analysis.
18. Version 1.9 performs language analysis on a bounded background dispatcher,
    limits the per-analysis ML prediction cache to 2,048 samples, and uses
    linear-time contextual lookups while preserving exact accepted text.
19. Version 1.9 explicitly selects a non-network Android voice for every speech
    unit. If the engine cannot enumerate or accept such a voice, playback fails
    closed before any shared text is submitted to synthesis.

Changing the rate while speaking restarts synthesis at the most recent source
range reported by the provider and uses the selected rate. Stop retains that
position and changes the same control to Continue. Replay always starts at
offset zero. A new share stops and replaces the active session.

Android TTS has no native pause/resume API. Version 1.1 implements Continue as
a new request beginning at the latest `onRangeStart` offset. The current word
may be repeated. If an engine supplies no timing ranges, playback resumes at
the beginning of the current chunk.

## Supported locales

- Russian: `ru-RU`
- Ukrainian: `uk-UA`
- English: `en-US`
- German: `de-DE`

`en-GB` is an intended source-level extension but is not part of version 1.

## Privacy and security

The application is local-only, requests no Internet permission, stores no text
history, and includes no app-owned telemetry or crash-reporting SDK. Shared
text is not logged. Backups are disabled so a future credential design cannot
accidentally inherit an unsafe backup policy.

Version 1.8 persists at most one sanitized failure diagnostic. It contains the
provider identity, operation, typed error, locale tags, start reason, recovery
count, and timestamp, but no shared text, text offsets, stack trace, or secret.
The next failure overwrites it; it expires automatically after seven days and
can be cleared immediately from the UI.

Version 1.9 bounds untrusted shared input before analysis and repeats the same
validation at the foreground-service command boundary. Accepted input is not
trimmed, normalized, or reconstructed. The Android provider relies only on
voices whose platform metadata says that no network connection is required;
the installed TTS engine is still an external Android component and must be
chosen and trusted by the device owner.

Version 1.6 declares only the normal foreground-service permissions required
by Android for `mediaPlayback`. It does not request microphone, storage,
contacts, accessibility, wake-lock, or notification runtime access. On Android
13+, a denied or unavailable notification permission can hide the service
notification from the drawer, but Android still exposes the foreground service
in the system task manager.

The bundled ML Kit model processes input text on-device and does not require a
model download. ML Kit's privacy documentation states that input and output are
not sent to Google, but the SDK may collect diagnostic/utilization metrics and
identified languages. The app explicitly removes the dependency's transitive
Internet and network-state permissions. A future release process must still
review the current Google Play Data safety disclosure requirements.

Future cloud providers use credentials supplied by the user. They must store
secrets with Android Keystore-backed encryption and exclude them from logs,
URLs, diagnostics, backups, and source control. Version 1 contains neither
credentials nor network infrastructure.

## Non-goals

Accounts, synchronization, translation, OCR, history, a database, Accessibility
Service, cloud TTS, user-selectable voice configuration, dynamic plugins,
arbitrary HTTP adapters, app analytics, advertisements, a settings screen, and
user-setting persistence are out of scope. Dark theme and silent emoji are
fixed defaults until settings are implemented. Automatic local-voice selection
is a security control, not a user-facing voice feature.

## Manual device checklist

- Confirm the app appears for shared `text/plain` and not unrelated MIME types.
- Share Russian, Ukrainian, English, and German samples separately.
- Share Russian/Ukrainian and four-language mixed samples.
- Share `После создания открыть проект в Android Studio и проверить
  сборку и Share Sheet` and confirm both Latin phrases use English
  pronunciation.
- Share `Assassin's Creed IV Black Flag Resynced получила крупный
  патч: Ubisoft добавила функцию, о которой просили многие игроки`
  and confirm `просили` remains Russian.
- Share `PlayStation 5 — 5,03 ГБ`; confirm a noticeable pause at the dash
  and that the decimal separator is represented in the spoken number.
- Compare comma and point decimals such as `5,03` and `5.03`; wording may vary
  by locale/engine, but neither may collapse into an unrelated integer.
- Put the device in light mode and confirm the app remains dark from launch.
- Verify whitespace, paragraphs, quotes, punctuation, emoji, and word order.
- Share smileys, flags, keycaps, skin tones, and family ZWJ sequences; confirm
  they remain displayed but are not spoken.
- Share emoji-only text and confirm silent completion without an error.
- Compare ambiguous English/German and Russian/Ukrainian words against the
  previous deterministic build; record any unexpected ML classifications.
- Read several entirely Russian sentences containing ambiguous shared
  vocabulary and confirm that no one-to-several-word Ukrainian voice islands
  appear.
- Repeat with entirely Ukrainian sentences and confirm that weak Russian
  predictions do not interrupt the Ukrainian voice.
- Read a real Russian/Ukrainian quotation separated by quotes, a colon, or a
  long dash and confirm that a strongly supported insertion can still switch.
- Share text longer than the TTS engine input limit and confirm ordered speech.
- Share exactly 100,000 UTF-16 code units and confirm it is accepted unchanged;
  share 100,001 and confirm it is rejected without synthesis or text leakage.
- Use an engine/locale with only network voices (or simulate one) and confirm
  playback fails before the engine receives shared text.
- Share a text long enough to play for at least two minutes, turn the screen
  off, wait at least one minute, and confirm speech continues uninterrupted.
- While the screen is off, use the notification action to Stop; then Continue
  and verify playback resumes from the retained source range.
- Background and reopen the Activity during speech; verify the displayed state
  reconnects without replaying the share or restarting from the beginning.
- Swipe the Activity task away while speech is active and confirm foreground
  playback continues; then stop it from the notification.
- Force-stop the app and confirm speech stops and is not restored automatically.
- Share again while the Activity exists and while speech is active.
- Exercise Stop/Continue, Replay, and rate changes during and after speech;
  confirm Continue and rate changes do not restart the complete document.
- Interrupt playback briefly with another audio app or notification; confirm
  automatic recovery retains the current position without a false missing-pack
  error.
- Stop inside the final single-language part of a mixed document and press
  Continue; confirm a language used only in an already-read part does not block
  playback.
- Trigger or simulate a TTS error, expand `Technical details`, confirm the
  copied diagnostic contains no shared text, then verify Clear removes it.
- Recreate the Activity through rotation or another configuration change.
- Kill and restart the process, confirming no automatic stale replay.
- Remove or disable a required language/voice and verify the error.
- Try more than one installed TTS engine and record pronunciation and the pause
  length at explicit language boundaries. Expect locale voices to have
  potentially different timbres; the Android provider cannot promise one voice
  identity across all four locales.
