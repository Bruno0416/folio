#!/usr/bin/env bash
# Exercise `scripts/ci-local.sh all --dry-run` end to end in seconds, without Gradle or an emulator.
# A throwaway repository carries this checkout's workflows and scripts, a stub gradlew that emits
# synthetic release outputs, stub private libraries and a fake SDK whose adb plays a booted
# disposable AVD. Every workflow step, verification script, signing command and release-asset
# check runs for real. This checkout's refs and build directory are not touched.
set -euo pipefail
SRC=$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)
REAL_SDK=${ANDROID_HOME:-${ANDROID_SDK_ROOT:-$HOME/Android/Sdk}}
[[ -x $REAL_SDK/build-tools/37.0.0/aapt2 && -f $REAL_SDK/platforms/android-37.0/android.jar ]] \
    || { echo "Needs build-tools 37.0.0 and platforms/android-37.0 in $REAL_SDK" >&2; exit 1; }
unset GITHUB_ACTIONS CI_LOCAL_STATE CI_LOCAL_WORK
export GIT_CONFIG_GLOBAL=/dev/null GIT_CONFIG_NOSYSTEM=1
export GIT_AUTHOR_NAME=folio-test GIT_AUTHOR_EMAIL=test@localhost
export GIT_COMMITTER_NAME=folio-test GIT_COMMITTER_EMAIL=test@localhost
tmp=$(mktemp -d "${TMPDIR:-/tmp}/folio-ci-local-test.XXXXXX")
trap 'chmod -R u+w "$tmp" 2>/dev/null; rm -rf "$tmp"' EXIT
repo=$tmp/repo

# Fake SDK: real build tools and platform, stub adb that reports a booted AVD named folio-ci-test.
sdk=$tmp/sdk
mkdir -p "$sdk/build-tools" "$sdk/platforms" "$sdk/platform-tools"
ln -s "$REAL_SDK/build-tools/37.0.0" "$sdk/build-tools/37.0.0"
ln -s "$REAL_SDK/platforms/android-37.0" "$sdk/platforms/android-37.0"
cat > "$sdk/platform-tools/adb" <<'EOF'
#!/usr/bin/env bash
[[ $1 == -s ]] && shift 2
case "$*" in
    get-state) echo device ;;
    "emu avd name") printf 'folio-ci-test\r\nOK\r\n' ;;
    "shell getprop ro.kernel.qemu"|"shell getprop sys.boot_completed") printf '1\r\n' ;;
    install*) echo Success ;;
    "shell am instrument"*) printf 'INSTRUMENTATION_STATUS_CODE: 0\nOK (3 tests)\n' ;;
    *) echo "stub adb: unexpected $*" >&2; exit 1 ;;
esac
EOF
chmod +x "$sdk/platform-tools/adb"

# Synthetic release outputs for the stub gradlew.
art=$tmp/art
mkdir -p "$art/module/manifest" "$art/module/dex"
cat > "$art/AndroidManifest.xml" <<'EOF'
<manifest xmlns:android="http://schemas.android.com/apk/res/android" package="dev.folio.notes">
    <application android:label="Folio synthetic"/>
</manifest>
EOF
link=(-I "$REAL_SDK/platforms/android-37.0/android.jar" --manifest "$art/AndroidManifest.xml"
    --version-code 12 --version-name 1.0.0 --min-sdk-version 26 --target-sdk-version 37)
"$REAL_SDK/build-tools/37.0.0/aapt2" link -o "$art/app-release-unsigned.apk" "${link[@]}"
"$REAL_SDK/build-tools/37.0.0/aapt2" link --proto-format -o "$art/proto.apk" "${link[@]}"
(cd "$art/module" && unzip -qq ../proto.apk && mv AndroidManifest.xml manifest/ &&
    printf 'dex\n035\0synthetic' > dex/classes.dex && zip -qr ../base.zip .)

# Synthetic repository with this checkout's workflows and scripts.
mkdir -p "$repo/gradle/wrapper" "$repo/app"
git -C "$repo" init --quiet -b main
cp -a "$SRC/scripts" "$SRC/.github" "$repo/"
cp "$SRC/gradle/wrapper/gradle-wrapper.jar" "$repo/gradle/wrapper/"
for jar in "$SRC"/build/tools/bundletool-all-*.jar; do
    [[ -f $jar ]] && mkdir -p "$repo/build/tools" && cp "$jar" "$repo/build/tools/"
