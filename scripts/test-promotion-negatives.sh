#!/usr/bin/env bash
# Prove that the promotion, signing and release-asset gates reject tampered or unauthorized
# candidates. Everything runs on synthetic artifacts inside a throwaway git repository: no Gradle,
# no emulator, no network (except a one-time bundletool download if build/tools lacks it) and no
# change to this checkout's refs. Each rejection is paired with an accepted baseline that differs
# by a single mutation, so a failure is attributable to that mutation.
#
# Usage: scripts/test-promotion-negatives.sh [--real-candidate DIR]
#   --real-candidate DIR  also check a real candidate archive (for example build/candidate) against
#                         this checkout's refs/heads/candidate. The archive is copied, never modified.
set -euo pipefail
SRC=$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)
real_candidate=
if [[ ${1:-} == --real-candidate ]]; then real_candidate=$(realpath "${2:?archive directory}"); fi
export ANDROID_HOME=${ANDROID_HOME:-${ANDROID_SDK_ROOT:-$HOME/Android/Sdk}}
tools=$ANDROID_HOME/build-tools/37.0.0
android_jar=$ANDROID_HOME/platforms/android-37.0/android.jar
[[ -x $tools/aapt2 && -f $android_jar ]] || { echo "Needs build-tools 37.0.0 and platforms/android-37.0" >&2; exit 1; }
unset GITHUB_ACTIONS
export GIT_CONFIG_GLOBAL=/dev/null GIT_CONFIG_NOSYSTEM=1
export GIT_AUTHOR_NAME=folio-test GIT_AUTHOR_EMAIL=test@localhost
export GIT_COMMITTER_NAME=folio-test GIT_COMMITTER_EMAIL=test@localhost

tmp=$(mktemp -d "${TMPDIR:-/tmp}/folio-promotion-negatives.XXXXXX")
trap 'chmod -R u+w "$tmp" 2>/dev/null; rm -rf "$tmp"' EXIT
repo=$tmp/repo
accepted=0 rejected=0

accept() {
    local label=$1
    shift
    if ! "$@" > "$tmp/last.log" 2>&1; then
        echo "FAIL: expected acceptance: $label" >&2
        tail -n 40 "$tmp/last.log" >&2
        exit 1
    fi
    accepted=$((accepted + 1))
    echo "ok  accepted  $label"
}

reject() {
    local label=$1
    shift
    if "$@" > "$tmp/last.log" 2>&1; then
        echo "FAIL: verification passed for: $label" >&2
        tail -n 40 "$tmp/last.log" >&2
        exit 1
    fi
    rejected=$((rejected + 1))
    echo "ok  rejected  $label"
}

# --- Synthetic repository: main (1.0.0 predecessor), candidate, an unauthorized twin and the PR merge.
gradle_file() {
    mkdir -p "$repo/app"
    cat > "$repo/app/build.gradle.kts" <<EOF
android {
    defaultConfig {
        applicationId = "dev.folio.notes"
        versionCode = $2
        versionName = "$1"
    }
}
EOF
}
mkdir -p "$repo"
git -C "$repo" init --quiet -b main
cp -a "$SRC/scripts" "$SRC/.github" "$repo/"
printf 'build/\n' > "$repo/.gitignore"
gradle_file 0.9.0 11
git -C "$repo" add -A
git -C "$repo" commit --quiet -m "Stable release"
stable=$(git -C "$repo" rev-parse HEAD)
gradle_file 1.0.0 12
git -C "$repo" commit --quiet -am "Prepare 1.0.0"
candidate=$(git -C "$repo" rev-parse HEAD)
git -C "$repo" branch candidate "$candidate"
git -C "$repo" checkout --quiet --detach "$stable"
git -C "$repo" update-ref refs/heads/main "$stable"
# Same tree as the candidate but built outside the candidate branch.
rogue=$(git -C "$repo" commit-tree "$candidate^{tree}" -p "$stable" -m "Unreviewed copy")
git -C "$repo" branch feature/rogue "$rogue"
git -C "$repo" merge --quiet --no-ff --no-edit -m "Merge pull request #0 from test/folio/candidate" "$candidate"
merge=$(git -C "$repo" rev-parse HEAD)
for jar in "$SRC"/build/tools/bundletool-all-*.jar; do
    [[ -f $jar ]] && mkdir -p "$repo/build/tools" && cp "$jar" "$repo/build/tools/"
