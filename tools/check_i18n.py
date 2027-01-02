#!/usr/bin/env python3
"""Check Android string resources for missing translations, broken placeholders
and dangling R.string / R.plurals references. No third-party packages needed.

Usage: python3 tools/check_i18n.py [repo-root]
Exit code 0 when every check passes, 1 otherwise.
"""
import re
import sys
import xml.etree.ElementTree as ET
from pathlib import Path

ROOT = Path(sys.argv[1]).resolve() if len(sys.argv) > 1 else Path(__file__).resolve().parents[1]
DEFAULT = ROOT / "app/src/main/res/values/strings.xml"
ZH = ROOT / "app/src/main/res/values-zh-rCN/strings.xml"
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


def check_pair(english, chinese):
    missing = sorted(set(english) - set(chinese))
    extra = sorted(set(chinese) - set(english))
    for name in missing:
        errors.append(f"zh-CN is missing {name}")
    for name in extra:
        warnings.append(f"zh-CN has extra resource {name}")
    if len(missing) > 60:
        return
    for name, (kind, value) in english.items():
        other = chinese.get(name)
        if other is None:
            continue
        if kind != other[0]:
            errors.append(f"{name}: resource kind differs ({kind} vs {other[0]})")
            continue
        if kind == "plurals":
            if "other" not in other[1]:
                errors.append(f"{name}: zh-CN plural missing 'other'")
            for quantity, text in value.items():
                if quantity in other[1] and placeholders_for(text) != placeholders_for(other[1][quantity]):
                    errors.append(f"{name}[{quantity}]: placeholder mismatch")
        else:
            if not value.strip():
                errors.append(f"{name}: English value is empty")
            if not other[1].strip():
                errors.append(f"{name}: zh-CN value is empty")
            if placeholders_for(value) != placeholders_for(other[1]):
                errors.append(
                    f"{name}: placeholder mismatch {sorted(placeholders_for(value))} "
                    f"vs {sorted(placeholders_for(other[1]))}"
                )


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


def known_plural(english, name):
    entry = english.get(name)
    return entry is not None and entry[0] == "plurals"


def check_plurals_usage(names, english):
    for name in names:
        entry = english.get(name)
        if entry is None:
            continue
        if entry[0] == "plurals" and "one" not in entry[1]:
            warnings.append(f"{name}: English plural lacks 'one' (locale-specific strings may do this)")


def main():
    english = parse(DEFAULT)
    chinese = parse(ZH)
    if not english or not chinese:
        for line in errors:
            print("ERROR:", line)
        return 1
    check_pair(english, chinese)
    seen = check_references(set(english) | set(chinese))
    check_plurals_usage([n for k, n in seen if known_plural(english, n)], english)

    # zh-TW is reserved. It must not ship half-built resources.
    zh_tw = ROOT / "app/src/main/res/values-zh-rTW/strings.xml"
    if zh_tw.exists():
        warnings.append("values-zh-rTW/strings.xml exists; enable it in locales_config.xml after review")

    for line in warnings:
        print("WARN:", line)
    for line in errors:
        print("ERROR:", line)
    def counts(items):
        strings = sum(1 for kind, _ in items.values() if kind == "string")
        plurals = sum(1 for kind, _ in items.values() if kind == "plurals")
        return f"{strings} strings + {plurals} plurals"

    print(f"resources: en {counts(english)} / zh-CN {counts(chinese)}; "
          f"references: {len(seen)}; errors: {len(errors)}; warnings: {len(warnings)}")
    return 1 if errors else 0


if __name__ == "__main__":
    sys.exit(main())
