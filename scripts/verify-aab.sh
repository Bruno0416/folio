#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
aab=$(realpath "${1:?AAB path}")
version=${2:?Expected version name}
code=${3:?Expected version code}
cert=${4:?Expected signer fingerprint}
digest=${5:?Expected checksum}
[[ "$digest" == "$(sha256sum "$aab" | cut -d' ' -f1)" ]]
scripts/bundletool.sh validate --bundle="$aab"
manifest=$(scripts/bundletool.sh dump manifest --bundle="$aab" --module=base)
printf '%s' "$manifest" | python3 -c '
import sys
import xml.etree.ElementTree as ET
m = ET.parse(sys.stdin).getroot()
a = "{http://schemas.android.com/apk/res/android}"
assert m.get("package") == "dev.folio.notes"
assert m.get(a + "versionName") == sys.argv[1]
assert m.get(a + "versionCode") == sys.argv[2]
assert m.find("application").get(a + "debuggable", "false") == "false"
' "$version" "$code"
tmp=$(mktemp -d)
trap 'rm -rf "$tmp"' EXIT
# Trust only the expected public certificate so jarsigner can run in strict mode.
keytool -printcert -rfc -jarfile "$aab" > "$tmp/cert.pem"
[[ $(openssl x509 -in "$tmp/cert.pem" -outform der | sha256sum | cut -d' ' -f1) == "$cert" ]]
keytool -importcert -noprompt -alias validation -file "$tmp/cert.pem" -keystore "$tmp/trust.p12" -storepass changeit >/dev/null
jarsigner -verify -strict -keystore "$tmp/trust.p12" -storepass changeit "$aab" validation