done

# --- Synthetic release artifacts built with aapt2 and bundletool.
make_artifacts() { # out version code [debuggable]
    local out=$1 version=$2 code=$3 debuggable=${4:-false} work
    work=$(mktemp -d "$tmp/build.XXXXXX")
    mkdir -p "$out" "$work/module/manifest" "$work/module/dex"
    cat > "$work/AndroidManifest.xml" <<EOF
<manifest xmlns:android="http://schemas.android.com/apk/res/android" package="dev.folio.notes">
    <application android:label="Folio synthetic" android:debuggable="$debuggable"/>
</manifest>
EOF
    local -a link=(-I "$android_jar" --manifest "$work/AndroidManifest.xml" --version-code "$code"
        --version-name "$version" --min-sdk-version 26 --target-sdk-version 37)
    "$tools/aapt2" link -o "$out/Folio.apk" "${link[@]}"
    "$tools/aapt2" link --proto-format -o "$work/proto.apk" "${link[@]}"
    (cd "$work/module" && unzip -qq ../proto.apk && mv AndroidManifest.xml manifest/ &&
        printf 'dex\n035\0synthetic' > dex/classes.dex && zip -qr ../base.zip .)
    "$repo/scripts/bundletool.sh" build-bundle --modules="$work/base.zip" --output="$out/Folio.aab" >/dev/null
}

# Candidate archive in the exact layout of verify-candidate.sh; manifest.json is produced by the
# Python block extracted from verify-candidate.sh itself.
make_candidate() { # dir commit artifacts version code
    local dir=$1 commit=$2 artifacts=$3 version=$4 code=$5
    mkdir -p "$dir"
    cp "$artifacts/Folio.apk" "$artifacts/Folio.aab" "$dir/"
    (cd "$dir" && sha256sum Folio.apk Folio.aab > SHA256SUMS)
    printf '%s\n' "$commit" > "$dir/commit"
    git -C "$repo" rev-parse "$commit^{tree}" > "$dir/tree"
    "$tools/aapt2" dump badging "$dir/Folio.apk" | sed -n '1p' > "$dir/package.txt"
    jq -n --arg v "$version" --argjson c "$code" '{applicationId:"dev.folio.notes", versionName:$v, versionCode:$c,
        buildType:"release", debuggable:false, artifacts:{"Folio.apk":{abis:[]}, "Folio.aab":{abis:[]}}}' \
        > "$dir/local-signer-validation.json"
    sed -n "/<<'PYTHON'\$/,/^PYTHON\$/p" "$repo/scripts/verify-candidate.sh" | sed '1d;$d' > "$tmp/candidate-manifest.py"
    python3 "$tmp/candidate-manifest.py" "$dir"
}

# An attacker who controls the archive can rewrite every derived value; only git and the APK remain.
rehash() {
    local dir=$1 name
    (cd "$dir" && sha256sum Folio.apk Folio.aab > SHA256SUMS)
    "$tools/aapt2" dump badging "$dir/Folio.apk" | sed -n '1p' > "$dir/package.txt"
    for name in Folio.apk Folio.aab; do
        jq --arg n "$name" --arg sha "$(sha256sum "$dir/$name" | cut -d' ' -f1)" --argjson bytes "$(stat -c %s "$dir/$name")" \
            '.artifacts[$n].sha256 = $sha | .artifacts[$n].bytes = $bytes' "$dir/manifest.json" > "$dir/m" && mv "$dir/m" "$dir/manifest.json"
    done
}

edit_manifest() { jq "$2" "$1/manifest.json" > "$1/m" && mv "$1/m" "$1/manifest.json"; }

variant() {
    local dir=$tmp/variants/$1
    rm -rf "$dir"
    mkdir -p "$tmp/variants"
    cp -a "$good" "$dir"
    printf '%s\n' "$dir"
}

promote() { (cd "$repo" && scripts/verify-promotion.sh "$1" "$2" "$3"); }

echo "== Building synthetic artifacts"
make_artifacts "$tmp/art/good" 1.0.0 12
make_artifacts "$tmp/art/next" 1.0.1 13
make_artifacts "$tmp/art/debug" 1.0.0 12 true
good=$tmp/candidate-good
make_candidate "$good" "$candidate" "$tmp/art/good" 1.0.0 12

