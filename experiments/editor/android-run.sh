#!/usr/bin/env bash
# Execute the editor probe only on the isolated API 33 laboratory AVD.
set -euo pipefail
cd "$(git rev-parse --show-toplevel)"
: "${ANDROID_HOME:?Set ANDROID_HOME to the Android SDK}"
out=build/rc21/editor
adb=("$ANDROID_HOME/platform-tools/adb" -s emulator-5698)
name=$("${adb[@]}" emu avd name | tr -d '\r' | head -1)
[[ $name == folio-install-rc21-api33 ]]
"$ANDROID_HOME/build-tools/37.0.0/d8" --release --min-api 26 \
    --lib "$ANDROID_HOME/platforms/android-37.0/android.jar" --output "$out/editor-device.zip" \
    "$out/bench.jar" "$out/adapter.jar"
dir=$("${adb[@]}" shell mktemp -d /data/local/tmp/folio-rc21.XXXXXX | tr -d '\r')
[[ $dir =~ ^/data/local/tmp/folio-rc21\.[[:alnum:]]+$ ]]
"${adb[@]}" push "$out/editor-device.zip" "$dir/editor.zip"
"${adb[@]}" push "$out/target/x86_64-linux-android/release/libfolio_editor_probe.so" "$dir/editor.so"
"${adb[@]}" shell chmod 444 "$dir/editor.zip"
"${adb[@]}" shell chmod 555 "$dir/editor.so"
"${adb[@]}" shell getprop ro.build.fingerprint > "$out/device-fingerprint.txt"
for mode in device kotlin delta mirror snapshot; do
    main=AdapterKt
    [[ $mode != device ]] || main=BenchKt
    "${adb[@]}" shell "FOLIO_PROBE_LIB=$dir/editor.so CLASSPATH=$dir/editor.zip app_process /system/bin $main $mode" \
        > "$out/android-$mode.tsv" 2> "$out/android-$mode.stderr"
    tail -1 "$out/android-$mode.tsv"
done
"${adb[@]}" shell rm "$dir/editor.zip" "$dir/editor.so"
"${adb[@]}" shell rmdir "$dir"
