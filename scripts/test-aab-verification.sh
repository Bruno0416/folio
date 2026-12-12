#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
bundle=${1:?Signed AAB}
version=${2:?Version}
code=${3:?Code}
cert=${4:?Expected certificate fingerprint}
digest=$(sha256sum "$bundle" | cut -d' ' -f1)
reject() {
    if scripts/verify-aab.sh "$@" > /dev/null 2>&1; then
        echo "Invalid AAB passed" >&2
        exit 1
    fi
}
reject "$bundle" "$version" "$code" "$cert" invalid
reject "$bundle" "$version" "$code" invalid "$digest"
reject "$bundle" "$version" 0 "$cert" "$digest"
tmp=$(mktemp -d)
trap 'rm -rf "$tmp"' EXIT
python3 - "$bundle" "$tmp" <<'PY'
import sys
from pathlib import Path
from zipfile import ZipFile
root = Path(sys.argv[2])
with ZipFile(sys.argv[1]) as original, ZipFile(root / "unsigned.aab", "w") as unsigned, ZipFile(root / "altered.aab", "w") as altered:
    for entry in original.infolist():
        payload = original.read(entry)
        signature = entry.filename.upper().startswith("META-INF/") and entry.filename.upper().endswith((".RSA", ".SF", ".EC", ".DSA"))
        if not signature:
            unsigned.writestr(entry, payload)
        if entry.filename == "base/dex/classes.dex":
            payload += b"test"
        altered.writestr(entry, payload)
PY
for file in "$tmp/unsigned.aab" "$tmp/altered.aab"; do
    reject "$file" "$version" "$code" "$cert" "$(sha256sum "$file" | cut -d' ' -f1)"
done
echo "AAB rejected wrong checksum, certificate, version, unsigned and altered payloads."
