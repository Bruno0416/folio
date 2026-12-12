#!/usr/bin/env bash
# Use only the new isolated AVD named below, with an explicit private ADB port.
set -euo pipefail
cd "$(git rev-parse --show-toplevel)"
out="$PWD/build/rc21/storage"
results="$out/final"
mkdir -p "$results"
serial=emulator-5702
device=(adb -P 5072 -s "$serial")
"${device[@]}" emu avd name | tr -d '\r' | grep -Fx folio-rc21-storage33
base=/data/local/tmp/folio-rc21-store
"${device[@]}" shell mkdir -p "$base"
"${device[@]}" push "$out/target/x86_64-linux-android/release/folio-storage-bench" "$base/bench"
"${device[@]}" push "$out/plan" "$base/"
"${device[@]}" shell chmod 700 "$base/bench"
"${device[@]}" shell getprop ro.build.fingerprint >"$out/fingerprint.txt"
"${device[@]}" shell getconf CLK_TCK >"$out/clock-ticks.txt"
for size in 1000 10000 50000 100000; do
    # Alternate first reader to reduce persistent ordering bias.
    modes=(room rust indexed)
    if [[ "$size" == 10000 || "$size" == 100000 ]]; then modes=(rust indexed room); fi
    for mode in "${modes[@]}"; do
        dest="$results/$mode-$size.tsv"
        if [[ -f "$dest" ]] && grep -q '^CHECK[[:space:]]ok' "$dest"; then continue; fi
        echo "Measuring $mode ($size)"
        if [[ "$mode" == rust ]]; then
            "${device[@]}" shell "cd '$base' && ./bench plan matched-$size.db $size" > "$dest"
        else
            "${device[@]}" shell am instrument -w -e mode "$mode" -e size "$size" dev.folio.qa.storage/.StorageRunner >"$results/$mode-$size.instrument.txt"
            grep -Fq 'Storage experiment complete' "$results/$mode-$size.instrument.txt" || { cat "$results/$mode-$size.instrument.txt"; exit 1; }
            "${device[@]}" exec-out run-as dev.folio.notes cat "files/rc21-matched-$mode-$size.db.tsv" >"$dest"
        fi
        grep '^CHECK' "$dest"
    done
done
