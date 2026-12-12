#!/usr/bin/env bash
set -euo pipefail
src=$(cd "$(dirname "$0")" && pwd)
out="$src/../../../build/qa/rc2/probe"
sdk=${ANDROID_HOME:?Set ANDROID_HOME}
bt="$sdk/build-tools/37.0.0"
platform="$sdk/platforms/android-36/android.jar"
[[ -f "$platform" ]] || platform="$sdk/platforms/android-35/android.jar"
mkdir -p "$out/classes" "$out/dex"
javac -source 8 -target 8 -classpath "$platform" -d "$out/classes" "$src"/*.java
"$bt/d8" --min-api 26 --lib "$platform" --output "$out/dex" "$out"/classes/dev/folio/qa/input/*.class
"$bt/aapt2" link -I "$platform" --manifest "$src/AndroidManifest.xml" -o "$out/raw.apk"
(cd "$out/dex" && zip -q ../raw.apk classes.dex)
"$bt/zipalign" -f 4 "$out/raw.apk" "$out/aligned.apk"
# This helper has no permissions or access to Folio. Its disposable key never signs Folio.
if [[ ! -e "$out/helper.jks" ]]; then
    keytool -genkeypair -alias helper -keystore "$out/helper.jks" -storepass android -keypass android \
        -dname 'CN=Disposable input benchmark' -keyalg RSA -validity 2
fi
"$bt/apksigner" sign --ks "$out/helper.jks" --ks-pass pass:android --out "$out/helper.apk" "$out/aligned.apk"
