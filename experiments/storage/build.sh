#!/usr/bin/env bash
# Build the isolated instrument and Rust shell benchmark using local SDK/Gradle artifacts.
set -euo pipefail
root=$(git rev-parse --show-toplevel)
cd "$root"
out="$root/build/rc21/storage"
src="$root/experiments/storage"
sdk=${ANDROID_HOME:-$HOME/Android/Sdk}
bt="$sdk/build-tools/37.0.0"
platform="$sdk/platforms/android-33/android.jar"
jdk=${JAVA_HOME:-/usr/lib/jvm/java-21-openjdk}
mkdir -p "$out"/{classes,dex}
python3 "$src/prepare.py" "$out/plan"
lib="$sdk/ndk/28.2.13676358/toolchains/llvm/prebuilt/linux-x86_64/bin"
CARGO_TARGET_DIR="$out/target" SQLITE3_LIB_DIR="$out" CARGO_TARGET_X86_64_LINUX_ANDROID_LINKER="$lib/x86_64-linux-android26-clang" cargo build --locked --offline --release --target x86_64-linux-android --manifest-path "$src/Cargo.toml"
cache="$HOME/.gradle/caches/modules-2/files-2.1"
for module in androidx.room/room-runtime-android/2.8.4 androidx.sqlite/sqlite-android/2.6.2; do
    archive=$(find "$cache/$module" -name '*.aar' -print -quit)
    if [[ -z "$archive" ]]; then echo "Missing $module dependency" >&2; exit 1; fi
    name=$(basename "$(dirname "$module")")
    unzip -p "$archive" classes.jar > "$out/$name.jar"
done
coroutines=$(find "$cache/org.jetbrains.kotlinx/kotlinx-coroutines-core-jvm/1.10.2" -name '*.jar' -print -quit)
app=app/build/intermediates/compile_app_classes_jar/debug/bundleDebugClassesToCompileJar/classes.jar
kotlinc "$src/StorageRunner.kt" -cp "$app:$platform:$out/room-runtime-android.jar:$out/sqlite-android.jar:$coroutines" -jvm-target 1.8 -d "$out/instrument.jar"
"$bt/d8" --min-api 26 --lib "$platform" --output "$out/dex" "$out/instrument.jar"
"$bt/aapt2" link -I "$platform" --manifest "$src/AndroidManifest.xml" -A "$out/plan" -o "$out/runner-unsigned.apk"
(cd "$out/dex" && zip -q "$out/runner-unsigned.apk" classes.dex)
"$bt/zipalign" -f 4 "$out/runner-unsigned.apk" "$out/runner-aligned.apk"
"$bt/apksigner" sign --ks "$HOME/.android/debug.keystore" --ks-pass pass:android --out "$out/storage-runner.apk" "$out/runner-aligned.apk"
