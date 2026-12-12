#!/usr/bin/env bash
# Size a distributable private-SQLite approach separately from the matched backend.
set -euo pipefail
cd "$(git rev-parse --show-toplevel)"
out="$PWD/build/rc21/storage"
ndk="${ANDROID_HOME:-$HOME/Android/Sdk}/ndk/28.2.13676358/toolchains/llvm/prebuilt/linux-x86_64/bin"
for target in x86_64-linux-android aarch64-linux-android; do
    norm=${target//-/_}
    env "CC_$norm=$ndk/${target}26-clang" "AR_$norm=$ndk/llvm-ar" \
      "CARGO_TARGET_${norm^^}_LINKER=$ndk/${target}26-clang" \
      "CARGO_TARGET_${norm^^}_RUSTFLAGS=-C link-arg=-Wl,-z,max-page-size=16384" \
      CARGO_TARGET_DIR="$out/size-target" CARGO_BUILD_JOBS=2 cargo build --locked --offline \
      --manifest-path experiments/storage/Cargo.toml --features bundled-engine --target "$target" --release
done
