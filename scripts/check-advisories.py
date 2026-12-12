#!/usr/bin/env python3
"""Check public Maven coordinates from checkDependencyPolicy against the OSV database."""
import json
import sys
from pathlib import Path
from urllib.request import Request, urlopen

report = Path("app/build/reports/dependency-policy/modules.txt")
queries = []
for line in report.read_text().splitlines():
    group, name, version = line.split(":")
    queries.append({"package": {"ecosystem": "Maven", "name": f"{group}:{name}"}, "version": version})
hits = {}
for offset in range(0, len(queries), 100):
    batch = queries[offset:offset + 100]
    request = Request("https://api.osv.dev/v1/querybatch", json.dumps({"queries": batch}).encode(),
                      headers={"Content-Type": "application/json"})
    with urlopen(request, timeout=45) as response:
        results = json.load(response)["results"]
    for query, result in zip(batch, results, strict=True):
        if "vulns" in result:
            key = f'{query["package"]["name"]}:{query["version"]}'
            hits[key] = [item["id"] for item in result["vulns"]]
report.with_name("osv.json").write_text(json.dumps(hits, indent=2) + "\n")
print(f"Checked {len(queries)} Maven coordinates. {len(hits)} returned advisories.")
if hits:
    sys.exit(json.dumps(hits, indent=2))
