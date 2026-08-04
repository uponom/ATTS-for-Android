# Implementation plan

## Milestone 0: repository, toolchain, and documentation

Initialize Git, install the isolated JDK/SDK, create the wrapper and required
living documents. Verify tool versions and repository hygiene.

## Milestone 1: Android scaffold

Create the Kotlin DSL/Compose application, manifest share target, resources,
formatting, and empty-state UI. Verify formatting, unit tests, lint, and APK.

## Milestone 2: intake and analysis

Implement exact share extraction, immutable ranges, four-language deterministic
analysis, merging, and long-text chunking. Lock behavior with JVM/Robolectric
tests including Unicode offsets and exact reconstruction.

## Milestone 3: provider and coordination

Implement the minimal provider/session interfaces, fake provider, coordinator
state machine, stop/replay/rate/replacement behavior, and orchestration tests.

## Milestone 4: Android TTS

Implement engine lifecycle, locale availability, `LocaleSpan` rendering,
ordered utterances, callbacks, fallback, and fake-engine/Robolectric tests.

## Milestone 5: integration and UI

Connect Activity intents, retained ViewModel, automatic playback, displayed
source text, state/error messages, Stop, Replay, and rate slider.

## Milestone 6: final verification

Run all checks, review security/lifecycle/dependencies, finish documentation,
record device limitations, and create the final local commit.

Every milestone updates `docs/PROGRESS.md`, runs focused tests before broader
checks, reviews the staged diff, scans for secrets/logging, and commits only
after its acceptance criteria pass.
