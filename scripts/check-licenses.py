#!/usr/bin/env python3
"""Fail when a resolved runtime dependency group has no entry in third_party_licenses.json.

Usage:
  ./gradlew :app:dependencies --configuration releaseRuntimeClasspath > deps.txt
  python3 scripts/check-licenses.py deps.txt

The JSON schema is fixed (components and licenseTexts), so the mapping from Maven group to
component id lives here. Update both when a dependency group is added.
"""
import json
import pathlib
import re
import sys

ROOT = pathlib.Path(__file__).resolve().parent.parent
RAW = ROOT / "app/src/main/res/raw"
JSON_FILE = RAW / "third_party_licenses.json"

GROUP_TO_COMPONENT = {
    "androidx.activity": "androidx-activity",
    "androidx.annotation": "androidx-annotation",
    "androidx.appcompat": "androidx-appcompat",
    "androidx.arch.core": "androidx-arch-core",
    "androidx.autofill": "androidx-autofill",
    "androidx.biometric": "androidx-biometric",
    "androidx.collection": "androidx-collection",
    "androidx.compose": "androidx-compose",
    "androidx.compose.animation": "androidx-compose",
    "androidx.compose.foundation": "androidx-compose",
    "androidx.compose.material": "androidx-compose",
    "androidx.compose.material3": "androidx-compose-material3",
    "androidx.compose.runtime": "androidx-compose",
    "androidx.compose.ui": "androidx-compose",
    "androidx.concurrent": "androidx-concurrent",
    "androidx.core": "androidx-core",
    "androidx.cursoradapter": "androidx-view-support",
    "androidx.customview": "androidx-view-support",
    "androidx.datastore": "androidx-datastore",
    "androidx.drawerlayout": "androidx-view-support",
    "androidx.emoji2": "androidx-emoji2",
    "androidx.fragment": "androidx-fragment",
    "androidx.graphics": "androidx-graphics",
    "androidx.interpolator": "androidx-view-support",
    "androidx.lifecycle": "androidx-lifecycle",
    "androidx.loader": "androidx-view-support",
    "androidx.navigation": "androidx-navigation",
    "androidx.navigationevent": "androidx-navigation",
    "androidx.profileinstaller": "androidx-profileinstaller",
    "androidx.room": "androidx-room",
    "androidx.savedstate": "androidx-savedstate",
    "androidx.sqlite": "androidx-sqlite",
    "androidx.startup": "androidx-startup",
    "androidx.tracing": "androidx-tracing",
    "androidx.vectordrawable": "androidx-view-support",
    "androidx.versionedparcelable": "androidx-view-support",
    "androidx.viewpager": "androidx-view-support",
    "androidx.window": "androidx-window",
    "com.google.guava": "guava-listenablefuture",
    "com.squareup.okio": "okio",
    "org.jetbrains": "jetbrains-annotations",
    "org.jetbrains.kotlin": "kotlin",
    "org.jetbrains.kotlinx": "kotlinx-coroutines",
    "org.jspecify": "jspecify",
    # Folio's companion composite builds (Apache-2.0). Each artifact is mapped below; the Fluent
    # icon geometry carried by fluent-icons-compose keeps its MIT entry, fluent-ui-system-icons.
    "io.github.bruno0416": "fluent-icons-compose",
}
# Artifacts inside an already mapped group that carry a different license.
ARTIFACT_EXTRA = {
    ("androidx.datastore", "datastore-preferences-external-protobuf"): "protobuf-javalite",
    ("org.jetbrains.kotlinx", "kotlinx-serialization"): "kotlinx-serialization",
    ("io.github.bruno0416", "fluent-icons"): "fluent-icons-compose",
    ("io.github.bruno0416", "motion"): "expressive-motion-compose",
}
# Components listed for content embedded in another component rather than for a Maven group.
EMBEDDED = {"fluent-ui-system-icons"}
COORD = re.compile(r"([\w.\-]+):([\w.\-]+)(?::([\w.\-\[\]]+))?")


def main() -> int:
    if len(sys.argv) != 2:
        print(__doc__)
        return 2
    data = json.loads(JSON_FILE.read_text(encoding="utf-8"))
    ids = {c["id"] for c in data["components"]}
    errors = []
    for c in data["components"]:
        for field in ("id", "name", "version", "author", "spdx", "licenseName", "copyright", "url", "licenseText"):
            if not c.get(field):
                errors.append(f"component {c.get('id')}: empty {field}")
        if c.get("licenseText") not in data["licenseTexts"]:
            errors.append(f"component {c.get('id')}: unknown licenseText {c.get('licenseText')}")
    for key, name in data["licenseTexts"].items():
        if not re.fullmatch(r"[a-z0-9_]+", name):
            errors.append(f"license text {key}: invalid raw resource name {name}")
        if not (RAW / f"{name}.txt").is_file():
            errors.append(f"license text {key}: missing res/raw/{name}.txt")
    for target in set(GROUP_TO_COMPONENT.values()) | set(ARTIFACT_EXTRA.values()) | EMBEDDED:
        if target not in ids:
            errors.append(f"mapping targets component {target}, absent from JSON")
    for component in data["components"]:
        if component.get("id") in ("fluent-icons-compose", "expressive-motion-compose") and component.get("spdx") != "Apache-2.0":
            errors.append(f"component {component.get('id')}: expected Apache-2.0")

    unknown = set()
    seen = set()
    for line in pathlib.Path(sys.argv[1]).read_text(encoding="utf-8").splitlines():
        if "---" not in line:
            continue
        match = COORD.search(line.split("---", 1)[1].strip())
        if not match:
            continue
        group, artifact = match.group(1), match.group(2)
        seen.add((group, artifact))
        extra = ARTIFACT_EXTRA.get((group, artifact))
        if extra is None and group not in GROUP_TO_COMPONENT:
            unknown.add(f"{group}:{artifact}")
    for coordinate in sorted(unknown):
        errors.append(f"dependency without license entry: {coordinate}")
    if errors:
        print("License check failed:")
        for error in errors:
            print(f"  - {error}")
        return 1
    print(f"License check passed: {len(seen)} artifacts, {len(ids)} components.")
    return 0


if __name__ == "__main__":
    sys.exit(main())
