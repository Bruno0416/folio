#!/usr/bin/env python3
"""Measure visible ink and verify durable source on an isolated API 26 Folio AVD."""
import argparse
import base64
import hashlib
import json
import math
import re
import statistics
import subprocess
import time
import xml.etree.ElementTree as ET
from pathlib import Path

parser = argparse.ArgumentParser()
parser.add_argument("--serial", required=True)
parser.add_argument("--avd", required=True)
parser.add_argument("--out", required=True, type=Path)
parser.add_argument("--sizes", default="1000,20000,100000,500000")
parser.add_argument("--rounds", default=5, type=int)
parser.add_argument("--samples", default=20, type=int)
parser.add_argument("--new-note-at", nargs=2, type=int, metavar=("X", "Y"),
                    help="Use a New note control verified in a 540 × 1200 reference screenshot")
units = {
    "plain": "A long plain paragraph with spaces. ",
    "short": "A short paragraph.\n\n",
    "long": "A longer sentence. " * 100 + "\n",
    "lists": "1. First item\n2. Second item\n",
    "tasks": "- [ ] Pending item\n- [x] Done\n",
    "headings": "# Morning\n## Afternoon\n### Evening\n",
    "unicode": "Café e\u0301 🌻 👨‍👩‍👧‍👦 العربية\n",
}
parser.add_argument("--shape", choices=["mixed", *units], default="mixed")
args = parser.parse_args()
args.out.mkdir(parents=True, exist_ok=True)
db = "/data/data/dev.folio.notes/databases/folio_notes.db"
package = "dev.folio.notes"


def adb(*parts):
    return subprocess.check_output(["adb", "-s", args.serial, *parts], timeout=300)


def shell(*parts):
    return adb("shell", *parts).decode().strip()


def tap(label):
    for _ in range(4):
        status = adb("shell", "uiautomator", "dump", "/data/local/tmp/folio-bench.xml")
        if b"dumped" not in status.lower():
            time.sleep(.25)
            continue
        root = ET.fromstring(adb("exec-out", "cat", "/data/local/tmp/folio-bench.xml"))
        for node in root.iter("node"):
            if label in (node.get("text"), node.get("content-desc")):
                x, y, right, bottom = map(int, re.findall(r"\d+", node.get("bounds")))
                shell("input", "tap", str((x + right) // 2), str((y + bottom) // 2))
                time.sleep(0.5)
                return
    raise RuntimeError(f"Could not find {label}")


def query(sql):
    return shell(f'su 0 sqlite3 {db} "{sql};"')


def verify_source(expected, row):
    deadline = time.monotonic() + 180
    while time.monotonic() < deadline:
        if query(f"select length(bodyMarkdown) from notes {row}") == str(len(expected)):
            actual = bytes.fromhex(query(f"select hex(bodyMarkdown) from notes {row}"))
            if actual == expected.encode():
                return hashlib.sha256(actual).hexdigest()
        time.sleep(0.15)
    raise RuntimeError(f"Source mismatch: expected {len(expected)} characters")


def percentile(values, q):
    return sorted(values)[math.ceil(len(values) * q) - 1]


def cpu_ticks():
    pid = shell("pidof", package)
    return sum(map(int, shell("cat", f"/proc/{pid}/stat").split()[13:15]))


if not args.avd.startswith("folio-") or args.avd not in adb("emu", "avd", "name").decode().splitlines():
    raise RuntimeError("Only the specified disposable Folio emulator is supported")
if shell("getprop", "ro.build.version.sdk") != "26":
    raise RuntimeError("The matched benchmark requires API 26")
paragraph = "## Weekend\nPlan the walking route and check the weather.\n- [ ] Pack a jacket.\n"
marker = "\n- [ ] Final stop marker\n"
for length in map(int, args.sizes.split(",")):
    samples = []
    source = (paragraph * (length // len(paragraph) + 1))[:length - len(marker)] + marker
    shape_args = []
    if args.shape != "mixed":
        unit = units[args.shape]
        count = len(unit.encode("utf-16-le")) // 2
        repeats, padding = divmod(length - len(marker), count)
        source = unit * repeats + " " * padding + marker
        shape_args = ["--es", "fixture64", base64.b64encode(unit.encode()).decode()]
    for number in range(1, args.rounds + 1):
        prefix = f"{length}-r{number}"
        record = args.out / f"{prefix}.json"
        if record.exists():
            samples.extend(json.loads(record.read_text())["observations"])
            continue
        shell("am", "force-stop", package)
        shell("am", "start", "-W", "-n", f"{package}/.app.MainActivity")
        shell("am", "start", "-W", "-n", "dev.folio.qa.input/.FixtureClipboard", "--ei", "length", str(length), *shape_args)
        time.sleep(0.7)
        previous = int(query("select ifnull(max(rowid),0) from notes"))
        row = f"where rowid > {previous} order by rowid desc limit 1"
        if args.new_note_at:
            if shell("wm", "size") != "Physical size: 540x1200":
                raise RuntimeError("The verified control coordinates require the reference display")
            shell("input", "tap", *map(str, args.new_note_at))
            time.sleep(0.6)
        else:
            tap("Nueva nota")
        before_paste = time.perf_counter()
        shell("input", "keyevent", "279")
        verify_source(source, row)
        paste_ms = round((time.perf_counter() - before_paste) * 1000)
        time.sleep(0.6)
        shell("dumpsys", "gfxinfo", package, "reset")
        start_ticks = cpu_ticks()
        mem = shell("dumpsys", "meminfo", package)
        (args.out / f"{prefix}-meminfo-before.txt").write_text(mem)
        warmup = 5
        output = shell("am", "instrument", "-w", "-e", "warmup", str(warmup), "-e", "samples",
                       str(args.samples), "dev.folio.qa.input/.VisibleInkProbe")
        end_ticks = cpu_ticks()
        (args.out / f"{prefix}-runner.txt").write_text(output)
        (args.out / f"{prefix}-frames.txt").write_text(shell("dumpsys", "gfxinfo", package, "framestats"))
        (args.out / f"{prefix}-meminfo-after.txt").write_text(shell("dumpsys", "meminfo", package))
        results = [tuple(line.split(",")) for line in output.splitlines() if re.fullmatch(r"\d+,[a-f],\d+,\d+,\d+", line)]
        if len(results) != warmup + args.samples:
            raise RuntimeError("Input probe failed")
        digest = verify_source(source + "".join(line[1] for line in results), row)
        valid = [int(t) for i, _, t, pixels, _ in results if int(i) >= warmup and int(pixels) >= 10]
        result = dict(length=length, shape=args.shape, round=number, warmup=warmup, observations=valid,
                      unobserved=args.samples - len(valid), persistedSHA256=digest, pasteToDurableMs=paste_ms,
                      processCpuTicks=end_ticks - start_ticks)
        record.write_text(json.dumps(result, indent=2) + "\n")
        samples.extend(valid)
        print(prefix, len(valid), "visible samples", "median", statistics.median(valid) if valid else None, flush=True)
    if samples:
        summary = dict(n=len(samples), median=statistics.median(samples), p95=percentile(samples, .95),
                       p99=percentile(samples, .99) if len(samples) >= 100 else None, maximum=max(samples))
        (args.out / f"{length}-summary.json").write_text(json.dumps(summary, indent=2) + "\n")
