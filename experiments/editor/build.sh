#!/usr/bin/env bash
set -euo pipefail
root=$(git rev-parse --show-toplevel)
cd "$root"
out="$root/build/rc21/editor"
export CARGO_TARGET_DIR="$out/target"
crate=experiments/editor/Cargo.toml
mkdir -p "$out"
cargo test --release --offline --locked --manifest-path "$crate"
cargo build --release --offline --locked --manifest-path "$crate"
src=app/src/main/java/dev/folio/notes
kotlinc "$src/core/model/MarkdownModels.kt" "$src/core/contracts/MarkdownEngine.kt" \
    "$src/feature/editor/domain/DefaultMarkdownEngine.kt" experiments/editor/Bench.kt \
    -jvm-target 1.8 -include-runtime -d "$out/bench.jar"
if [[ -n ${ANDROID_NDK_ROOT:-} ]]; then
    ndk="$ANDROID_NDK_ROOT/toolchains/llvm/prebuilt/linux-x86_64/bin"
    export CARGO_TARGET_AARCH64_LINUX_ANDROID_LINKER="$ndk/aarch64-linux-android26-clang"
    export CARGO_TARGET_X86_64_LINUX_ANDROID_LINKER="$ndk/x86_64-linux-android26-clang"
    for target in aarch64-linux-android x86_64-linux-android; do
        RUSTFLAGS='-C link-arg=-Wl,-z,max-page-size=16384' cargo build --lib --release --offline --locked --target "$target" --manifest-path "$crate"
    done
fi
kotlinc -cp "$out/bench.jar" experiments/editor/Adapter.kt -jvm-target 1.8 -d "$out/adapter.jar"
