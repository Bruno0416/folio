#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
apk=${1:?Signed APK}
version=${2:?Version}
code=${3:?Code}
cert=${4:?Expected certificate}
debug=${5:?Debuggable flag}
digest=$(sha256sum "$apk" | cut -d' ' -f1)
verify=scripts/verify-apk.sh
"$verify" "$apk" "$version" "$code" "$cert" "$digest" "$debug"
reject() {
    if "$verify" "$@"; then echo "Invalid APK passed" >&2; exit 1; fi
}
reject "$apk" "$version" "$code" deadbeef "$digest" "$debug"
reject "$apk" invalid "$code" "$cert" "$digest" "$debug"
reject "$apk" "$version" "$code" "$cert" invalid "$debug"
tmp=$(mktemp -d)
trap 'rm -rf "$tmp"' EXIT
cp "$apk" "$tmp/altered.apk"
echo tampered >> "$tmp/altered.apk"
reject "$tmp/altered.apk" "$version" "$code" "$cert" "$(sha256sum "$tmp/altered.apk" | cut -d' ' -f1)" "$debug"
mkdir "$tmp/unsigned"
unzip -qq "$apk" -d "$tmp/unsigned"
(cd "$tmp/unsigned" && zip -qr "$tmp/unsigned.apk" . -x 'META-INF/*.RSA' 'META-INF/*.DSA' 'META-INF/*.EC' 'META-INF/*.SF')
reject "$tmp/unsigned.apk" "$version" "$code" "$cert" "$(sha256sum "$tmp/unsigned.apk" | cut -d' ' -f1)" "$debug"
