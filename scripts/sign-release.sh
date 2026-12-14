#!/usr/bin/env bash
# Sign a verified candidate with the production key on the maintainer's machine.
#
# This is the local equivalent of the `sign` job in .github/workflows/release.yml. It never
# rebuilds: it signs the exact unsigned bytes recorded by candidate verification and produces
# the same signed-release layout (Folio.apk, Folio.aab, SHA256SUMS, manifest.json) that
# `scripts/ci-local.sh release-assets` consumes.
#
# The keystore password is read from the terminal without echo. It never appears in process
# arguments, files, logs or shell history: it is handed to apksigner and jarsigner only through
# the environment of those two child processes and unset immediately afterwards.
#
# Usage:
#   scripts/sign-release.sh --candidate DIR --apk-sha256 HEX --out DIR \
#       [--keystore FILE] [--certificate PEM] [--alias NAME] [--cert-sha256 HEX]
set -euo pipefail
umask 077

die() { printf 'sign-release: ERROR: %s\n' "$*" >&2; exit 1; }
log() { printf 'sign-release: %s\n' "$*" >&2; }

candidate='' expected_apk='' out=''
keystore=${FOLIO_RELEASE_KEYSTORE:-$HOME/.local/share/android-signing/folio/folio-release.p12}
certificate=${FOLIO_RELEASE_CERTIFICATE:-$HOME/.local/share/android-signing/folio/folio-release.pem}
alias=folio-release
expected_cert=a1b2a7073f67d850bb42919e05b4251b84828d25a7d780e6b376018ffa3212c6
while (($#)); do
    case $1 in
        --candidate) candidate=${2:?}; shift 2 ;;
        --apk-sha256) expected_apk=${2:?}; shift 2 ;;
        --out) out=${2:?}; shift 2 ;;
        --keystore) keystore=${2:?}; shift 2 ;;
        --certificate) certificate=${2:?}; shift 2 ;;
        --alias) alias=${2:?}; shift 2 ;;
        --cert-sha256) expected_cert=${2:?}; shift 2 ;;
        *) die "unknown argument $1" ;;
    esac
done
[[ -n $candidate && -n $expected_apk && -n $out ]] || die "pass --candidate DIR --apk-sha256 HEX --out DIR"
[[ $expected_apk =~ ^[0-9a-f]{64}$ ]] || die "--apk-sha256 must be 64 lowercase hex characters"
[[ $expected_cert =~ ^[0-9a-f]{64}$ ]] || die "--cert-sha256 must be 64 lowercase hex characters"
: "${ANDROID_HOME:?Set ANDROID_HOME}"
bt=$ANDROID_HOME/build-tools/37.0.0
for tool in "$bt/apksigner" "$bt/zipalign" "$bt/aapt2"; do [[ -x $tool ]] || die "missing $tool"; done
for tool in jarsigner keytool openssl jq sha256sum; do command -v "$tool" >/dev/null || die "missing $tool"; done
cd "$(dirname "$0")/.."

# 1. The candidate: exact files, checksums, manifest and the approved APK digest.
[[ ! -e $out ]] || die "refusing to overwrite $out"
for file in Folio.apk Folio.aab SHA256SUMS manifest.json; do
    [[ -f $candidate/$file && ! -L $candidate/$file ]] || die "candidate is missing regular file $file"
done
(cd "$candidate" && sha256sum --strict --quiet -c SHA256SUMS) || die "candidate SHA256SUMS does not verify"
[[ $(jq -er .signing "$candidate/manifest.json") == unsigned ]] || die "candidate manifest is not unsigned"
[[ $(jq -er .debuggable "$candidate/manifest.json") == false ]] || die "candidate is debuggable"
[[ $(jq -er .applicationId "$candidate/manifest.json") == dev.folio.notes ]] || die "unexpected applicationId"
apk_sha=$(sha256sum "$candidate/Folio.apk" | cut -d' ' -f1)
bundle_sha=$(sha256sum "$candidate/Folio.aab" | cut -d' ' -f1)
[[ $apk_sha == "$expected_apk" ]] || die "unsigned APK digest $apk_sha differs from the approved $expected_apk"
[[ $apk_sha == "$(jq -er '.artifacts["Folio.apk"].sha256' "$candidate/manifest.json")" ]] || die "manifest APK digest differs"
[[ $bundle_sha == "$(jq -er '.artifacts["Folio.aab"].sha256' "$candidate/manifest.json")" ]] || die "manifest AAB digest differs"
version=$(jq -er .versionName "$candidate/manifest.json")
code=$(jq -er .versionCode "$candidate/manifest.json")
"$bt/zipalign" -c -P 16 4 "$candidate/Folio.apk" || die "unsigned APK is not 4-byte aligned with 16 KiB page-aligned libraries"
if "$bt/apksigner" verify "$candidate/Folio.apk" >/dev/null 2>&1; then die "candidate APK is already signed"; fi
log "candidate $(jq -r .commit "$candidate/manifest.json") $version ($code) APK $apk_sha"

