#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
: "${ANDROID_SERIAL:?Point ANDROID_SERIAL at an isolated test emulator}"
[[ "$ANDROID_SERIAL" == emulator-* ]]
[[ "$(adb -s "$ANDROID_SERIAL" shell getprop ro.kernel.qemu | tr -d '\r')" == 1 ]]
candidate_ref=refs/heads/candidate
stable_ref=refs/heads/main
if [[ ${GITHUB_ACTIONS:-false} == true ]]; then
    candidate_ref=refs/remotes/origin/candidate
    stable_ref=refs/remotes/origin/main
fi
[[ "$(git rev-parse HEAD)" == "$(git rev-parse "$candidate_ref")" ]]
[[ -z "$(git status --porcelain)" ]]
code=$(sed -nE 's/^ +versionCode = ([0-9]+).*/\1/p' app/build.gradle.kts)
previous=$(git show "$stable_ref:app/build.gradle.kts" | sed -nE 's/^ +versionCode = ([0-9]+).*/\1/p')
[[ "$code" =~ ^[0-9]+$ && "$previous" =~ ^[0-9]+$ ]]
(( code > previous ))
scripts/check.sh
python3 scripts/check-advisories.py
./gradlew :app:assembleDebugAndroidTest
adb -s "$ANDROID_SERIAL" install -r app/build/outputs/apk/debug/app-debug.apk
adb -s "$ANDROID_SERIAL" install -r app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
result=$(adb -s "$ANDROID_SERIAL" shell am instrument -w -r dev.folio.notes.test/androidx.test.runner.AndroidJUnitRunner)
printf '%s\n' "$result"
grep -Eq '^OK \([1-9][0-9]* tests?\)' <<< "$result"
scripts/build-release.sh
out=build/candidate
mkdir -p "$out"
cp app/build/outputs/apk/release/app-release-unsigned.apk "$out/Folio.apk"
cp app/build/outputs/bundle/release/app-release.aab "$out/Folio.aab"
(
    cd "$out"
    unzip -tqq Folio.apk
    scripts_dir=../../scripts
    "$scripts_dir/bundletool.sh" validate --bundle="$(pwd)/Folio.aab"
    sha256sum Folio.apk Folio.aab > SHA256SUMS
    git rev-parse HEAD > commit
    git rev-parse HEAD^{tree} > tree
    "${ANDROID_HOME:?}/build-tools/37.0.0/aapt2" dump badging Folio.apk | sed -n '1p' > package.txt
)
cp build/validation-release/manifest.json "$out/local-signer-validation.json"
python3 - "$out" <<'PYTHON'
import hashlib, json, sys
from pathlib import Path
root = Path(sys.argv[1])
review = json.loads((root / "local-signer-validation.json").read_text())
manifest = {key: review[key] for key in ("applicationId", "versionName", "versionCode", "buildType", "debuggable")}
manifest.update(commit=(root / "commit").read_text().strip(), tree=(root / "tree").read_text().strip(), signing="unsigned")
manifest["artifacts"] = {name: {"bytes": (root / name).stat().st_size,
                                "sha256": hashlib.sha256((root / name).read_bytes()).hexdigest(),
                                "abis": review["artifacts"][name]["abis"]} for name in ("Folio.apk", "Folio.aab")}
(root / "manifest.json").write_text(json.dumps(manifest, indent=2) + "\n")
PYTHON
