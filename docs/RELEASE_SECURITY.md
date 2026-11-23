# Release and dependency security

## Stable application identity

The distributable application ID is `io.github.uponom.multilingualttsreader`.
Do not change it after publishing: Android treats a different ID as a separate
application. The Kotlin namespace remains `com.example.multilingualttsreader`
for now and does not affect update identity.

## Release signing

Use a dedicated upload key and keep the app-signing key in Google Play App
Signing when publishing through Play. The build reads signing material only
from these environment variables:

- `ATTS_RELEASE_STORE_FILE`
- `ATTS_RELEASE_STORE_PASSWORD`
- `ATTS_RELEASE_KEY_ALIAS`
- `ATTS_RELEASE_KEY_PASSWORD`

All four are required together. `bundleRelease` and `packageRelease` fail when
they are absent; this prevents an accidentally unsigned distributable build.
Store secret variables in the CI secret store, mask them in output, restrict
release-job access, and keep the keystore outside the checkout. Never pass a
password as a command-line argument or put it in `gradle.properties`,
`local.properties`, a workflow file, an artifact, or diagnostics.

GitHub Actions stores the base64-encoded keystore as the protected environment
secret `ATTS_RELEASE_KEYSTORE_BASE64` and restores it only under
`RUNNER_TEMP`. The four build inputs remain the only values visible to Gradle.
The public certificate fingerprint is stored as the environment variable
`ATTS_RELEASE_CERT_SHA256`; the release workflow compares it with the signed
APK before publishing and also verifies the AAB signature.

Before distribution, verify the certificate fingerprint of the AAB/APK against
the expected upload certificate and retain an offline backup plus the provider's
key-reset/recovery procedure. A key rotation must be a separately reviewed
release operation.

Release tags must exactly match `versionName` and point to a commit reachable
from `main`. Pull-request CI has read-only repository access and receives no
release secrets. GitHub Actions dependencies are pinned to full commit SHAs;
updates require reviewing the upstream release and its resolved commit.

## Dependency updates

The build uses strict dependency locking and verification. To update a
dependency intentionally:

1. Change only the reviewed version declaration.
2. Regenerate locks with `./gradlew :app:dependencies --write-locks`.
3. Regenerate verification data for the complete task graph with
   `./gradlew --write-verification-metadata sha256,pgp check assembleDebug`.
4. Export any newly trusted public keys with `./gradlew --export-keys help`.
5. Review the lock, checksum, trusted-key, and ignored-key diff. Independently
   confirm the publisher and release provenance for every new component; never
   accept a checksum merely because the build requested it.
6. Run the standard checks and one strict offline Gradle task to prove that no
   unrecorded artifact is needed.

`gradle/verification-keyring.keys` contains public verification keys, not
release signing keys. The Gradle distribution itself is separately pinned by
`distributionSha256Sum` in `gradle-wrapper.properties`.

## Release checks

Before publishing, run formatting, unit/Robolectric tests, lint, `check`, and a
signed release build. Inspect the final manifest for the zero-network policy,
verify that no shared text or secret is logged, check the certificate and
application ID, and archive the artifact checksum with the release record.