echo "== Promotion gate (verify-promotion.sh)"
accept "authorized candidate on the merge commit" promote "$good" "$merge" "$candidate"

d=$(variant modified-apk); printf 'tampered' >> "$d/Folio.apk"
reject "modified APK" promote "$d" "$merge" "$candidate"
d=$(variant modified-apk-resummed); printf 'tampered' >> "$d/Folio.apk"; (cd "$d" && sha256sum Folio.apk Folio.aab > SHA256SUMS)
reject "modified APK with regenerated SHA256SUMS" promote "$d" "$merge" "$candidate"
d=$(variant modified-aab); printf 'tampered' >> "$d/Folio.aab"
reject "modified AAB" promote "$d" "$merge" "$candidate"

d=$(variant manifest-debuggable); edit_manifest "$d" '.debuggable = true'
reject "altered manifest: debuggable" promote "$d" "$merge" "$candidate"
d=$(variant manifest-signing); edit_manifest "$d" '.signing = "local-validation"'
reject "altered manifest: signed review build presented as unsigned candidate" promote "$d" "$merge" "$candidate"
d=$(variant manifest-tree); edit_manifest "$d" ".tree = \"$(git -C "$repo" rev-parse "$stable^{tree}")\""
reject "altered manifest: tree" promote "$d" "$merge" "$candidate"
d=$(variant manifest-application); edit_manifest "$d" '.applicationId = "dev.folio.notes.review"'
reject "altered manifest: applicationId" promote "$d" "$merge" "$candidate"
d=$(variant manifest-bytes); edit_manifest "$d" '.artifacts["Folio.apk"].bytes += 1'
reject "altered manifest: APK size" promote "$d" "$merge" "$candidate"
d=$(variant manifest-build-type); edit_manifest "$d" '.buildType = "debug"'
reject "altered manifest: build type" promote "$d" "$merge" "$candidate"

d=$(variant sums-wrong); sed -i -E '1s/^[0-9a-f]{64}/0000000000000000000000000000000000000000000000000000000000000000/' "$d/SHA256SUMS"
reject "wrong hash in SHA256SUMS" promote "$d" "$merge" "$candidate"
d=$(variant manifest-hash); edit_manifest "$d" '.artifacts["Folio.aab"].sha256 = "0000000000000000000000000000000000000000000000000000000000000000"'
reject "wrong hash in manifest.json" promote "$d" "$merge" "$candidate"

reject "wrong commit: expected SHA is not the archive's" promote "$good" "$merge" "$stable"
d=$(variant commit-file); printf '%s\n' "$stable" > "$d/commit"
reject "wrong commit: commit file rewritten" promote "$d" "$merge" "$stable"
d=$(variant manifest-commit); edit_manifest "$d" ".commit = \"$stable\""
reject "wrong commit: manifest commit differs" promote "$d" "$merge" "$candidate"
d=$(variant tree-file); git -C "$repo" rev-parse "$stable^{tree}" > "$d/tree"
reject "wrong tree file" promote "$d" "$merge" "$candidate"

d=$(variant version-both); cp "$tmp/art/next/Folio.apk" "$tmp/art/next/Folio.aab" "$d/"; rehash "$d"
edit_manifest "$d" '.versionName = "1.0.1" | .versionCode = 13'
reject "wrong version: coherent 1.0.1 (13) archive for a 1.0.0 (12) commit" promote "$d" "$merge" "$candidate"
d=$(variant version-aab); cp "$tmp/art/next/Folio.aab" "$d/"; rehash "$d"
reject "wrong version: AAB differs from APK" promote "$d" "$merge" "$candidate"
d=$(variant version-package); sed -i "s/versionName='1.0.0'/versionName='1.0.1'/" "$d/package.txt"
reject "wrong version: package.txt" promote "$d" "$merge" "$candidate"
d=$(variant debuggable-bundle); cp "$tmp/art/debug/Folio.apk" "$tmp/art/debug/Folio.aab" "$d/"; rehash "$d"
reject "debuggable bundle with coherent metadata" promote "$d" "$merge" "$candidate"

for name in Folio.apk Folio.aab SHA256SUMS manifest.json package.txt tree commit; do
    d=$(variant "missing-$name"); rm "$d/$name"
    reject "missing artifact: $name" promote "$d" "$merge" "$candidate"
