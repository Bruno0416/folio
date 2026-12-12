#!/usr/bin/env python3
"""Exercise APK replacement with synthetic rows and an actual DataStore preference."""
import argparse
import hashlib
import json
import subprocess
import time
from pathlib import Path

parser = argparse.ArgumentParser()
parser.add_argument("--serial", required=True)
parser.add_argument("--avd", required=True, choices=["folio-rc2-mvp", "folio-rc2-rc1"])
parser.add_argument("--before", type=Path, required=True)
parser.add_argument("--after", type=Path, required=True)
parser.add_argument("--out", type=Path, required=True)
parser.add_argument("--rc1-state-test", type=Path, help="Optional regression probe on the blank RC1 installation")
parser.add_argument("--resume-seed", action="store_true", help="Resume a source installation interrupted before inserting fixture rows")
args = parser.parse_args()
package = "dev.folio.notes"
db = f"/data/data/{package}/databases/folio_notes.db"
prefs = f"/data/data/{package}/files/datastore/folio_appearance_settings.preferences_pb"

def adb(*parts, data=None):
    return subprocess.check_output(["adb", "-s", args.serial, *parts], input=data, timeout=180)

def shell(*parts):
    return adb("shell", *parts).decode().strip()

def sql(statement):
    return adb("shell", "-T", "su", "0", "sqlite3", db, data=(statement + "\n").encode()).decode().strip()

def open_app():
    shell("am", "start", "-W", "-n", f"{package}/.app.MainActivity")
    for _ in range(100):
        if shell("su", "0", "ls", db) == db:
            break
        time.sleep(0.2)
    time.sleep(2)

def layout_pref():
    import xml.etree.ElementTree as ET
    import re
    shell("uiautomator", "dump", "/data/local/tmp/folio-upgrade.xml")
    tree = ET.fromstring(adb("exec-out", "cat", "/data/local/tmp/folio-upgrade.xml"))
    for node in tree.iter("node"):
        if "Vista en lista" in (node.get("text"), node.get("content-desc")):
            x, y, right, bottom = map(int, re.findall(r"\d+", node.get("bounds")))
            shell("input", "tap", str((x + right) // 2), str((y + bottom) // 2))
            time.sleep(.7)
            return
    raise RuntimeError("Layout control unavailable in source application")

if args.avd not in adb("emu", "avd", "name").decode().splitlines():
    raise RuntimeError("Unexpected emulator")
installed = bool(shell("pm", "list", "packages", package))
if installed and not args.resume_seed:
    raise RuntimeError("A blank disposable test AVD is required")
args.out.parent.mkdir(parents=True, exist_ok=True)
if not installed:
    adb("install", str(args.before))
else:
    installed_path = shell("pm", "path", package).removeprefix("package:")
    assert hashlib.sha256(adb("exec-out", "cat", installed_path)).digest() == hashlib.sha256(args.before.read_bytes()).digest()
if args.rc1_state_test:
    if installed or not args.avd.endswith("rc1"):
        raise RuntimeError("The comparison probe requires a fresh RC1 app")
    adb("install", "-r", str(args.rc1_state_test))
    test_name = "dev.folio.notes.app.FolioEndToEndIntegrationTest#largeDocumentRecreationKeepsSourceAndCursorWithoutBundlingTheDocument"
    result = shell("am", "instrument", "-w", "-r", "-e", "class", test_name,
                   "dev.folio.notes.test/androidx.test.runner.AndroidJUnitRunner")
    args.out.with_suffix(".rc1-bundle.txt").write_text(result)
    shell("am", "force-stop", package)
open_app()
layout_pref()
shell("am", "force-stop", package)
version = int(sql("pragma user_version;"))
if version != (1 if args.avd.endswith("mvp") else 2):
    raise RuntimeError("Unexpected baseline schema")
folder = "('f','Árbol','árbol',1)" if version == 1 else "('f','Árbol','árbol','arbol',1)"
reminder = "'active',4102444800000,'UTC',8,'PENDING','SCHEDULED'"
if version == 2:
    reminder += ",15,'PENDING'"
sql(f"""BEGIN;
INSERT INTO folders VALUES {folder};
INSERT INTO notes VALUES ('active','Té','- [x] Té','Té','te','f',1,2,1,1,0,0,NULL,0,1,1);
INSERT INTO notes VALUES ('archive','Archivada','B','B','b','f',3,4,0,0,1,0,NULL,0,0,0);
INSERT INTO notes VALUES ('trash','Papelera','C','C','c','f',5,6,0,0,0,1,7,1,0,0);
INSERT INTO reminders VALUES ({reminder});
COMMIT;
""")
queries = {
    "notes": "SELECT * FROM notes ORDER BY id;",
    "folders": "SELECT id,name,normalizedKey,createdAtEpochMillis FROM folders ORDER BY id;",
    "reminders": "SELECT noteId,triggerAtEpochMillis,createdZoneId,scheduleVersion,deliveryState,scheduleState FROM reminders ORDER BY noteId;",
}
before = {name: sql(stmt) for name, stmt in queries.items()}
pref_bytes = adb("exec-out", "su", "0", "cat", prefs)
if not pref_bytes or b"LIST" not in pref_bytes:
    raise RuntimeError("Could not confirm non-default list preference")
adb("install", "-r", str(args.after))
open_app()
assert int(sql("pragma user_version;")) == 2
for name, statement in queries.items():
    assert sql(statement) == before[name], name
assert sql("select searchName from folders where id='f';") == "arbol"
assert sql("select ifnull(earlyMinutes,'null'), ifnull(earlyDeliveryState,'null') from reminders;") == ("null|null" if version == 1 else "15|PENDING")
assert adb("exec-out", "su", "0", "cat", prefs) == pref_bytes
assert sql("pragma quick_check;") == "ok"
args.out.write_text(json.dumps(dict(schemaBefore=version, schemaAfter=2, tables=before,
    dataStoreSHA256=hashlib.sha256(pref_bytes).hexdigest(),
    sourceAPK=hashlib.sha256(args.before.read_bytes()).hexdigest(),
    upgradedAPK=hashlib.sha256(args.after.read_bytes()).hexdigest()), indent=2) + "\n")
