#!/usr/bin/env bash
# Supply approved certificate and digests independently of the downloaded bytes.
set -euo pipefail
cd "$(dirname "$0")/.."
dir=${1:?Directory containing Folio.apk and Folio.aab}
version=${2:?Expected release version name}
code=${3:?Expected version code}
apk_cert=${4:?Expected APK certificate fingerprint}
upload_cert=${5:?Expected AAB upload certificate fingerprint}
apk_sha=${6:?Approved APK digest}
bundle_sha=${7:?Approved AAB digest}
scripts/verify-apk.sh "$dir/Folio.apk" "$version" "$code" "$apk_cert" "$apk_sha" false
scripts/verify-aab.sh "$dir/Folio.aab" "$version" "$code" "$upload_cert" "$bundle_sha"