done

rogue_dir=$tmp/candidate-rogue
make_candidate "$rogue_dir" "$rogue" "$tmp/art/good" 1.0.0 12
reject "unauthorized build: commit not reachable from the candidate branch" promote "$rogue_dir" "$merge" "$rogue"
reject "unauthorized promotion: target tree differs from the candidate (main not merged)" promote "$good" "$stable" "$candidate"

echo "== Candidate provenance (fetch-candidate.sh through scripts/ci-local.sh)"
ci() { (cd "$repo" && CI_LOCAL_WORK=$tmp/work scripts/ci-local.sh "$@" --repo test/folio); }
run_record() { # state id workflow branch event sha conclusion repo
    local dir=$1/runs/$2
    mkdir -p "$dir/artifacts/candidate-$6"
    cp -a "$good/." "$dir/artifacts/candidate-$6/"
    jq -n --argjson id "$2" --arg wf "$3" --arg br "$4" --arg ev "$5" --arg sha "$6" --arg c "$7" --arg repo "$8" \
        '{id:$id, workflow:$wf, branch:$br, event:$ev, sha:$sha, status:"completed", conclusion:$c, repository:$repo}' > "$dir/run.json"
}
fetch() { CI_LOCAL_STATE=$1 ci fetch-candidate "$2" --dest "$3"; }
run_record "$tmp/state-ok" 1000 candidate.yml candidate push "$candidate" success test/folio
accept "candidate run on the candidate branch" fetch "$tmp/state-ok" "$candidate" "$tmp/fetched"
accept "fetched archive matches and verifies" bash -c "diff -r '$good' '$tmp/fetched' && cd '$repo' && scripts/verify-promotion.sh '$tmp/fetched' '$merge' '$candidate'"
run_record "$tmp/state-branch" 1001 candidate.yml feature/rogue push "$candidate" success test/folio
reject "unauthorized build: run from a feature branch" fetch "$tmp/state-branch" "$candidate" "$tmp/f1"
run_record "$tmp/state-failed" 1002 candidate.yml candidate push "$candidate" failure test/folio
reject "unauthorized build: failed candidate run" fetch "$tmp/state-failed" "$candidate" "$tmp/f2"
run_record "$tmp/state-workflow" 1003 quality.yml candidate push "$candidate" success test/folio
reject "unauthorized build: artifact from another workflow" fetch "$tmp/state-workflow" "$candidate" "$tmp/f3"
run_record "$tmp/state-fork" 1004 candidate.yml candidate push "$candidate" success someone/fork
reject "unauthorized build: run in another repository" fetch "$tmp/state-fork" "$candidate" "$tmp/f4"
run_record "$tmp/state-event" 1005 candidate.yml candidate pull_request "$candidate" success test/folio
reject "unauthorized build: pull_request event" fetch "$tmp/state-event" "$candidate" "$tmp/f5"
reject "unauthorized build: no candidate run for the commit" fetch "$tmp/state-ok" "$rogue" "$tmp/f6"
reject "malformed candidate SHA" fetch "$tmp/state-ok" "${candidate:0:12}" "$tmp/f7"

echo "== Local CI guards"
reject "promotion without --dry-run" ci promotion --candidate "$candidate"
reject "release without --dry-run" ci release --candidate "$candidate"
reject "candidate phase without a named disposable AVD" env -u CI_LOCAL_AVD ANDROID_SERIAL=emulator-5554 "$repo/scripts/ci-local.sh" candidate
reject "candidate phase against a physical device serial" env ANDROID_SERIAL=R58M123ABC "$repo/scripts/ci-local.sh" candidate --avd folio-ci
reject "candidate phase against an emulator that is not the named AVD" \
    env ANDROID_SERIAL=emulator-5998 "$repo/scripts/ci-local.sh" candidate --avd folio-ci-disposable-test

