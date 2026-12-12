#!/usr/bin/env python3
"""Reject workflow changes that bypass the repository's runner suspension."""
import re
from pathlib import Path

import yaml

root = Path(__file__).resolve().parents[1]
for path in sorted((root / ".github/workflows").glob("*.yml")):
    data = yaml.load(path.read_text(), Loader=yaml.BaseLoader)
    for event in data["on"]:
        if event in {"workflow_dispatch", "pull_request_target"}:
            raise SystemExit(f"{path.name}: unsupported trigger {event}")
    for name, job in data["jobs"].items():
        gate = "${{ vars.CI_ENABLED == 'true' }}"
        if path.name == "release.yml" and name == "sign":
            gate = "${{ vars.CI_ENABLED == 'true' && vars.RELEASE_SIGNING_ENABLED == 'true' }}"
        if job.get("if") != gate:
            raise SystemExit(f"{path.name}: missing suspension gate on {name}")
        for step in job.get("steps", []):
            action = step.get("uses")
            if action and not re.fullmatch(r"[\w.-]+/[\w./-]+@[a-f0-9]{40}", action):
                raise SystemExit(f"{path.name}: unpinned action {action}")
    print(f"{path.name}: runner gates and action pins verified")
