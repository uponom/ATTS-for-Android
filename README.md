# Multilingual TTS Reader

Multilingual TTS Reader is a focused Android application that receives shared
plain text and reads it aloud with the device's local Android TTS engine.

Version 1 recognizes Russian (`ru-RU`), Ukrainian (`uk-UA`), English (`en-US`),
and German (`de-DE`) ranges inside the same text while preserving the original
characters, whitespace, punctuation, and order.

Version 1.1 tracks Android TTS range callbacks. Stop changes to Continue and
resumes from the current spoken range; changing the rate while speaking also
continues from that range instead of restarting the document. Engines that do
not provide range timing fall back to the beginning of the current speech
chunk.

Version 1.2 uses a [bundled on-device ML Kit model](https://developers.google.com/ml-kit/language/identification/android)
to refine language detection for exact Cyrillic and Latin lexical ranges, with
the deterministic analyzer as a fallback. The app defaults to a dark theme and
suppresses emoji from speech without changing the displayed source text or its
UTF-16 offsets.

Version 1.3 improves unresolved-word inference with nearby same-script phrase
context. Android TTS also sets the locale explicitly for each detected language
range instead of relying only on `LocaleSpan`, which some engines accept but
ignore. Mixed text such as `... проверить сборку и Share Sheet` therefore
switches to `en-US` before the English phrase.

Version 1.4 suppresses an isolated weak ML language switch when the ranges on
both sides agree, while preserving strong deterministic evidence and genuine
multiword language islands. Locale-homogeneous Android TTS units are queued up
front (`QUEUE_FLUSH`, then `QUEUE_ADD`) to remove the app-side wait between
utterances. The engine can still introduce its own boundary pause.

Version 1.5 gives em/en dashes a deliberate 300 ms pause using an Android TTS
silent utterance. Decimal forms such as `5,03` and `5.03` retain their exact
displayed characters but receive a semantic Android `TtsSpan` containing the
integer and fractional parts. The installed engine decides the final localized
wording, for example “point zero three” or a grammatical fractional form.

Version 1.6 moves the complete active speech pipeline into a non-exported
`mediaPlayback` foreground service. Speech continues when the Activity is
backgrounded, recreated, removed from Recents, or the screen is turned off.
The ongoing notification provides Stop/Continue and Replay without showing any
part of the shared text. A transient audio-focus interruption resumes from the
last provider-reported range. Process death and force-stop deliberately do not
restore the text or session.

Version 1.7 makes Russian/Ukrainian selection sentence-aware. The analyzer
combines all ML candidate scores with a Cyrillic sentence prior and decodes the
most likely language sequence with a penalty for unsupported switches. This
suppresses weak one-to-several-word false islands in either direction while
retaining unique-letter evidence and strongly supported quoted/clause-bounded
phrases. Quoted and clause-bounded groups receive their own local ML prior so
the sentence majority cannot erase a genuinely supported insertion. Latin
ranges remain independently eligible for English/German speech.

Version 1.8 makes continuation resilient to temporary Android TTS service
disconnects. It validates only locales that remain after the retained source
position, caches successful checks for the current engine, retries a transient
all-locale failure, and recreates the engine before reporting a terminal
service error. Missing language data, unsupported locales, missing voices, and
temporary service failures now have separate messages. A collapsible technical
details block stores only the latest sanitized failure for at most seven days;
it never stores shared text and can be copied or cleared by the user.

Version 1.9 hardens the local-only trust boundary. Every speech unit now uses
an explicitly selected voice whose Android metadata says that it does not
require a network connection; an absent or rejected local voice fails closed
before text reaches synthesis. Shared input is limited to 100,000 UTF-16 code
units and 20,000 script runs, language analysis runs off the main thread, and
the deterministic passes and ML prediction cache are bounded. The build moves
to API 37 and patched Gradle/AGP/Kotlin versions, locks resolved dependencies,
verifies artifact checksums/signatures, and separates release signing from the
repository.

## Requirements

- JDK 17
- Android SDK Platform 37.0
- Android SDK Build Tools 37.0.0
- Android platform-tools for device validation

The repository contains a Gradle wrapper; a system Gradle installation is not
required. Set `JAVA_HOME` and `ANDROID_SDK_ROOT` for your local installation.
Do not commit `local.properties` or machine-specific SDK paths.

The version 1.x build is pinned to Gradle 9.8.2, Android Gradle Plugin 9.5.1,
Kotlin/Compose Compiler 2.4.21, Compose BOM 2026.06.00, compile/target SDK 37,
minSdk 26, and bundled ML Kit Language Identification 17.0.6. Test-only tooling
uses JUnit 4.13.2, Robolectric 4.16.1 on SDK 35, AndroidX Test JUnit 1.3.0,
and AndroidX Test Runner 1.7.0 for the real-model device regression.

For a new command-line environment, install the required SDK components and
point Gradle at the local JDK/SDK without adding a repository file:

```shell
sdkmanager "platform-tools" "platforms;android-37.0" "build-tools;37.0.0"
export JAVA_HOME=/path/to/jdk-17
export ANDROID_SDK_ROOT=/path/to/android-sdk
```

## Build and checks

```shell
./gradlew ktlintCheck
./gradlew testDebugUnitTest
./gradlew lintDebug
./gradlew assembleDebug
./gradlew check
./gradlew connectedDebugAndroidTest # with an unlocked, authorized device
```

The debug APK is generated under `app/build/outputs/apk/debug/`.

Dependency locking and strict dependency verification are enabled. A normal
build must match `app/gradle.lockfile`, `settings-gradle.lockfile`, and the
checksums/signing keys in `gradle/verification-metadata.xml` and
`gradle/verification-keyring.keys`. Dependency updates must regenerate and
review those files explicitly; Gradle must never be allowed to silently accept
new artifacts.

Unit tests include pure JVM analysis/coordinator tests and Robolectric tests for
Android Intent, `LocaleSpan`, TTS-provider, Activity, and ViewModel behavior.
No emulator is needed for these checks. With a connected device, install the
APK using:

```shell
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

## GitHub Actions

Pull requests and pushes to `main` run `.github/workflows/ci.yml` on a clean
GitHub-hosted runner. The workflow validates the Gradle wrapper, installs JDK
17 and Android SDK 37, runs the required formatting, JVM/Robolectric, lint,
debug-build, and Gradle checks, and retains the debug APK and reports as
short-lived workflow artifacts.

Pushing a version tag that exactly matches `versionName`, for example `v1.9`,
runs `.github/workflows/release.yml`. The tagged commit must be reachable from
`main`. The protected `release` environment must provide these secrets:

- `ATTS_RELEASE_KEYSTORE_BASE64`
- `ATTS_RELEASE_STORE_PASSWORD`
- `ATTS_RELEASE_KEY_ALIAS`
- `ATTS_RELEASE_KEY_PASSWORD`

It must also provide the non-secret variable `ATTS_RELEASE_CERT_SHA256` with
the trusted signing-certificate fingerprint. The workflow builds signed APK
and AAB files, verifies their signature, application ID, and privacy-sensitive
permissions, generates SHA-256 checksums, and publishes all three files in a
GitHub Release. Release credentials are never available to the pull-request
workflow.

## Device validation

Install the debug APK on an Android 8.0 or newer device with a TTS engine and
the required language data. Use Android's Share action from another app and
select Multilingual TTS Reader. The complete manual checklist is in
[`docs/PRODUCT_SPEC.md`](docs/PRODUCT_SPEC.md#manual-device-checklist).

Android TTS engines vary in their support for `LocaleSpan`. Version 1.9 keeps
the exact spans but also speaks locale-homogeneous ranges sequentially and calls
`setLanguage()` before each range. It then resolves and calls `setVoice()` with
a voice that the engine reports as local; an empty inventory, missing local
voice, or rejected selection stops before synthesis. Automated tests verify
that switching, and
six Android 12 device tests exercise the real bundled ML model for English
technical phrases, Russian and Ukrainian sentence consistency, the reported
`... о которой просили многие игроки` case, and a quoted `перша мова`
insertion. Listening is still required to assess pronunciation and actual
audio playback.

If a required voice is missing, install the corresponding offline language
data for the selected TTS engine. Voice quality and any residual pause at a
language boundary can still differ between engines. The app chooses a
deterministic local voice for each locale, but Android exposes no portable
cross-locale voice identity, so a single consistent timbre across Russian,
Ukrainian, English, and German cannot be guaranteed by the platform provider.
That requires a future provider exposing one true multilingual voice, such as
an eligible BYOK cloud voice.

If Android TTS is interrupted temporarily, version 1.8 retries the language
check after 200 ms and, if necessary, recreates the engine after another 500
ms while retaining the current source position. Continue and rate changes
preflight only the still-unread ranges. If recovery still fails, expand
`Technical details` to copy a sanitized record containing the provider,
operation, error code, locale tags, start reason, and recovery count. The app
keeps exactly one such record, overwrites it on the next failure, automatically
deletes it after seven days, and exposes a Clear action.

Language detection and engine pronunciation are separate. ML Kit first checks
lexical samples; unresolved samples are retried with a nearby same-script
phrase and then use deterministic fallback. For Cyrillic, version 1.7 also
asks for a sentence-level prior and considers both `ru` and `uk` confidence
scores across the complete sequence instead of trusting each winning token in
isolation. Explicit per-locale speech units prevent an engine that ignores
`LocaleSpan` from silently applying the Russian baseline voice to a detected
English range.

Verify that the screen is dark even when the device uses its light system
theme. Share ordinary emoji, skin-tone modifiers, flags, keycaps, and family
ZWJ sequences; they must remain visible but must not be spoken. An emoji-only
share should complete silently.

For background validation, share text that lasts at least two minutes, turn
the screen off for at least one minute, and listen for uninterrupted playback.
Then use Stop/Continue and Replay from the foreground-service notification.
Repeat after swiping the Activity from Recents. Force-stop the app separately
and verify that speech ends and is not restored, which is intentional.

## Release signing

The application ID is `io.github.uponom.multilingualttsreader`; Kotlin source
packages remain an internal implementation detail. Debug builds use Android's
normal debug key. A distributable release is intentionally blocked unless all
four signing values are supplied from the environment:

```shell
# Inject ATTS_RELEASE_STORE_FILE, ATTS_RELEASE_STORE_PASSWORD,
# ATTS_RELEASE_KEY_ALIAS, and ATTS_RELEASE_KEY_PASSWORD from the CI secret store.
./gradlew bundleRelease
```

Never put those values, the keystore, or signing output into Git, Gradle
properties, command history, logs, or diagnostics. Prefer a dedicated upload
key protected by the release environment and Google Play App Signing for the
app-signing key. Back up both the key and recovery material outside the source
repository. See [`docs/RELEASE_SECURITY.md`](docs/RELEASE_SECURITY.md).

## Privacy

Version 1.9 has no Internet permission, accounts, app analytics, crash
reporting, database, or cloud provider. It does not log shared text. The
bundled ML Kit model processes input text on-device. [Google documents](https://developers.google.com/ml-kit/terms)
that the SDK can collect diagnostic/utilization metrics, including identified
language; the manifest explicitly removes its transitive Internet and
network-state permissions to retain this project's zero-network policy. See
[`docs/ARCHITECTURE.md`](docs/ARCHITECTURE.md) for the future BYOK extension
boundary.

The only persisted diagnostic is one bounded sanitized failure snapshot. It
contains no shared text, text range, credentials, request body, or stack trace.
It cannot accumulate: a new failure replaces it and a coroutine-backed expiry
removes it after seven days, with an immediate manual Clear action as well.

The only added Android platform permissions are the normal
`FOREGROUND_SERVICE` and `FOREGROUND_SERVICE_MEDIA_PLAYBACK` permissions
required for Android 14+ background audio. No notification runtime permission
or wake lock is requested. Android 13+ can omit the notification from the
drawer when notification access is unavailable, but the foreground service
remains visible in the system task manager.