echo "== Signing gate (release.yml sign job through scripts/ci-local.sh)"
inputs=$tmp/release-inputs
cp -a "$good" "$inputs"
printf 'Prepare 1.0.0\n' > "$inputs/RELEASE_NOTES.txt"
sign() { CI_LOCAL_STATE=$tmp/state-sign ci sign --inputs "$1" --out "$2" --cert-out "$3"; }
accept "sign job with a disposable key" sign "$inputs" "$tmp/signed" "$tmp/signed.cert"
cert=$(cat "$tmp/signed.cert")
accept "signed manifest records upload signing and the certificate" \
    jq -e --arg cert "$cert" '.signing == "upload" and .certificateSha256 == $cert' "$tmp/signed/manifest.json"
accept "test-apk-verification.sh on the signed APK" "$repo/scripts/test-apk-verification.sh" "$tmp/signed/Folio.apk" 1.0.0 12 "$cert" false
accept "test-aab-verification.sh on the signed AAB" "$repo/scripts/test-aab-verification.sh" "$tmp/signed/Folio.aab" 1.0.0 12 "$cert"
apk_sha=$(sha256sum "$tmp/signed/Folio.apk" | cut -d' ' -f1)
aab_sha=$(sha256sum "$tmp/signed/Folio.aab" | cut -d' ' -f1)
verify_signed() { (cd "$repo" && scripts/verify-artifacts.sh "$@"); }
accept "verify-artifacts.sh with approved values" verify_signed "$tmp/signed" 1.0.0 12 "$cert" "$cert" "$apk_sha" "$aab_sha"

other=$tmp/other-key
mkdir "$other"
openssl rand -hex 16 > "$other/password"
keytool -genkeypair -storetype PKCS12 -alias other -dname 'CN=Folio unexpected test signer' -keyalg RSA -keysize 2048 \
    -validity 2 -keystore "$other/key.p12" -storepass:file "$other/password" > /dev/null 2>&1
other_cert=$(keytool -exportcert -alias other -keystore "$other/key.p12" -storepass:file "$other/password" | sha256sum | cut -d' ' -f1)
reject "unexpected certificate expected for the APK" verify_signed "$tmp/signed" 1.0.0 12 "$other_cert" "$cert" "$apk_sha" "$aab_sha"
reject "unexpected certificate expected for the AAB" verify_signed "$tmp/signed" 1.0.0 12 "$cert" "$other_cert" "$apk_sha" "$aab_sha"
resigned=$tmp/resigned
cp -a "$tmp/signed" "$resigned"
"$tools/apksigner" sign --ks "$other/key.p12" --ks-pass "file:$other/password" --out "$resigned/Folio.apk" "$inputs/Folio.apk"
reject "APK signed by an unexpected key" verify_signed "$resigned" 1.0.0 12 "$cert" "$cert" \
    "$(sha256sum "$resigned/Folio.apk" | cut -d' ' -f1)" "$aab_sha"
d=$tmp/signed-modified
cp -a "$tmp/signed" "$d"
printf 'tampered' >> "$d/Folio.apk"
reject "modified signed APK (approved hash)" verify_signed "$d" 1.0.0 12 "$cert" "$cert" "$apk_sha" "$aab_sha"
reject "modified signed APK (recomputed hash)" verify_signed "$d" 1.0.0 12 "$cert" "$cert" \
    "$(sha256sum "$d/Folio.apk" | cut -d' ' -f1)" "$aab_sha"
reject "wrong version expected at signing" verify_signed "$tmp/signed" 1.0.1 13 "$cert" "$cert" "$apk_sha" "$aab_sha"
d=$tmp/inputs-modified
cp -a "$inputs" "$d"
printf 'tampered' >> "$d/Folio.apk"
reject "sign job refuses modified release inputs" sign "$d" "$tmp/signed-x1" "$tmp/x1.cert"
d=$tmp/inputs-missing
cp -a "$inputs" "$d"
rm "$d/Folio.aab"
reject "sign job refuses release inputs with a missing AAB" sign "$d" "$tmp/signed-x2" "$tmp/x2.cert"

echo "== Release assets"
python3 - "$tmp/release.png" <<'PY'
import struct, sys, zlib
def chunk(kind, data):
    return struct.pack(">I", len(data)) + kind + data + struct.pack(">I", zlib.crc32(kind + data) & 0xffffffff)
