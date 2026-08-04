# Product specification

## Goal

Receive text shared through Android `ACTION_SEND` with MIME type `text/plain`,
display it unchanged, and automatically read it aloud. The same Activity must
handle both a cold start and a new share delivered to the existing task.

## Version 1 behavior

1. The app is visible in the Android Share Sheet for `text/plain`.
2. A valid nonblank `Intent.EXTRA_TEXT` is displayed exactly and spoken
   automatically.
3. The user can stop, replay, and select a rate from 0.5x to 2.0x.
4. Russian, Ukrainian, English, and German may occur in the same sentence.
5. Direct launch explains that text must be sent with Android Share.
6. Missing or blank text, unavailable locale data, missing voices, TTS
   initialization errors, and synthesis failures produce concise messages that
   never include the shared text.

Changing the rate while speaking restarts the document from the beginning at
the selected rate. In other states the new rate applies to the next replay or
share. A new share stops and replaces the active session.

## Supported locales

- Russian: `ru-RU`
- Ukrainian: `uk-UA`
- English: `en-US`
- German: `de-DE`

`en-GB` is an intended source-level extension but is not part of version 1.

## Privacy and security

The application is local-only, requests no Internet permission, stores no text
history, and includes no telemetry or crash-reporting SDK. Shared text is not
logged. Backups are disabled so a future credential design cannot accidentally
inherit an unsafe backup policy.

Future cloud providers use credentials supplied by the user. They must store
secrets with Android Keystore-backed encryption and exclude them from logs,
URLs, diagnostics, backups, and source control. Version 1 contains neither
credentials nor network infrastructure.

## Non-goals

Accounts, synchronization, translation, OCR, history, a database, background
services, Accessibility Service, cloud TTS, voice selection, dynamic plugins,
arbitrary HTTP adapters, analytics, and advertisements are out of scope.

## Manual device checklist

- Confirm the app appears for shared `text/plain` and not unrelated MIME types.
- Share Russian, Ukrainian, English, and German samples separately.
- Share Russian/Ukrainian and four-language mixed samples.
- Verify whitespace, paragraphs, quotes, punctuation, emoji, and word order.
- Share text longer than the TTS engine input limit and confirm ordered speech.
- Share again while the Activity exists and while speech is active.
- Exercise Stop, Replay, and rate changes during and after speech.
- Recreate the Activity through rotation or another configuration change.
- Kill and restart the process, confirming no automatic stale replay.
- Remove or disable a required language/voice and verify the error.
- Try more than one installed TTS engine and record `LocaleSpan` behavior.