done
"$repo/scripts/bundletool.sh" build-bundle --modules="$art/base.zip" --output="$art/app-release.aab" >/dev/null
printf 'build/\nthird_party/\n' > "$repo/.gitignore"
cat > "$repo/gradlew" <<'EOF'
#!/usr/bin/env bash
echo "stub gradlew $*"
out=app/build/outputs
mkdir -p app/build/reports/dependency-policy "$out/apk/release" "$out/bundle/release" "$out/apk/debug" "$out/apk/androidTest/debug"
: > app/build/reports/dependency-policy/modules.txt
cp "$FOLIO_TEST_ART/app-release-unsigned.apk" "$out/apk/release/"
cp "$FOLIO_TEST_ART/app-release.aab" "$out/bundle/release/"
cp "$FOLIO_TEST_ART/app-release-unsigned.apk" "$out/apk/debug/app-debug.apk"
cp "$FOLIO_TEST_ART/app-release-unsigned.apk" "$out/apk/androidTest/debug/app-debug-androidTest.apk"
EOF
chmod +x "$repo/gradlew"
sed -i '/^checkout /d' "$repo/scripts/setup-libraries.sh"
for name in fluent-icons-compose expressive-motion-compose; do
    lib=$tmp/libs/$name
    mkdir -p "$lib"
    git -C "$lib" init --quiet
    echo stub > "$lib/README"
    git -C "$lib" add README
    git -C "$lib" commit --quiet -m stub
    git clone --quiet "$lib" "$repo/third_party/$name"
    echo "checkout $name $(git -C "$lib" rev-parse HEAD)" >> "$repo/scripts/setup-libraries.sh"
done
gradle_file() {
    printf 'android {\n    defaultConfig {\n        applicationId = "dev.folio.notes"\n        versionCode = %s\n        versionName = "%s"\n    }\n}\n' \
        "$2" "$1" > "$repo/app/build.gradle.kts"
}
gradle_file 0.9.0 11
git -C "$repo" add -A
git -C "$repo" commit --quiet -m "Stable release"
git -C "$repo" checkout --quiet -b release/1.0.0
gradle_file 1.0.0 12
git -C "$repo" commit --quiet -am "Prepare 1.0.0"
refs_before=$(git -C "$repo" for-each-ref)

python3 - "$tmp/release.png" <<'PY'
import struct, sys, zlib
def chunk(kind, data):
    return struct.pack(">I", len(data)) + kind + data + struct.pack(">I", zlib.crc32(kind + data) & 0xffffffff)
png = b"\x89PNG\r\n\x1a\n" + chunk(b"IHDR", struct.pack(">IIBBBBB", 1, 1, 8, 2, 0, 0, 0))
png += chunk(b"IDAT", zlib.compress(b"\x00\xff\xff\xff")) + chunk(b"IEND", b"")
open(sys.argv[1], "wb").write(png)
PY
printf '# Folio 1.0.0\n\nSynthetic release notes.\n' > "$tmp/notes.md"

state=$tmp/state
if ! (cd "$repo" && ANDROID_HOME=$sdk ANDROID_SERIAL=emulator-5554 FOLIO_TEST_ART=$art CI_LOCAL_STATE=$state \
    scripts/ci-local.sh all --dry-run --avd folio-ci-test --repo test/folio \
    --notes "$tmp/notes.md" --image "$tmp/release.png") > "$tmp/all.log" 2>&1; then
    tail -n 60 "$tmp/all.log" >&2
    echo "FAIL: ci-local.sh all --dry-run" >&2
    exit 1
fi

fail() { echo "FAIL: $*" >&2; exit 1; }
for workflow in quality.yml candidate.yml promotion.yml release.yml; do
    jq -se --arg wf "$workflow" 'map(select(.workflow == $wf and .conclusion == "success")) | length == 1' \
        "$state"/runs/*/run.json >/dev/null || fail "$workflow has no single successful run"
    echo "ok  $workflow succeeded"
done
jq -se 'map(.steps[] | select(.status != "success" and .status != "skipped")) | length == 0' "$state"/runs/*/run.json >/dev/null \
    || fail "a step did not succeed"
jq -se 'map(select(.workflow == "release.yml") | .steps[] | select(.job == "release-assets" and .status == "success")) | length == 1' \
    "$state"/runs/*/run.json >/dev/null || fail "release assets were not produced"
assets=$(echo "$state"/runs/*/release-assets)
[[ -f $assets/dist/folio-1.0.0.apk && -f $assets/play/folio-1.0.0.aab ]] || fail "distribution layout missing"
(cd "$assets/dist" && sha256sum --strict -c SHA256SUMS >/dev/null) || fail "dist/SHA256SUMS"
echo "ok  release assets in dist/ and play/ verify"
grep -q '^WOULD RUN: gh release create v1.0.0 ' "$tmp/all.log" || fail "publication commands were not printed"
grep -q '^WOULD RUN: git push origin refs/tags/v1.0.0$' "$tmp/all.log" || fail "tag push was not printed"
echo "ok  publication commands printed, not run"
[[ $(git -C "$repo" for-each-ref) == "$refs_before" ]] || fail "repository refs changed"
[[ -z $(git -C "$repo" status --porcelain) ]] || fail "repository working tree changed"
echo "ok  repository refs and working tree unchanged"
[[ -z $(ls -A "$state/work") ]] || fail "workspaces were not removed after success"
echo "ok  workspaces removed"
echo "ci-local.sh all --dry-run passed on the synthetic repository."