# 2. The key: owner-only keystore and the public certificate that must match it.
[[ -f $keystore ]] || die "keystore not found"
[[ $(stat -c %a "$keystore") == 600 ]] || die "keystore permissions must be 600"
[[ -f $certificate ]] || die "public certificate not found"
pem_cert=$(openssl x509 -in "$certificate" -outform DER | sha256sum | cut -d' ' -f1)
[[ $pem_cert == "$expected_cert" ]] || die "public certificate $pem_cert differs from the expected $expected_cert"

# 3. The password, read without echo and kept in memory only.
printf 'Keystore password for %s (input hidden): ' "$alias" > /dev/tty
IFS= read -rs FOLIO_STORE_PASSWORD < /dev/tty
printf '\n' > /dev/tty
[[ -n $FOLIO_STORE_PASSWORD ]] || die "empty password"
stage=$(mktemp -d "$(dirname "$out")/.signing.XXXXXX")
cleanup() { unset FOLIO_STORE_PASSWORD; rm -rf "$stage"; }
trap cleanup EXIT

key_cert=$(FOLIO_STORE_PASSWORD=$FOLIO_STORE_PASSWORD keytool -exportcert -alias "$alias" -keystore "$keystore" \
    -storetype PKCS12 -storepass:env FOLIO_STORE_PASSWORD 2>/dev/null | sha256sum | cut -d' ' -f1) \
    || die "could not read the certificate from the keystore (wrong password or alias?)"
[[ $key_cert == "$expected_cert" ]] || die "keystore certificate $key_cert differs from the public certificate"

# 4. Sign the approved bytes. apksigner picks the schemes for minSdk 26 (v2 and v3).
FOLIO_STORE_PASSWORD=$FOLIO_STORE_PASSWORD "$bt/apksigner" sign --ks "$keystore" --ks-type PKCS12 \
    --ks-key-alias "$alias" --ks-pass env:FOLIO_STORE_PASSWORD --key-pass env:FOLIO_STORE_PASSWORD \
    --out "$stage/Folio.apk" "$candidate/Folio.apk" || die "apksigner failed"
FOLIO_STORE_PASSWORD=$FOLIO_STORE_PASSWORD jarsigner -keystore "$keystore" -storetype PKCS12 \
    -storepass:env FOLIO_STORE_PASSWORD -keypass:env FOLIO_STORE_PASSWORD -digestalg SHA-256 -sigalg SHA256withRSA \
    -signedjar "$stage/Folio.aab" "$candidate/Folio.aab" "$alias" >/dev/null || die "jarsigner failed"
unset FOLIO_STORE_PASSWORD
rm -f "$stage"/*.idsig

# 5. Verify what was produced before anything leaves the staging directory.
"$bt/zipalign" -c -P 16 4 "$stage/Folio.apk" || die "signed APK is not aligned"
"$bt/apksigner" verify --verbose --print-certs "$stage/Folio.apk" | grep -E '^Verified using|certificate (DN|SHA-256)' >&2
(cd "$stage" && sha256sum Folio.apk Folio.aab > SHA256SUMS)
signed_apk=$(sha256sum "$stage/Folio.apk" | cut -d' ' -f1)
signed_bundle=$(sha256sum "$stage/Folio.aab" | cut -d' ' -f1)
scripts/verify-artifacts.sh "$stage" "$version" "$code" "$expected_cert" "$expected_cert" "$signed_apk" "$signed_bundle" >&2 \
    || die "verify-artifacts.sh rejected the signed files"
cp "$candidate/manifest.json" "$stage/unsigned-manifest.json"
jq --arg cert "$expected_cert" --arg apk "$signed_apk" --arg bundle "$signed_bundle" \
    --argjson apkBytes "$(stat -c %s "$stage/Folio.apk")" --argjson bundleBytes "$(stat -c %s "$stage/Folio.aab")" \
    --arg unsignedApk "$apk_sha" --arg unsignedBundle "$bundle_sha" \
    '.signing="production" | .certificateSha256=$cert
     | .artifacts["Folio.apk"] += {sha256:$apk, bytes:$apkBytes, unsignedSha256:$unsignedApk}
     | .artifacts["Folio.aab"] += {sha256:$bundle, bytes:$bundleBytes, unsignedSha256:$unsignedBundle}' \
    "$candidate/manifest.json" > "$stage/manifest.json"
chmod 644 "$stage"/*
chmod 755 "$stage"
mv -T "$stage" "$out"
trap - EXIT
log "signed release written to $out"
log "Folio.apk sha256 $signed_apk"
log "certificate sha256 $expected_cert"
log "Reminder: keep at least two encrypted offline backups of the keystore; losing it means no future updates."
