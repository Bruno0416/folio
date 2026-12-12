#!/usr/bin/env python3
"""Describe local validation artifacts after signature and package verification."""
import hashlib
import json
import subprocess
import sys
from pathlib import Path
from zipfile import ZipFile


def digest(path):
    with path.open("rb") as stream:
        return hashlib.file_digest(stream, "sha256").hexdigest()


out, version, code, cert = sys.argv[1:]
directory = Path(out)
artifacts = {}
for filename in ["Folio.apk", "Folio.aab"]:
    path = directory / filename
    with ZipFile(path) as archive:
        abis = set()
        for entry in archive.namelist():
            parts = entry.split("/")
            if parts[0] == "base":
                parts = parts[1:]
            if len(parts) == 3 and parts[0] == "lib":
                abis.add(parts[1])
    artifacts[filename] = {"sha256": digest(path), "bytes": path.stat().st_size, "abis": sorted(abis)}

sources = sorted(Path(name.decode()) for name in subprocess.check_output(
    ["git", "ls-files", "-co", "--exclude-standard", "-z", "--", "app", "gradle", "*.kts", "scripts/setup-libraries.sh", "gradle.properties"]
).split(b"\0") if name)
source_hash = hashlib.sha256()
for path in sources:
    if path.is_file():
        source_hash.update(f"{digest(path)}  {path}\n".encode())
manifest = {"applicationId": "dev.folio.notes", "versionName": version, "versionCode": int(code),
            "buildType": "release", "debuggable": False, "signing": "local-validation",
            "certificateSha256": cert, "sourceCommit": (directory / "commit").read_text().strip(),
            "sourceInputSha256AtVerification": source_hash.hexdigest(), "artifacts": artifacts}
(directory / "manifest.json").write_text(json.dumps(manifest, indent=2) + "\n")
