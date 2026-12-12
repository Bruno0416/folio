#!/usr/bin/env bash
# Hash every user-model column without exporting the synthetic contents.
set -euo pipefail
cd "$(git rev-parse --show-toplevel)"
out=build/rc21/storage/final/content-sha256.tsv
a=(adb -P 5072 -s emulator-5702)
"${a[@]}" emu avd name | tr -d '\r' | grep -Fx folio-rc21-storage33
echo -e 'notes\tbackend\tsha256' > "$out"
for n in 1000 10000 50000 100000; do
    match=''
    for mode in room indexed rust; do
        if [[ "$mode" == rust ]]; then
            cmd=(sqlite3 -readonly "/data/local/tmp/folio-rc21-store/matched-$n.db")
        else
            cmd=(run-as dev.folio.notes sqlite3 -readonly "databases/rc21-matched-$mode-$n.db")
        fi
        # guest-side hashing avoids large ADB transfers. All three SELECTs share one sqlite process.
        digest=$("${a[@]}" shell "set -o pipefail; printf '.mode quote\nSELECT * FROM notes ORDER BY id;\nSELECT * FROM folders ORDER BY id;\nSELECT * FROM reminders ORDER BY noteId;\n' | ${cmd[*]} | sha256sum" | awk '{print $1}')
        [[ "$digest" =~ ^[[:xdigit:]]{64}$ && "$digest" != e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855 ]]
        [[ -z "$match" || "$match" == "$digest" ]]
        match=$digest
        echo -e "$n\t$mode\t$digest" >> "$out"
    done
done
