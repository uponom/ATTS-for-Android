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
and minSdk 26. Test-only tooling uses JUnit 4.13.2 and Robolectric 4.16.1 on
SDK 35.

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

Language detection and engine pronunciation are separate. The deterministic
analyzer can misclassify ambiguous words, but an engine may also accept and
silently ignore `LocaleSpan`, causing correctly detected English text to use
the chunk's Russian baseline voice. Future detection models can improve the
first problem; the second requires explicit per-locale speech units, a more
capable local engine, or a multilingual cloud voice.

## Privacy

Version 1 has no Internet permission, accounts, analytics, crash reporting,
database, or cloud provider. It does not log shared text. See
[`docs/ARCHITECTURE.md`](docs/ARCHITECTURE.md) for the future BYOK extension
boundary.
