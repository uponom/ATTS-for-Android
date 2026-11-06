# AGENTS.md

## Project

Multilingual TTS Reader is a focused Android application written in Kotlin.

Its primary purpose is to receive shared text through Android ACTION_SEND and
read multilingual text aloud.

## Development principles

- Keep the application small and narrowly focused.
- Prefer Android platform APIs over additional dependencies.
- Do not add features outside the documented scope.
- Preserve the original shared text exactly.
- Separate language analysis, TTS synthesis and playback.
- Keep provider-specific behavior outside the core domain layer.
- Local Android TTS is the default provider.
- Cloud providers must be optional.
- Never hard-code API keys.
- Never log secrets or complete shared text.
- Avoid unnecessary Android permissions.

## Initial technical direction

- Kotlin
- Gradle Kotlin DSL
- Jetpack Compose for the minimal UI
- Android TextToSpeech
- SpannableString and LocaleSpan
- coroutines
- minSdk 26 unless a documented requirement justifies another value

Supported speech locales in version 1 are `ru-RU`, `uk-UA`, `en-US`, and
`de-DE`. Cyrillic must not be treated as Russian without applying the
Russian/Ukrainian rules documented in `docs/ARCHITECTURE.md`.

Version 1.2 uses bundled ML Kit Language Identification behind
`LanguageDetector`. Keep the deterministic fallback, script restrictions,
confidence threshold, exact UTF-16 ranges, cancellation, and stale-analysis
suppression when changing this pipeline.

Russian/Ukrainian decisions are sentence-aware in version 1.7. Keep candidate
confidence margins, sentence priors, transition penalties, authoritative
unique-character evidence, local phrase priors at soft quotation/clause
boundaries, and independent Latin analysis when changing the decoder. Do not
return to isolated-token-only classification.

Version 1.8 treats an all-locale `LANG_NOT_SUPPORTED` result as potentially
transient. Keep bounded retry/recreation, remaining-range locale preflight,
per-engine availability caching, typed error distinctions, and exact resume
offsets when changing the Android TTS provider.

## Architecture constraints

The core model must not depend on:

- Android TextToSpeech classes;
- Azure SDKs;
- HTTP libraries;
- provider-specific credential formats.

Provider implementations may depend on these APIs.

## Quality requirements

For every implementation task:

1. Keep the project buildable.
2. Run relevant unit tests.
3. Run Android lint when practical.
4. Explain significant architectural changes.
5. Do not silently replace documented requirements.

## Required commands

Before completing a milestone, run the focused tests and then, when applicable:

```shell
./gradlew ktlintCheck
./gradlew testDebugUnitTest
./gradlew lintDebug
./gradlew assembleDebug
```

Run `./gradlew check` for final verification. Run `connectedDebugAndroidTest`
only when `adb devices` reports an available device or emulator. Never claim
device behavior was verified when no device was present.

## Durable repository rules

- Update `docs/PROGRESS.md` after each milestone and whenever a blocker changes.
- Preserve UTF-16 source offsets and verify that document/chunk concatenation
  exactly equals the received string.
- Emoji filtering must happen only in speech rendering, preserve UTF-16 length,
  and never change the displayed `SpeechDocument.originalText`.
- Keep the bundled ML model offline. The final APK must not contain Internet or
  network-state permissions; verify this after every ML Kit dependency update.
- Keep complete shared text out of logs, exceptions, diagnostics, and test
  failure messages intended for production.
- Keep failure diagnostics to one sanitized record, overwrite rather than
  append, expire it after seven days, and retain the user-visible Clear action.
- Keep the analyzer, coordinator, and active TTS provider owned by
  `SpeechPlaybackService`; UI and ViewModel code may only bind and send
  commands. Never place shared text in the playback notification or its action
  `PendingIntent`s.
- Retain the `mediaPlayback` foreground-service type and only its two required
  normal permissions. Do not add `POST_NOTIFICATIONS` or `WAKE_LOCK` without a
  separately documented and device-verified need.
- Do not add `INTERNET`, storage, microphone, contacts, or accessibility
  permissions without a documented product requirement.
- Keep `local.properties`, SDK paths, signing material, credentials, and
  provider request bodies out of Git.
- Review `git diff --check`, the staged diff, and secret/logging scans before
  each milestone commit.
- Do not add cloud-provider scaffolding until a real provider is implemented.
- Do not weaken tests or lint configuration to make a check pass.
