#!/usr/bin/env bash

set -euo pipefail
export LC_ALL=C

if [[ $# -ne 3 ]]; then
  echo "Usage: $0 <release.apk> <release.aab> <expected-certificate-sha256>" >&2
  exit 2
fi

apk_path=$1
aab_path=$2
expected_certificate=$(printf '%s' "$3" | tr -cd '[:xdigit:]' | tr '[:lower:]' '[:upper:]')
sdk_root=${ANDROID_SDK_ROOT:-${ANDROID_HOME:-}}
build_tools_version=${ANDROID_BUILD_TOOLS_VERSION:-37.0.0}

if [[ -z "$sdk_root" ]]; then
  echo "ANDROID_SDK_ROOT or ANDROID_HOME must be set." >&2
  exit 1
fi
if [[ ! -f "$apk_path" || ! -f "$aab_path" ]]; then
  echo "Both release APK and AAB must exist." >&2
  exit 1
fi
if [[ ${#expected_certificate} -ne 64 ]]; then
  echo "Expected certificate SHA-256 must contain exactly 64 hexadecimal characters." >&2
  exit 1
fi

apksigner="$sdk_root/build-tools/$build_tools_version/apksigner"
aapt2="$sdk_root/build-tools/$build_tools_version/aapt2"
if [[ ! -x "$apksigner" || ! -x "$aapt2" ]]; then
  echo "Android Build Tools $build_tools_version are not installed under $sdk_root." >&2
  exit 1
fi

"$apksigner" verify --verbose "$apk_path"
certificate_output=$("$apksigner" verify --print-certs "$apk_path")
actual_certificate=$(
  sed -nE 's/^.*certificate SHA-256 digest:[[:space:]]*([[:xdigit:]:]+).*$/\1/p' \
    <<< "$certificate_output" |
    head -n 1 |
    tr -cd '[:xdigit:]' |
    tr '[:lower:]' '[:upper:]'
)
if [[ "$actual_certificate" != "$expected_certificate" ]]; then
  echo "Release certificate SHA-256 does not match the trusted fingerprint." >&2
  exit 1
fi

jarsigner_output=$(jarsigner -verify "$aab_path" 2>&1)
if ! grep -Fq "jar verified." <<< "$jarsigner_output"; then
  echo "$jarsigner_output" >&2
  echo "AAB signature verification failed." >&2
  exit 1
fi

badging=$("$aapt2" dump badging "$apk_path")
if ! grep -Fq "package: name='io.github.uponom.multilingualttsreader'" <<< "$badging"; then
  echo "Release APK has an unexpected application ID." >&2
  exit 1
fi

permissions=$("$aapt2" dump permissions "$apk_path")
for forbidden_permission in \
  android.permission.INTERNET \
  android.permission.ACCESS_NETWORK_STATE \
  android.permission.POST_NOTIFICATIONS \
  android.permission.WAKE_LOCK \
  android.permission.RECORD_AUDIO \
  android.permission.READ_CONTACTS \
  android.permission.WRITE_CONTACTS \
  android.permission.READ_EXTERNAL_STORAGE \
  android.permission.WRITE_EXTERNAL_STORAGE \
  android.permission.MANAGE_EXTERNAL_STORAGE \
  android.permission.BIND_ACCESSIBILITY_SERVICE; do
  if grep -Fq "name='$forbidden_permission'" <<< "$permissions"; then
    echo "Release APK contains forbidden permission $forbidden_permission." >&2
    exit 1
  fi
done

echo "Release artifacts verified for io.github.uponom.multilingualttsreader."
echo "Release certificate SHA-256: $actual_certificate"
