#!/usr/bin/env bash
# Validate independently supplied expectations. Exit nonzero on every mismatch.
set -euo pipefail
: "${ANDROID_HOME:?Set ANDROID_HOME}"
apk=${1:?APK path}
expected_version=${2:?version name}
expected_code=${3:?version code}
expected_cert=${4:?certificate SHA-256 in lowercase hex}
expected_digest=${5:?APK SHA-256 in lowercase hex}
expected_debug=${6:?true or false}
expected_id=${7:-dev.folio.notes}
build_tools="$ANDROID_HOME/build-tools/37.0.0"
[[ "$expected_debug" == true || "$expected_debug" == false ]]
[[ "$expected_digest" == "$(sha256sum "$apk" | cut -d' ' -f1)" ]]
unzip -tqq "$apk"
certs=$("$build_tools/apksigner" verify --verbose --print-certs "$apk")
actual_cert=$(sed -nE 's/^(Signer #[0-9]+|V[0-9.]+ Signer):? certificate SHA-256 digest: //p' <<< "$certs")
[[ "$actual_cert" == "$expected_cert" ]]
badging=$("$build_tools/aapt2" dump badging "$apk")
package=$(sed -n '1p' <<< "$badging")
[[ "$package" == "package: name='$expected_id' versionCode='$expected_code' versionName='$expected_version' "* ]]
actual_debug=false
if grep -q '^application-debuggable' <<< "$badging"; then actual_debug=true; fi
[[ "$actual_debug" == "$expected_debug" ]]
stat --printf='%n %s bytes\n' "$apk"
unzip -Z1 "$apk" | awk -F/ '$1=="lib" {print $2}' | sort -u
