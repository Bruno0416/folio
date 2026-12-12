#!/usr/bin/env bash
# Only the named lab AVD is authorized for these measurements.
set -euo pipefail
cd "$(git rev-parse --show-toplevel)"
adb=("${ANDROID_HOME:?}/platform-tools/adb" -s emulator-5698)
[[ "$("${adb[@]}" emu avd name | tr -d '\r' | head -1)" == folio-install-rc21-api33 ]]
out=build/rc21/visual
apk="$out/project/build/outputs/apk/release/FolioVisualBenchmark-release.apk"
helper=build/qa/rc2/probe/helper.apk
[[ -f "$helper" ]] || scripts/benchmarks/device-input/build.sh
"${adb[@]}" install -r "$apk"
"${adb[@]}" install -r "$helper"
sha256sum "$apk" "$helper" > "$out/apks.sha256"
"${adb[@]}" shell input keyevent KEYCODE_WAKEUP
"${adb[@]}" shell wm dismiss-keyguard
for size in ${SIZES:-20000 100000}; do
    for round in ${ROUNDS:-1 2}; do
        modes="kotlin mirror"
        [[ $round == 1 ]] || modes="mirror kotlin"
        for mode in $modes; do
            id="$size-$round-$mode"
            session="$id-$(date +%s%N)"
            "${adb[@]}" shell am force-stop dev.folio.qa.visual
            "${adb[@]}" shell am start -W -n dev.folio.qa.visual/.ProbeActivity \
                --es mode "$mode" --ei size "$size" --es run "$session" > "$out/$id-start.txt"
            sleep 2
            "${adb[@]}" shell am instrument -w -e samples "${SAMPLES:-20}" -e warmup 5 \
                dev.folio.qa.input/.VisibleInkProbe > "$out/$id-ink.txt"
            "${adb[@]}" shell input keyevent KEYCODE_HOME
            sleep 0.5
            count=$((${SAMPLES:-20}+5))
            "${adb[@]}" logcat -d -s FolioVisualReceipt:I | grep -F "verified run=$session size=$size mode=$mode edits=$count" | tail -1 > "$out/$id-receipt.txt"
            grep -Ec '^[0-9]+,[a-f],[0-9]+,[0-9]+,[0-9]+' "$out/$id-ink.txt" | grep -Fx "$count"
        done
    done
done
