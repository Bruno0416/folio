#!/usr/bin/env bash
# A fresh disposable review signer is generated for each invocation.
set -euo pipefail
cd "$(dirname "$0")/.."
: "${ANDROID_HOME:?Set ANDROID_HOME}"
scripts/setup-libraries.sh
source_digest=$(python3 scripts/artifact-manifest.py --source-digest)
source_commit=$(git rev-parse --verify HEAD 2>/dev/null || echo unborn)
./gradlew "$@" :app:assembleRelease :app:bundleRelease
out=build/validation-release
mkdir -p "$out"
tmp=$(mktemp -d)
trap 'rm -rf "$tmp"' EXIT
export FOLIO_REVIEW_PASSWORD=$(openssl rand -hex 24)
keytool -genkeypair -alias review -dname 'CN=Folio Local Validation' -keyalg RSA -keysize 3072 \
    -validity 90 -keystore "$tmp/review.p12" -storepass:env FOLIO_REVIEW_PASSWORD
fingerprint=$(keytool -exportcert -alias review -keystore "$tmp/review.p12" -storepass:env FOLIO_REVIEW_PASSWORD | sha256sum | cut -d' ' -f1)
tools="$ANDROID_HOME/build-tools/37.0.0"
"$tools/apksigner" sign --ks "$tmp/review.p12" --ks-pass env:FOLIO_REVIEW_PASSWORD --out "$out/Folio.apk" app/build/outputs/apk/release/app-release-unsigned.apk
jarsigner -keystore "$tmp/review.p12" -storepass:env FOLIO_REVIEW_PASSWORD -signedjar "$out/Folio.aab" app/build/outputs/bundle/release/app-release.aab review
version=$(sed -nE 's/^ +versionName = "([^"]+)".*/\1/p' app/build.gradle.kts)
code=$(sed -nE 's/^ +versionCode = ([0-9]+).*/\1/p' app/build.gradle.kts)
(cd "$out" && sha256sum Folio.apk Folio.aab > SHA256SUMS)
scripts/test-apk-verification.sh "$out/Folio.apk" "$version" "$code" "$fingerprint" false
scripts/verify-aab.sh "$out/Folio.aab" "$version" "$code" "$fingerprint" "$(sha256sum "$out/Folio.aab" | cut -d' ' -f1)"
printf '%s\n' "$fingerprint" > "$out/review-certificate.sha256"
[[ "$source_commit" == "$(git rev-parse --verify HEAD 2>/dev/null || echo unborn)" ]]
printf '%s\n' "$source_commit" > "$out/commit"
git status --short > "$out/worktree.txt"
python3 scripts/artifact-manifest.py "$out" "$version" "$code" "$fingerprint" "$source_digest"
scripts/test-aab-verification.sh "$out/Folio.aab" "$version" "$code" "$fingerprint"
