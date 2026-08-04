# Multilingual TTS Reader

Multilingual TTS Reader is a focused Android application that receives shared
plain text and reads it aloud with the device's local Android TTS engine.

Version 1 recognizes Russian (`ru-RU`), Ukrainian (`uk-UA`), English (`en-US`),
and German (`de-DE`) ranges inside the same text while preserving the original
characters, whitespace, punctuation, and order.

## Requirements

- JDK 17
- Android SDK Platform 36
- Android SDK Build Tools 36.0.0
- Android platform-tools for device validation

The repository contains a Gradle wrapper; a system Gradle installation is not
required. Set `JAVA_HOME` and `ANDROID_SDK_ROOT` for your local installation.
Do not commit `local.properties` or machine-specific SDK paths.

## Build and checks

```shell
./gradlew ktlintCheck
./gradlew testDebugUnitTest
./gradlew lintDebug
./gradlew assembleDebug
./gradlew check
```

The debug APK is generated under `app/build/outputs/apk/debug/`.

## Device validation

Install the debug APK on an Android 8.0 or newer device with a TTS engine and
the required language data. Use Android's Share action from another app and
select Multilingual TTS Reader. The complete manual checklist is in
[`docs/PRODUCT_SPEC.md`](docs/PRODUCT_SPEC.md#manual-device-checklist).

Android TTS engines vary in their support for `LocaleSpan`. Automated tests
verify ranges, orchestration, and error handling, but a physical-device check
is required to assess pronunciation and actual audio playback.

## Privacy

Version 1 has no Internet permission, accounts, analytics, crash reporting,
database, or cloud provider. It does not log shared text. See
[`docs/ARCHITECTURE.md`](docs/ARCHITECTURE.md) for the future BYOK extension
boundary.
