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

## Requirements

- JDK 17
- Android SDK Platform 36
- Android SDK Build Tools 36.0.0
- Android platform-tools for device validation

The repository contains a Gradle wrapper; a system Gradle installation is not
required. Set `JAVA_HOME` and `ANDROID_SDK_ROOT` for your local installation.
Do not commit `local.properties` or machine-specific SDK paths.

The version 1.x build is pinned to Gradle 9.5.0, Android Gradle Plugin 9.3.1,
Kotlin/Compose Compiler 2.3.21, Compose BOM 2026.06.00, compile/target SDK 36,
minSdk 26, and bundled ML Kit Language Identification 17.0.6. Test-only tooling
uses JUnit 4.13.2 and Robolectric 4.16.1 on SDK 35.

For a new command-line environment, install the required SDK components and
point Gradle at the local JDK/SDK without adding a repository file:

```shell
sdkmanager "platform-tools" "platforms;android-36" "build-tools;36.0.0"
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
```

The debug APK is generated under `app/build/outputs/apk/debug/`.

Unit tests include pure JVM analysis/coordinator tests and Robolectric tests for
Android Intent, `LocaleSpan`, TTS-provider, Activity, and ViewModel behavior.
No emulator is needed for these checks. With a connected device, install the
APK using:

```shell
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

## Device validation

Install the debug APK on an Android 8.0 or newer device with a TTS engine and
the required language data. Use Android's Share action from another app and
select Multilingual TTS Reader. The complete manual checklist is in
[`docs/PRODUCT_SPEC.md`](docs/PRODUCT_SPEC.md#manual-device-checklist).

Android TTS engines vary in their support for `LocaleSpan`. Automated tests
verify ranges, orchestration, and error handling, but a physical-device check
is required to assess pronunciation and actual audio playback.

If a required voice is missing, install the corresponding offline language
data for the selected TTS engine. If one engine ignores multilingual spans or
the app reports degraded single-locale mode, try another installed engine;
support is not uniform across Android TTS implementations.

Language detection and engine pronunciation are separate. ML Kit improves
classification but evaluates one lexical sample at a time and can still return
low-confidence or ambiguous results; these use deterministic fallback. A TTS
engine may also accept and silently ignore `LocaleSpan`, causing correctly
detected English text to use the chunk's Russian baseline voice. That second
problem requires explicit per-locale speech units, a more capable local engine,
or a multilingual cloud voice.

Verify that the screen is dark even when the device uses its light system
theme. Share ordinary emoji, skin-tone modifiers, flags, keycaps, and family
ZWJ sequences; they must remain visible but must not be spoken. An emoji-only
share should complete silently.

## Privacy

Version 1.2 has no Internet permission, accounts, app analytics, crash
reporting, database, or cloud provider. It does not log shared text. The
bundled ML Kit model processes input text on-device. [Google documents](https://developers.google.com/ml-kit/terms)
that the SDK can collect diagnostic/utilization metrics, including identified
language; the manifest explicitly removes its transitive Internet and
network-state permissions to retain this project's zero-network policy. See
[`docs/ARCHITECTURE.md`](docs/ARCHITECTURE.md) for the future BYOK extension
boundary.
