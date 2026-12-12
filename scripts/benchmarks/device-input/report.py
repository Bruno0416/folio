#!/usr/bin/env python3
"""Summarize matched rounds including visual outliers, process memory and frame counts."""
import argparse
import json
import math
import re
import statistics
from pathlib import Path

parser = argparse.ArgumentParser()
parser.add_argument("directory", type=Path)
args = parser.parse_args()
print("| UTF-16 units | Observed / attempted | Median ms | P95 ms | P99 ms | Max ms | Median PSS MiB | Janky / frames | Median process CPU ticks / round |")
print("|---:|---:|---:|---:|---:|---:|---:|---:|---:|")
for size in sorted({int(p.name.split("-")[0]) for p in args.directory.glob("*-r*.json")}):
    observations = []
    memory = []
    ticks = []
    missing = frames = janky = 0
    for record in args.directory.glob(f"{size}-r*.json"):
        run = json.loads(record.read_text())
        observations.extend(run["observations"])
        missing += run["unobserved"]
        ticks.append(run["processCpuTicks"])
        prefix = record.with_suffix("")
        gfx = Path(str(prefix) + "-frames.txt").read_text()
        pss = Path(str(prefix) + "-meminfo-after.txt").read_text()
        janky += int(re.search(r"Janky frames: (\d+)", gfx)[1])
        frames += int(re.search(r"Total frames rendered: (\d+)", gfx)[1])
        memory.append(int(re.search(r"TOTAL:\s+(\d+)", pss)[1]) / 1024)
    if not observations:
        continue
    observations.sort()
    n = len(observations)
    p99 = observations[math.ceil(.99 * n) - 1] if n >= 100 else "—"
    values = [size, f"{n} / {n + missing}", statistics.median(observations),
              observations[math.ceil(.95 * n) - 1], p99, max(observations),
              f"{statistics.median(memory):.1f}", f"{janky} / {frames}", statistics.median(ticks)]
    print("| " + " | ".join(map(str, values)) + " |")