png = b"\x89PNG\r\n\x1a\n" + chunk(b"IHDR", struct.pack(">IIBBBBB", 1, 1, 8, 2, 0, 0, 0))
png += chunk(b"IDAT", zlib.compress(b"\x00\xff\xff\xff")) + chunk(b"IEND", b"")
open(sys.argv[1], "wb").write(png)
PY
printf '# Folio 1.0.0\n\nSynthetic release notes.\n' > "$tmp/notes.md"
assets() { ci release-assets --signed "$tmp/signed" --cert "$1" --tag "$2" --notes "$3" --image "$4" --out "$5" --label disposable-test; }
check_assets() { ci verify-release-assets "$1" --cert "$cert" --tag v1.0.0; }
accept "release assets for v1.0.0" assets "$cert" v1.0.0 "$tmp/notes.md" "$tmp/release.png" "$tmp/assets"
accept "user-facing layout" bash -c "cd '$tmp/assets' && [[ \$(find dist play -type f | LC_ALL=C sort | tr '\n' ' ') == 'dist/Folio.apk dist/RELEASE_NOTES.md dist/SHA256SUMS dist/manifest.json dist/release-v1.0.0.png play/SHA256SUMS play/folio-1.0.0.aab ' ]]"
accept "SHA256SUMS verifies from a clean copy" bash -c "c=\$(mktemp -d '$tmp/clean.XXXXXX') && cp '$tmp/assets/dist/'* \"\$c\" && cd \"\$c\" && sha256sum --strict -c SHA256SUMS"
accept "manifest.json does not reference itself or SHA256SUMS" bash -c "! grep -Eq '\"(manifest\\.json|SHA256SUMS)\": *\\{' '$tmp/assets/dist/manifest.json'"
reject "tag v1.0.1 does not match versionName 1.0.0" assets "$cert" v1.0.1 "$tmp/notes.md" "$tmp/release.png" "$tmp/a1"
reject "tag without the v prefix" assets "$cert" 1.0.0 "$tmp/notes.md" "$tmp/release.png" "$tmp/a2"
reject "unexpected certificate for the release assets" assets "$other_cert" v1.0.0 "$tmp/notes.md" "$tmp/release.png" "$tmp/a3"
reject "release image that is not a PNG" assets "$cert" v1.0.0 "$tmp/notes.md" "$tmp/notes.md" "$tmp/a4"
reject "empty release notes" assets "$cert" v1.0.0 /dev/null "$tmp/release.png" "$tmp/a5"
reject "existing output directory is never overwritten" assets "$cert" v1.0.0 "$tmp/notes.md" "$tmp/release.png" "$tmp/assets"
copy_assets() { rm -rf "$tmp/assets-$1"; cp -a "$tmp/assets" "$tmp/assets-$1"; printf '%s\n' "$tmp/assets-$1"; }
d=$(copy_assets apk); printf 'tampered' >> "$d/dist/Folio.apk"
reject "modified distributed APK" check_assets "$d"
d=$(copy_assets manifest); jq '.versionCode = 13' "$d/dist/manifest.json" > "$d/m" && mv "$d/m" "$d/dist/manifest.json"
reject "altered release manifest.json" check_assets "$d"
d=$(copy_assets manifest-resummed); jq '.files["Folio.apk"].sha256 = "00"' "$d/dist/manifest.json" > "$d/m" && mv "$d/m" "$d/dist/manifest.json"
(cd "$d/dist" && sha256sum Folio.apk RELEASE_NOTES.md release-v1.0.0.png manifest.json > SHA256SUMS)
reject "wrong APK hash in manifest.json with regenerated SHA256SUMS" check_assets "$d"
d=$(copy_assets extra); printf 'x' > "$d/dist/extra.txt"
reject "unlisted extra file in dist" check_assets "$d"
d=$(copy_assets missing); rm "$d/play/folio-1.0.0.aab"
reject "missing AAB" check_assets "$d"
d=$(copy_assets missing-image); rm "$d/dist/release-v1.0.0.png"
reject "missing release image" check_assets "$d"
reject "verification against the wrong tag" ci verify-release-assets "$tmp/assets" --cert "$cert" --tag v1.0.1

