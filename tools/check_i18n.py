#!/usr/bin/env python3
"""Check Android string resources across every locale for missing translations,
broken placeholders, malformed XML and dangling R.string / R.plurals references.
No third-party packages needed.

Usage: python3 tools/check_i18n.py [repo-root]
Exit code 0 when every check passes, 1 otherwise.
"""
import re
import sys
import xml.etree.ElementTree as ET
from pathlib import Path

ROOT = Path(sys.argv[1]).resolve() if len(sys.argv) > 1 else Path(__file__).resolve().parents[1]
RES = ROOT / "app/src/main/res"
DEFAULT = RES / "values/strings.xml"
SRC = ROOT / "app/src/main/java"
PLACEHOLDER = re.compile(r"%(?:(\d+)\$)?([sd%])")
REF = re.compile(r"\bR\.(string|plurals)\.([A-Za-z0-9_]+)")

errors = []
warnings = []


def parse(path):
    try:
        root = ET.parse(path).getroot()
    except ET.ParseError as exc:
        errors.append(f"XML parse error in {path}: {exc}")
        return {}
    if root.tag != "resources":
        errors.append(f"{path}: root element is <{root.tag}>, expected <resources>")
    items = {}
    for node in root:
        name = node.get("name")
        if node.tag == "string":
            if name in items:
                errors.append(f"{path}: duplicate name {name}")
            items[name] = ("string", node.text or "")
        elif node.tag == "plurals":
            if name in items:
                errors.append(f"{path}: duplicate name {name}")
            quantities = {}
            for child in node:
                if child.tag != "item" or not child.get("quantity"):
                    errors.append(f"{path}: malformed plural item under {name}")
                    continue
                quantities[child.get("quantity")] = child.text or ""
            if "other" not in quantities:
                errors.append(f"{path}: plural {name} has no 'other' item")
            items[name] = ("plurals", quantities)
    return items


def placeholders_for(text):
    # %% is a literal percent, not a parameter placeholder.
    return {m.group(0) for m in PLACEHOLDER.finditer(text) if m.group(2) != "%"}


def check_locale(locale, english, other):
    missing = sorted(set(english) - set(other))
    extra = sorted(set(other) - set(english))
    for name in missing:
        errors.append(f"{locale}: missing {name}")
    for name in extra:
        warnings.append(f"{locale}: extra resource {name}")
    if len(missing) > 60:
        return 0, 0
    for name, (kind, value) in english.items():
        got = other.get(name)
        if got is None:
            continue
        if kind != got[0]:
            errors.append(f"{name}: resource kind differs in {locale} ({kind} vs {got[0]})")
            continue
        if kind == "plurals":
            if "other" not in got[1]:
                errors.append(f"{name}: {locale} plural missing 'other'")
            for quantity, text in value.items():
                if quantity in got[1] and placeholders_for(text) != placeholders_for(got[1][quantity]):
                    errors.append(f"{name}[{quantity}]: placeholder mismatch in {locale}")
        else:
            if not value.strip():
                errors.append(f"{name}: English value is empty")
            if not got[1].strip():
                errors.append(f"{name}: {locale} value is empty")
            if placeholders_for(value) != placeholders_for(got[1]):
                errors.append(
                    f"{name}: placeholder mismatch in {locale} "
                    f"{sorted(placeholders_for(value))} vs {sorted(placeholders_for(got[1]))}"
                )
    strings = sum(1 for kind, _ in other.values() if kind == "string")
    plurals = sum(1 for kind, _ in other.values() if kind == "plurals")
    return strings, plurals


def check_references(names):
    seen = set()
    for source in SRC.rglob("*.kt"):
        for lineno, line in enumerate(source.read_text(encoding="utf-8").splitlines(), 1):
            for kind, name in REF.findall(line):
                seen.add((kind, name))
                if kind == "string" and name not in names:
                    errors.append(f"{source.relative_to(ROOT)}:{lineno}: R.string.{name} does not exist")
                elif kind == "plurals" and name not in names:
                    errors.append(f"{source.relative_to(ROOT)}:{lineno}: R.plurals.{name} does not exist")
    return seen


def main():
    english = parse(DEFAULT)
    if not english:
        for line in errors:
            print("ERROR:", line)
        return 1
    locales = {}
    for path in sorted(RES.glob("values-*/strings.xml")):
        locales[path.parent.name] = parse(path)
    summary = [f"en {sum(1 for k,_ in english.values() if k=='string')} strings + "
               f"{sum(1 for k,_ in english.values() if k=='plurals')} plurals"]
    for folder, items in locales.items():
        if not items:
            continue
        s, p = check_locale(folder.removeprefix("values-"), english, items)
        summary.append(f"{folder.removeprefix('values-')} {s}+{p}")
    names = set(english) | {n for items in locales.values() for n in items}
    seen = check_references(names)
    for line in warnings:
        print("WARN:", line)
    for line in errors:
        print("ERROR:", line)
    print(f"locales: {len(locales) + 1} ({', '.join(['en'] + [l.removeprefix('values-') for l in locales])})")
    print(f"resources: {' / '.join(summary)}; references: {len(seen)}; errors: {len(errors)}; warnings: {len(warnings)}")
    return 1 if errors else 0


if __name__ == "__main__":
    sys.exit(main())
