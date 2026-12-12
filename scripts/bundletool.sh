#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
jar=build/tools/bundletool-all-1.18.3.jar
if [[ ! -f "$jar" ]]; then
    mkdir -p build/tools
    curl --fail --location --silent --show-error --output "$jar" \
        https://github.com/google/bundletool/releases/download/1.18.3/bundletool-all-1.18.3.jar
fi
echo "a099cfa1543f55593bc2ed16a70a7c67fe54b1747bb7301f37fdfd6d91028e29  $jar" | sha256sum -c - >&2
exec java -jar "$jar" "$@"
