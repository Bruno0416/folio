#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
aab=$(realpath "${1:?AAB path}")
version=${2:?Expected version name}
code=${3:?Expected version code}
cert=${4:?Expected signer fingerprint}
digest=${5:?Expected checksum}
[[ "$digest" == "$(sha256sum "$aab" | cut -d' ' -f1)" ]]
scripts/verify-bundle-metadata.sh "$aab" "$version" "$code"
tmp=$(mktemp -d)
trap 'rm -rf "$tmp"' EXIT
# Trust only the expected public certificate so jarsigner can run in strict mode.
keytool -printcert -rfc -jarfile "$aab" > "$tmp/cert.pem"
[[ $(openssl x509 -in "$tmp/cert.pem" -outform der | sha256sum | cut -d' ' -f1) == "$cert" ]]
keytool -importcert -noprompt -alias validation -file "$tmp/cert.pem" -keystore "$tmp/trust.p12" -storepass changeit >/dev/null
jarsigner -verify -strict -keystore "$tmp/trust.p12" -storepass changeit "$aab" validation
