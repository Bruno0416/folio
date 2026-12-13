#!/usr/bin/env python3
"""Validates Folio string resources for every locale declared in locales_config.xml.

Checks: XML well-formedness, missing or extra keys against values-en, empty translations,
placeholder compatibility, required CLDR plural categories, unescaped apostrophes, and
hard-coded user-visible literals in Compose Text() calls. Exits non-zero on any error.
"""
import re
import sys
import xml.etree.ElementTree as ET
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
RES = ROOT / "app/src/main/res"
SRC = ROOT / "app/src/main/java"
ANDROID_NS = "{http://schemas.android.com/apk/res/android}"

# Minimal CLDR plural categories that must exist for each language (besides "other").
PLURALS = {
    "en": {"one"}, "es": {"one", "many"}, "pt": {"one", "many"}, "fr": {"one", "many"},
    "de": {"one"}, "it": {"one", "many"}, "nl": {"one"}, "pl": {"one", "few", "many"},
    "ru": {"one", "few", "many"}, "tr": {"one"}, "ar": {"zero", "one", "two", "few", "many"},
    "hi": {"one"}, "bn": {"one"}, "th": set(), "vi": set(), "id": set(), "ja": set(),
    "ko": set(), "zh": set(),
}
PLACEHOLDER = re.compile(r"%(?:\d+\$)?[-#+ 0,(]*\d*(?:\.\d+)?[sdfxXc%]")


# Android resolves these languages only through their legacy ISO 639 codes.
LEGACY_LANGUAGE_DIRS = {"id": "in", "he": "iw", "yi": "ji"}


def resource_dir(tag: str) -> Path:
    if tag in LEGACY_LANGUAGE_DIRS:
        return RES / f"values-{LEGACY_LANGUAGE_DIRS[tag]}"
    if tag == "es":
        return RES / "values"
    parts = tag.split("-")
    if len(parts) == 1:
        return RES / f"values-{tag}"
    if len(parts[1]) == 4:  # script subtag
        return RES / ("values-b+" + "+".join(parts))
    return RES / f"values-{parts[0]}-r{parts[1]}"


def load(directory: Path, errors: list) -> dict:
    entries = {}
    for file in sorted(directory.glob("*.xml")):
        if file.name in {"themes.xml"}:
            continue
        try:
            root = ET.parse(file).getroot()
        except ET.ParseError as exc:
            errors.append(f"{file}: XML error {exc}")
            continue
        for node in root:
            name = node.get("name")
            if node.get("translatable") == "false" or name is None:
                continue
            if node.tag == "string":
                entries[name] = ("string", "".join(node.itertext()), file.name)
            elif node.tag == "plurals":
                items = {i.get("quantity"): "".join(i.itertext()) for i in node.findall("item")}
                entries[name] = ("plurals", items, file.name)
            elif node.tag == "string-array":
                entries[name] = ("array", ["".join(i.itertext()) for i in node.findall("item")], file.name)
    return entries


def placeholders(text: str) -> list:
    return sorted(p for p in PLACEHOLDER.findall(text) if p != "%%")


def raw_apostrophes(directory: Path, errors: list) -> None:
    for file in directory.glob("*.xml"):
        for number, line in enumerate(file.read_text(encoding="utf-8").splitlines(), 1):
            body = re.sub(r"<[^>]+>", "", line)
            if re.search(r"(?<!\\)'", body) and not body.strip().startswith('"'):
                errors.append(f"{file.relative_to(ROOT)}:{number}: unescaped apostrophe")


def main() -> int:
    errors: list = []
    config = ET.parse(RES / "xml/locales_config.xml").getroot()
    tags = [t for n in config.findall("locale") if (t := n.get(f"{ANDROID_NS}name"))]
    reference = load(RES / "values-en", errors)
    for tag in tags:
        directory = resource_dir(tag)
        if not directory.is_dir():
            errors.append(f"{tag}: missing resource directory {directory.name}")
            continue
        raw_apostrophes(directory, errors)
        entries = load(directory, errors)
        language = tag.split("-")[0]
        for name, (kind, value, file) in reference.items():
            if name not in entries:
                errors.append(f"{tag}: missing {kind} {name} ({file})")
                continue
            other_kind, other, _ = entries[name]
            if other_kind != kind:
                errors.append(f"{tag}: {name} is {other_kind}, expected {kind}")
                continue
            if kind == "string":
                if not other.strip():
                    errors.append(f"{tag}: empty {name}")
                if placeholders(value) != placeholders(other):
                    errors.append(f"{tag}: placeholders differ in {name}: {placeholders(value)} vs {placeholders(other)}")
            elif kind == "plurals":
                required = PLURALS.get(language, set()) | {"other"}
                missing = required - set(other)
                if missing:
                    errors.append(f"{tag}: plurals {name} missing {sorted(missing)}")
                expected = placeholders(value.get("other", ""))
                for quantity, text in other.items():
                    if not text.strip():
                        errors.append(f"{tag}: empty plural {name}/{quantity}")
                    found = placeholders(text)
                    if quantity == "other" and found != expected:
                        errors.append(f"{tag}: placeholders differ in {name}/other")
                    if not set(found) <= set(expected):
                        errors.append(f"{tag}: unexpected placeholder in {name}/{quantity}")
            elif kind == "array" and len(value) != len(other):
                errors.append(f"{tag}: array {name} has {len(other)} items, expected {len(value)}")
        for name in entries.keys() - reference.keys():
            errors.append(f"{tag}: extra key {name} not present in values-en")
    literal = re.compile(r'\bText\(\s*(?:text\s*=\s*)?"[^"]*[A-Za-zÀ-ÿ]{2,}[^"]*"')
    for file in SRC.rglob("*.kt"):
        for number, line in enumerate(file.read_text(encoding="utf-8").splitlines(), 1):
            if literal.search(line):
                errors.append(f"{file.relative_to(ROOT)}:{number}: hard-coded Text literal")
    for error in errors:
        print(error)
    print(f"{len(tags)} locales, {len(reference)} keys, {len(errors)} errors")
    return 1 if errors else 0


if __name__ == "__main__":
    sys.exit(main())
