#!/usr/bin/env bash
# Compile the production engine into a standalone Android Runtime benchmark.
set -euo pipefail
cd "$(dirname "$0")/../.."
: "${ANDROID_HOME:?Set ANDROID_HOME to the SDK containing platform 37}"
out=build/benchmarks/android-editor
if [[ "${1:-}" == --build ]]; then
    src=app/src/main/java/dev/folio/notes
    mkdir -p "$out"
    platform="$ANDROID_HOME/platforms/android-37.0/android.jar"
    kotlinc "$src/core/model/MarkdownModels.kt" "$src/core/contracts/MarkdownEngine.kt" \
        "$src/feature/editor/domain/DefaultMarkdownEngine.kt" scripts/benchmarks/AndroidEditorBenchmark.kt \
        -cp "$platform" -jvm-target 1.8 -include-runtime -d "$out/engine.jar"
    "$ANDROID_HOME/build-tools/37.0.0/d8" --release --lib "$platform" --min-api 26 \
        --output "$out/engine.dex.zip" "$out/engine.jar"
    exit
fi
serial=${1:?Build with --build, then pass an isolated Folio emulator serial}
bridge=(adb -s "$serial")
[[ "$serial" == emulator-* ]]
avd=$("${bridge[@]}" emu avd name | tr -d '\r' | head -1)
[[ "$avd" == folio-* ]]
dir=$("${bridge[@]}" shell mktemp -d /data/local/tmp/folio-engine.XXXXXX | tr -d '\r')
[[ "$dir" =~ ^/data/local/tmp/folio-engine\.[[:alnum:]]+$ ]]
trap '"${bridge[@]}" shell rm -rf "$dir"' EXIT
"${bridge[@]}" push "$out/engine.dex.zip" "$dir/engine.zip" >&2
"${bridge[@]}" shell chmod 444 "$dir/engine.zip"
"${bridge[@]}" shell dalvikvm -Xmx256m -classpath "$dir/engine.zip" AndroidEditorBenchmarkKt
