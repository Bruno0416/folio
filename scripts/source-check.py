#!/usr/bin/env python3
"""Check Folio-owned source formatting and enforce domain dependency boundaries."""
import re
import sys
from pathlib import Path

root = Path(__file__).resolve().parents[1]
files = sorted((root / "app/src").rglob("*.kt"))
files += sorted(root.glob("*.kts")) + sorted((root / "app").glob("*.kts"))
files += sorted((root / ".github/workflows").glob("*.yml"))
errors = []
for path in files:
    source = path.read_text()
    relative = path.relative_to(root).as_posix()
    if not source.endswith("\n"):
        errors.append(f"{relative}: missing final newline")
    for number, line in enumerate(source.splitlines(), 1):
        if line.endswith((" ", "\t")) or line.startswith("\t"):
            errors.append(f"{relative}:{number}: use spaces and remove trailing whitespace")
        if "/src/main/" not in relative or not line.startswith("import "):
            continue
        domain = any(part in relative for part in ("/core/model/", "/core/contracts/", "/domain/"))
        if domain and re.match(r"import (android\.|androidx\.|dev\.folio\.notes\.(?!core\.|feature\.\w+\.domain\.))", line):
            errors.append(f"{relative}:{number}: domain imports implementation")
        feature = re.search(r"/feature/(\w+)/", relative)
        dependency = re.match(r"import dev\.folio\.notes\.feature\.(\w+)\.data\.", line)
        if feature and dependency and feature[1] != dependency[1]:
            errors.append(f"{relative}:{number}: feature imports another feature's data adapter")
        if feature and "/data/" not in relative and line.startswith("import dev.folio.notes.data.db."):
            errors.append(f"{relative}:{number}: presentation imports persistence")
if errors:
    sys.exit("\n".join(errors))
print(f"Checked formatting and package boundaries in {len(files)} files.")
