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
        if "/core/model/" in relative or "/core/contracts/" in relative or "/domain/" in relative:
            if re.match(r"import (android\.|androidx\.|dev\.folio\.notes\.(data|app|design)\.)", line):
                errors.append(f"{relative}:{number}: domain imports implementation")
if errors:
    sys.exit("\n".join(errors))
print(f"Checked formatting and package boundaries in {len(files)} files.")
