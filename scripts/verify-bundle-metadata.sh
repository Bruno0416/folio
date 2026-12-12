#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
aab=$(realpath "${1:?AAB path}")
version=${2:?Expected version name}
code=${3:?Expected version code}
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
