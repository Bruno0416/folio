#!/usr/bin/env bash
# Validate an immutable candidate archive against the authoritative git refs.
set -euo pipefail
dir=${1:?Candidate archive}
target=${2:?Promotion target commit}
expected=${3:?Expected reviewed candidate SHA}
candidate=$(cat "$dir/commit")
[[ "$candidate" == "$expected" ]]
[[ "$(jq -er .commit "$dir/manifest.json")" == "$expected" ]]
[[ "$candidate" =~ ^[0-9a-f]{40}$ ]]
candidate_ref=refs/heads/candidate
if [[ ${GITHUB_ACTIONS:-false} == true ]]; then candidate_ref=refs/remotes/origin/candidate; fi
git merge-base --is-ancestor "$candidate" "$candidate_ref"
[[ "$(git rev-parse "$target^{tree}")" == "$(git rev-parse "$candidate^{tree}")" ]]
[[ "$(cat "$dir/tree")" == "$(git rev-parse "$candidate^{tree}")" ]]
(cd "$dir" && sha256sum -c SHA256SUMS)
badging=$("${ANDROID_HOME:?}/build-tools/37.0.0/aapt2" dump badging "$dir/Folio.apk")
[[ "${badging%%$'\n'*}" == "$(cat "$dir/package.txt")" ]]
version=$(git show "$candidate:app/build.gradle.kts" | sed -nE 's/^ +versionName = "([^"]+)".*/\1/p')
code=$(git show "$candidate:app/build.gradle.kts" | sed -nE 's/^ +versionCode = ([0-9]+).*/\1/p')
[[ -n "$version" && -n "$code" ]]
[[ "${badging%%$'\n'*}" == "package: name='dev.folio.notes' versionCode='$code' versionName='$version' "* ]]
scripts/bundletool.sh validate --bundle="$(realpath "$dir/Folio.aab")"