echo "== Public certificate and complete source archive"
"$tools/apksigner" verify --print-certs-pem "$tmp/signed/Folio.apk" | sed -n '/BEGIN CERTIFICATE/,/END CERTIFICATE/p' > "$tmp/release.pem"
keytool -exportcert -rfc -alias other -keystore "$other/key.p12" -storepass:file "$other/password" > "$tmp/other.pem" 2>/dev/null
mkdir -p "$tmp/src/folio-1.0.0/app" && printf 'plugins {}\n' > "$tmp/src/folio-1.0.0/app/build.gradle.kts"
tar -C "$tmp/src" -czf "$tmp/source.tar.gz" folio-1.0.0
mkdir -p "$tmp/badsrc/other" && printf 'x' > "$tmp/badsrc/other/README" && tar -C "$tmp/badsrc" -czf "$tmp/bad-source.tar.gz" other
full() { ci release-assets --signed "$tmp/signed" --cert "$cert" --tag v1.0.0 --notes "$tmp/notes.md" --image "$tmp/release.png" \
    --out "$1" --label disposable-test --pem "$2" --source "$3"; }
accept "release assets with certificate and source archive" full "$tmp/assets-full" "$tmp/release.pem" "$tmp/source.tar.gz"
accept "full layout lists certificate and source" bash -c "cd '$tmp/assets-full/dist' && [[ \$(ls | LC_ALL=C sort | tr '\n' ' ') == 'Folio-1.0.0-source.tar.gz Folio.apk RELEASE_NOTES.md SHA256SUMS folio-release.pem manifest.json release-v1.0.0.png ' ]] && sha256sum --strict -c SHA256SUMS"
accept "manifest records platform facts and pinned libraries" jq -e '.platform.minSdk == 26 and (.platform.libraries | type) == "array" and .files["folio-release.pem"].sha256 != null' "$tmp/assets-full/dist/manifest.json"
reject "public certificate of another key" full "$tmp/af1" "$tmp/other.pem" "$tmp/source.tar.gz"
reject "source archive without the Folio tree" full "$tmp/af2" "$tmp/release.pem" "$tmp/bad-source.tar.gz"
d=$tmp/af3; cp -a "$tmp/assets-full" "$d"
cp "$tmp/other.pem" "$d/dist/folio-release.pem"; (cd "$d/dist" && sha256sum $(ls | grep -v SHA256SUMS) > SHA256SUMS)
reject "swapped certificate with regenerated SHA256SUMS" check_assets "$d"

echo "== Phase dry runs (promotion.yml and release.yml executed by scripts/ci-local.sh)"
run_record "$tmp/state-phases" 2000 candidate.yml candidate push "$candidate" success test/folio
phase() { CI_LOCAL_STATE=$tmp/state-phases ci "$@"; }
accept "promotion --dry-run" phase promotion --dry-run --candidate "$candidate"
accept "release --dry-run with release assets" phase release --dry-run --candidate "$candidate" \
    --notes "$tmp/notes.md" --image "$tmp/release.png"
accept "release run produced the distribution layout" bash -c "ls '$tmp/state-phases'/runs/*/release-assets/dist/Folio.apk"
reject "promotion --dry-run without a successful candidate run" phase promotion --dry-run --candidate "$rogue"
reject "release --dry-run with a tag that does not match versionName" phase release --dry-run --candidate "$candidate" --tag v1.0.1
reject "release --dry-run when the tag commit is not on main" phase release --dry-run --candidate "$candidate" --tag-commit "$rogue"

if [[ -n $real_candidate ]]; then
    echo "== Real candidate archive $real_candidate against $SRC refs/heads/candidate"
    real_commit=$(cat "$real_candidate/commit")
    real_promote() { (cd "$SRC" && scripts/verify-promotion.sh "$1" "$real_commit" "$2"); }
    cp -a "$real_candidate" "$tmp/real"
    accept "real candidate archive" real_promote "$tmp/real" "$real_commit"
    cp -a "$real_candidate" "$tmp/real-apk"; chmod u+w "$tmp/real-apk/Folio.apk"; printf 'x' >> "$tmp/real-apk/Folio.apk"
    reject "real archive: modified APK" real_promote "$tmp/real-apk" "$real_commit"
    reject "real archive: wrong commit" real_promote "$tmp/real" "$(git -C "$SRC" rev-parse "$real_commit^")"
    cp -a "$real_candidate" "$tmp/real-missing"; rm -f "$tmp/real-missing/Folio.aab"
    reject "real archive: missing AAB" real_promote "$tmp/real-missing" "$real_commit"
fi

echo "All checks passed: $accepted accepted baselines, $rejected rejections."
