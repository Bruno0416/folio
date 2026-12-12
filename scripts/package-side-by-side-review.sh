#!/usr/bin/env bash
# Package a locally signed, optimized APK with separate Android private storage.
set -euo pipefail
cd "$(dirname "$0")/.."
: "${ANDROID_HOME:?Set ANDROID_HOME}"
[[ ${GITHUB_ACTIONS:-false} != true ]]
identity=${FOLIO_REVIEW_IDENTITY_DIR:-.review-signing/identity}
certificate=35c16324ab56adbbccb108977c700b9cfa55142cd5fb5360ee066c32a312f026
actual=$(keytool -exportcert -alias review -keystore "$identity/review.p12" \
    -storepass:file "$identity/password" | sha256sum | cut -d' ' -f1)
[[ "$actual" == "$certificate" ]] || { echo 'Restore the Folio local review identity.' >&2; exit 1; }

mkdir -p build/artifacts/review
exec 9>build/artifacts/review/package.lock
flock -x 9
scripts/setup-libraries.sh
source_commit=$(git rev-parse HEAD)
source_digest=$(python3 scripts/artifact-manifest.py --source-digest)
inputs=(app gradle gradlew '*.kts' gradle.properties scripts/setup-libraries.sh)
[[ -z "$(git status --porcelain -- "${inputs[@]}")" ]] || { echo 'Commit the application build inputs before packaging.' >&2; exit 1; }

./gradlew "$@" :app:assembleReview
bt="$ANDROID_HOME/build-tools/37.0.0"
metadata=app/build/outputs/apk/review/output-metadata.json
jq -e '.applicationId == "dev.folio.notes.review" and .variantName == "review" and (.elements | length) == 1 and (.elements[0].filters | length) == 0' "$metadata" >/dev/null
name=$(jq -er '.elements[0].versionName' "$metadata")
code=$(jq -er '.elements[0].versionCode' "$metadata")
unsigned=app/build/outputs/apk/review/$(jq -er '.elements[0].outputFile' "$metadata")
stage=$(mktemp -d build/artifacts/review/.staging.XXXXXX)
trap 'if [[ -d "$stage" ]]; then rm -rf "$stage"; fi' EXIT
apk="folio-review-$name-$code.apk"
"$bt/apksigner" sign --ks "$identity/review.p12" --ks-key-alias review --ks-pass "file:$identity/password" \
    --v4-signing-enabled false --out "$stage/$apk" "$unsigned"
hash=$(sha256sum "$stage/$apk" | cut -d' ' -f1)
scripts/verify-apk.sh "$stage/$apk" "$name" "$code" "$certificate" "$hash" false dev.folio.notes.review
"$bt/zipalign" -c -P 16 4 "$stage/$apk"
[[ "$(python3 scripts/artifact-manifest.py --source-digest)" == "$source_digest" ]]
[[ "$(git rev-parse HEAD)" == "$source_commit" ]]
(cd "$stage" && sha256sum "$apk" > SHA256SUMS)
jq -n --arg name "$name" --argjson code "$code" --arg commit "$source_commit" \
    --arg inputs "$source_digest" --arg cert "$certificate" --arg apk "$apk" \
    --arg digest "$hash" --argjson size "$(stat -c %s "$stage/$apk")" \
    '{applicationId:"dev.folio.notes.review",versionName:$name,versionCode:$code,buildType:"review",
    debuggable:false,signing:"persistent-local-review",certificateSha256:$cert,sourceCommit:$commit,
    sourceInputSha256:$inputs,artifacts:{($apk):{bytes:$size,sha256:$digest}}}' > "$stage/build-manifest.json"
destination="build/artifacts/review/$source_commit-$hash"
if [[ -d "$destination" ]]; then
    cmp "$stage/build-manifest.json" "$destination/build-manifest.json"
    cmp "$stage/$apk" "$destination/$apk"
else
    mv -T "$stage" "$destination"
fi
echo "$destination/$apk"
