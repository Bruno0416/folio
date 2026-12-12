#!/usr/bin/env bash
# Invoked by the local reviewer build. The password and key stay in this checkout.
set -euo pipefail
umask 077
dir=.review-signing
mkdir -p "$dir"
chmod 700 "$dir"
(
    flock -x 9
    if [[ -e "$dir/identity" ]]; then
        test -s "$dir/identity/password" && test -s "$dir/identity/review.p12"
        exit
    fi
    staging=$(mktemp -d "$dir/.new.XXXXXX")
    trap 'rm -rf "$staging"' EXIT
    openssl rand -hex 32 > "$staging/password"
    keytool -genkeypair -storetype PKCS12 -alias review -dname 'CN=Folio Local Review' \
        -keyalg RSA -keysize 3072 -validity 3650 -keystore "$staging/review.p12" \
        -storepass:file "$staging/password"
    mv -T "$staging" "$dir/identity"
) 9>"$dir/lock"
