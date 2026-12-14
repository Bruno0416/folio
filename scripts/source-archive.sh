#!/usr/bin/env bash
# Write the complete corresponding source of a release as one reproducible archive.
#
# GitHub's automatic "Source code" archives contain only this repository. Folio also builds the
# two companion libraries from source (Gradle composite builds), so this archive adds them at the
# exact revisions pinned in scripts/setup-libraries.sh of the same commit, under third_party/.
# The result extracts to folio-<version>/ and builds offline from Gradle's point of view of
# sources: `cd folio-<version> && ./gradlew assembleRelease` (no clone step needed).
#
# Usage: scripts/source-archive.sh COMMIT OUT.tar.gz
set -euo pipefail
commit=${1:?commit}
out=${2:?output .tar.gz}
cd "$(dirname "$0")/.."
[[ ! -e $out ]] || { echo "refusing to overwrite $out" >&2; exit 1; }
commit=$(git rev-parse --verify "$commit^{commit}")
version=$(git show "$commit:app/build.gradle.kts" | sed -nE 's/^\s*versionName = "([^"]+)".*/\1/p')
[[ -n $version ]] || { echo "versionName not found at $commit" >&2; exit 1; }
time=$(git show -s --format=%ct "$commit")
work=$(mktemp -d)
trap 'rm -rf "$work"' EXIT
root=$work/folio-$version
mkdir -p "$root"
git archive "$commit" | tar -x -C "$root"
while read -r name revision; do
    lib=$work/clone-$name
    if [[ -d third_party/$name/.git ]] && git -C "third_party/$name" cat-file -e "$revision^{commit}" 2>/dev/null; then
        git clone -q --no-checkout "third_party/$name" "$lib"
    else
        git clone -q --no-checkout "https://github.com/Bruno0416/$name.git" "$lib"
    fi
    mkdir -p "$root/third_party/$name"
    git -C "$lib" archive "$revision" | tar -x -C "$root/third_party/$name"
    printf '%s %s https://github.com/Bruno0416/%s\n' "$name" "$revision" "$name" >> "$root/third_party/REVISIONS"
done < <(git show "$commit:scripts/setup-libraries.sh" | sed -nE 's/^checkout ([a-z-]+) ([0-9a-f]{40})$/\1 \2/p')
printf 'Folio %s complete corresponding source\ncommit %s\ntree %s\n' \
    "$version" "$commit" "$(git rev-parse "$commit^{tree}")" > "$root/SOURCE"
mkdir -p "$(dirname "$out")"
tar --sort=name --mtime="@$time" --owner=0 --group=0 --numeric-owner --mode='u+rwX,go+rX,go-w' \
    --format=gnu -C "$work" -cf - "folio-$version" | gzip -9n > "$out"
sha256sum "$out"
