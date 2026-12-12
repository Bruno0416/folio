"""Summarize verified paired field runs and preserve missed visual observations."""
import argparse
import csv
import math
import re
import statistics
from pathlib import Path

parser = argparse.ArgumentParser()
parser.add_argument("directory", type=Path)
args = parser.parse_args()
print("size\tmode\trounds\tattempted\tobserved\tp50_ms\tp95_ms\tmax_ms\tround_medians_ms")
for size in (20000, 100000, 500000):
    for mode in ("kotlin", "mirror"):
        pool = []
        medians = []
        attempted = 0
        for path in sorted(args.directory.glob(f"{size}-*-{mode}-ink.txt")):
            receipt = path.with_name(path.name.replace("-ink.", "-receipt."))
            if not receipt.is_file():
                raise SystemExit(f"Missing source and selection receipt for {path}")
            lines = [line.strip() for line in path.read_text().splitlines() if re.match(r"^\d+,[a-f],\d+", line)]
            if not lines or f"edits={len(lines)}" not in receipt.read_text():
                raise SystemExit(f"Invalid integrity receipt for {path}")
            samples = list(csv.reader(lines))[5:]
            observed = [int(row[2]) for row in samples if int(row[3]) >= 10]
            medians.append(statistics.median(observed) if observed else None)
            attempted += len(samples)
            pool.extend(observed)
        if pool:
            pool.sort()
            print(size, mode, len(medians), attempted, len(pool), statistics.median(pool),
                  pool[math.ceil(len(pool) * .95) - 1], max(pool), medians, sep="\t")
