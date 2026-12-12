#!/usr/bin/env bash
# Package named review files from a committed tree. Keep the exact bytes tested by QA.
set -euo pipefail
cd "$(dirname "$0")/.."
candidate=${1:?Pass the candidate label, for example rc2}
[[ "$candidate" =~ ^rc[1-9][0-9]*$ ]]
shift
: "${ANDROID_HOME:?Set ANDROID_HOME}"
mkdir -p build/artifacts
exec 9>build/artifacts/package-review.lock
flock -x 9
commit=$(git rev-parse HEAD)
version=$(sed -nE 's/^ +versionName = "([^"]+)".*/\1/p' app/build.gradle.kts)
code=$(sed -nE 's/^ +versionCode = ([0-9]+).*/\1/p' app/build.gradle.kts)
name="folio-$version-$candidate"
final="build/artifacts/v$version-$candidate"
if [[ -e "$final" ]]; then
    echo "An existing review archive is preserved at $final" >&2
    exit 1
fi
[[ -z "$(git status --porcelain)" ]] || { echo "Commit review inputs before packaging." >&2; exit 1; }
./gradlew "$@" :app:assembleDebug
scripts/build-release.sh --persistent-review "$@"
receipt=$(realpath build/validation-release)
[[ "$(cat "$receipt/commit")" == "$commit" ]]
jq -e '.sourceMatchesCommit' "$receipt/manifest.json" >/dev/null
stage=$(mktemp -d build/artifacts/.staging.XXXXXX)
trap 'if [[ -d "$stage" ]]; then rm -rf "$stage"; fi' EXIT
cp "$receipt/Folio.apk" "$stage/$name.apk"
cp "$receipt/Folio.aab" "$stage/$name.aab"
cp app/build/outputs/apk/debug/app-debug.apk "$stage/$name-debug.apk"
debug_cert=$(keytool -exportcert -keystore "${ANDROID_USER_HOME:-$HOME/.android}/debug.keystore" -storepass android -alias androiddebugkey | sha256sum | cut -d' ' -f1)
(cd "$stage" && sha256sum "$name.apk" "$name-debug.apk" "$name.aab" > SHA256SUMS && sha256sum -c SHA256SUMS)
debug_sha=$(sha256sum "$stage/$name-debug.apk" | cut -d' ' -f1)
scripts/verify-apk.sh "$stage/$name-debug.apk" "$version" "$code" "$debug_cert" "$debug_sha" true
cert=$(cat "$receipt/review-certificate.sha256")
apk_sha=$(jq -er '.artifacts["Folio.apk"].sha256' "$receipt/manifest.json")
bundle_sha=$(jq -er '.artifacts["Folio.aab"].sha256' "$receipt/manifest.json")
scripts/verify-apk.sh "$stage/$name.apk" "$version" "$code" "$cert" "$apk_sha" false
scripts/verify-aab.sh "$stage/$name.aab" "$version" "$code" "$cert" "$bundle_sha"
"$ANDROID_HOME/build-tools/37.0.0/zipalign" -c -P 16 4 "$stage/$name.apk"
jq --arg name "$name" --arg candidate "$candidate" --arg debugCert "$debug_cert" --arg debugSha "$debug_sha" \
    --argjson debugBytes "$(stat -c %s "$stage/$name-debug.apk")" \
    '.candidate=$candidate | .signing="persistent-local-review" | .artifacts={
        ($name+".apk"): .artifacts["Folio.apk"], ($name+".aab"): .artifacts["Folio.aab"],
        ($name+"-debug.apk"): {bytes:$debugBytes, sha256:$debugSha, certificateSha256:$debugCert, debuggable:true}
    }' "$receipt/manifest.json" > "$stage/build-manifest.json"
[[ "$(git rev-parse HEAD)" == "$commit" ]]
mv -T "$stage" "$final"
echo "$final"
