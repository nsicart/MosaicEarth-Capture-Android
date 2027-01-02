#!/usr/bin/env python3
"""Generate the locale resources for MosaicEarth Capture.

Source of truth: app/src/main/res/values/strings.xml (English) and
viewer-web/i18n.js (en / zh-CN). New locales are filled through the public
Google Translate web endpoint and cached in a JSON file so reruns are cheap.

Usage:
  python3 tools/gen_translations.py [cache.json] [--viewer-only] [--resources-only]

After generation run tools/check_i18n.py and aapt2 compile to validate.
"""
import json
import re
import sys
import time
import urllib.parse
import urllib.request
import xml.etree.ElementTree as ET
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
RES = ROOT / "app/src/main/res"
VIEWER_I18N = ROOT / "viewer-web/i18n.js"

# (resource qualifier, BCP-47 tag for the viewer, folder name)
LOCALES = [
    ("zh-TW", "zh-TW", "values-zh-rTW"),
    ("ja", "ja", "values-ja"),
    ("ko", "ko", "values-ko"),
    ("es", "es", "values-es"),
    ("fr", "fr", "values-fr"),
    ("de", "de", "values-de"),
    ("pt-BR", "pt-BR", "values-pt-rBR"),
    ("ru", "ru", "values-ru"),
    ("ar", "ar", "values-ar"),
    ("hi", "hi", "values-hi"),
    ("id", "id", "values-id"),
    ("vi", "vi", "values-vi"),
    ("tr", "tr", "values-tr"),
    ("it", "it", "values-it"),
    ("th", "th", "values-th"),
    ("pl", "pl", "values-pl"),
]

# Strings that must stay identical in every language (brands, formats, native
# language names shown in the language menu).
KEEP = {
    "app_name", "brand", "brand_capture", "myearth", "wgs84",
    "language_en", "language_zh_cn", "language_zh_tw", "language_ja",
    "language_ko", "language_es", "language_fr", "language_de",
    "language_pt_br", "language_ru", "language_ar", "language_hi",
    "language_id", "language_vi", "language_tr", "language_it",
    "language_th", "language_pl",
}

NATIVE_NAMES = {
    "language_en": "English",
    "language_zh_cn": "简体中文",
    "language_zh_tw": "繁體中文",
    "language_ja": "日本語",
    "language_ko": "한국어",
    "language_es": "Español",
    "language_fr": "Français",
    "language_de": "Deutsch",
    "language_pt_br": "Português (Brasil)",
    "language_ru": "Русский",
    "language_ar": "العربية",
    "language_hi": "हिन्दी",
    "language_id": "Bahasa Indonesia",
    "language_vi": "Tiếng Việt",
    "language_tr": "Türkçe",
    "language_it": "Italiano",
    "language_th": "ไทย",
    "language_pl": "Polski",
}

ARGS = [a for a in sys.argv[1:] if not a.startswith("--")]
CACHE_PATH = Path(ARGS[0]) if ARGS else Path("/root/workspace/mosaic-work/translations_cache.json")
CACHE = {}
if CACHE_PATH.exists():
    try:
        CACHE = json.loads(CACHE_PATH.read_text(encoding="utf-8"))
    except Exception:
        CACHE = {}
CACHE_DIRTY = 0


def save_cache(force=False):
    global CACHE_DIRTY
    if CACHE_DIRTY or force:
        CACHE_PATH.parent.mkdir(parents=True, exist_ok=True)
        CACHE_PATH.write_text(json.dumps(CACHE, ensure_ascii=False, indent=0), encoding="utf-8")
        CACHE_DIRTY = 0


def translate(text, target):
    """Translate one string, with caching. Network errors retry a few times."""
    if not text.strip():
        return text
    key = target + "\u0001" + text
    if key in CACHE:
        return CACHE[key]
    params = urllib.parse.urlencode(
        {"client": "gtx", "sl": "en", "tl": target, "dt": "t", "q": text}
    )
    url = "https://translate.googleapis.com/translate_a/single?" + params
    last = None
    for attempt in range(3):
        try:
            request = urllib.request.Request(url, headers={"User-Agent": "Mozilla/5.0 MosaicEarth-i18n"})
            with urllib.request.urlopen(request, timeout=8) as resp:
                data = json.loads(resp.read().decode("utf-8"))
            out = "".join(seg[0] for seg in data[0])
            CACHE[key] = out
            global CACHE_DIRTY
            CACHE_DIRTY += 1
            return out
        except Exception as exc:  # noqa: BLE001
            last = exc
            time.sleep(1.5 * (attempt + 1))
    raise RuntimeError(f"translate failed for {target}: {last}; text={text[:80]!r}")


def translate_batch(texts, target):
    """Translate a list of single-line strings with newline batching."""
    out = []
    i = 0
    while i < len(texts):
        chunk = texts[i:i + 40]
        joined = "\n".join(chunk)
        try:
            result = translate(joined, target)
            lines = result.split("\n")
        except Exception:
            lines = []
        if len(lines) == len(chunk):
            out.extend(lines)
            i += len(chunk)
            print(f"  {target} {i}/{len(texts)}", flush=True)
        elif len(chunk) > 1:
            # Retry the batch one by one when the line count drifted.
            for text in chunk:
                out.append(translate(text, target))
            i += len(chunk)
        else:
            out.append(translate(chunk[0], target))
            i += 1
    return out


def decode_android(text):
    out = []
    i = 0
    while i < len(text):
        c = text[i]
        if c == "\\" and i + 1 < len(text):
            n = text[i + 1]
            if n == "n":
                out.append("\n")
                i += 2
                continue
            if n == "t":
                out.append("\t")
                i += 2
                continue
            if n == "u" and i + 5 < len(text):
                try:
                    out.append(chr(int(text[i + 2:i + 6], 16)))
                    i += 6
                    continue
                except ValueError:
                    pass
            out.append(n)
            i += 2
            continue
        out.append(c)
        i += 1
    return "".join(out)


def encode_android(text):
    text = text.replace("\\", "\\\\")
    text = text.replace("'", "\\'").replace('"', '\\"')
    text = text.replace("\n", "\\n").replace("\t", "\\t")
    if text[:1] in ("@", "?"):
        text = "\\" + text
    return text


def xml_escape(text):
    return text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")


def read_english():
    root = ET.parse(RES / "values/strings.xml").getroot()
    items = []
    for node in root:
        name = node.get("name")
        if node.tag == "string":
            items.append(("string", name, decode_android(node.text or "")))
        elif node.tag == "plurals":
            quantities = {c.get("quantity"): decode_android(c.text or "") for c in node}
            items.append(("plurals", name, quantities))
    return items


def generate_resources():
    items = read_english()
    for qualifier, tag, folder in LOCALES:
        out_dir = RES / folder
        out_dir.mkdir(parents=True, exist_ok=True)
        # Build the list of texts that need translation.
        jobs = []  # (index, name, decoded)
        for idx, (kind, name, value) in enumerate(items):
            if kind == "string":
                if name in KEEP:
                    continue
                jobs.append((idx, name, value))
            else:
                jobs.append((idx, name + "[other]", value.get("other", "")))
        translations = translate_batch([j[2] for j in jobs], tag) if jobs else []
        texts = {idx: t for (idx, _, _), t in zip(jobs, translations)}

        lines = ['<?xml version="1.0" encoding="utf-8"?>', "<resources>",
                 f"    <!-- {tag}: generated by tools/gen_translations.py; review before release. -->"]
        for idx, (kind, name, value) in enumerate(items):
            if kind == "string":
                if name in NATIVE_NAMES:
                    text = NATIVE_NAMES[name]
                elif name in KEEP:
                    text = value
                else:
                    text = texts[idx]
                lines.append(f'    <string name="{name}">{xml_escape(encode_android(text))}</string>')
            else:
                other = texts[idx] if idx in texts else value.get("other", "")
                lines.append(f'    <plurals name="{name}">')
                lines.append(f'        <item quantity="other">{xml_escape(encode_android(other))}</item>')
                lines.append("    </plurals>")
        lines.append("</resources>")
        (out_dir / "strings.xml").write_text("\n".join(lines) + "\n", encoding="utf-8")
        save_cache()
        print(f"wrote {out_dir / 'strings.xml'} ({len(items)} entries)")


def read_viewer_messages():
    import subprocess
    code = (
        "import('file://" + str(VIEWER_I18N) + "').then(m => "
        "console.log(JSON.stringify(m.messages)))"
    )
    raw = subprocess.check_output(["node", "-e", code], text=True)
    return json.loads(raw)


def generate_viewer():
    messages = read_viewer_messages()
    english = messages["en"]
    keys = list(english.keys())
    for qualifier, tag, _folder in LOCALES:
        existing = messages.get(tag)
        texts = []
        need = []
        for key in keys:
            if existing and key in existing:
                continue
            need.append(key)
            texts.append(english[key])
        if not need:
            continue
        translated = translate_batch(texts, tag)
        base = dict(existing) if existing else {}
        for key, text in zip(need, translated):
            base[key] = text
        messages[tag] = {k: base.get(k, english[k]) for k in keys}

    lines = [
        "// The Android host supplies an explicit language, also when following the system.",
        "// Keep these strings local so the viewer remains usable without network access.",
        "export const messages = {",
    ]
    order = ["en", "zh-CN"] + [t for _, t, _ in LOCALES]
    for tag in order:
        if tag not in messages:
            continue
        lines.append(f"    {json.dumps(tag)}: {{")
        for key in keys:
            lines.append(f"        {json.dumps(key)}: {json.dumps(messages[tag][key], ensure_ascii=False)},")
        lines.append("    },")
    lines.append("};")
    lines.append("")
    lines.append("const languageByCode = {")
    seen = set()
    for code, tag in (("en", "en"), ("zh", "zh-CN"), ("ja", "ja"), ("ko", "ko"),
                      ("es", "es"), ("fr", "fr"), ("de", "de"), ("pt", "pt-BR"),
                      ("ru", "ru"), ("ar", "ar"), ("hi", "hi"), ("id", "id"),
                      ("vi", "vi"), ("tr", "tr"), ("it", "it"), ("th", "th"),
                      ("pl", "pl")):
        lines.append(f'    {code}: "{tag}",')
        seen.add(code)
    lines.append("};")
    lines.append("")
    lines.append("export function viewerLanguage(tag) {")
    lines.append("    const lower = String(tag || '').toLowerCase();")
    lines.append("    if (lower.startsWith('zh')) {")
    lines.append("        return /hant|-(tw|hk|mo)(-|$)/.test(lower) ? 'zh-TW' : 'zh-CN';")
    lines.append("    }")
    lines.append("    const base = lower.split(/[-_]/)[0];")
    lines.append("    return languageByCode[base] || 'en';")
    lines.append("}")
    lines.append("")
    lines.append("export function translate(locale, key, ...args) {")
    lines.append("    const table = messages[locale] || messages.en;")
    lines.append("    const template = table[key] ?? messages.en[key];")
    lines.append("    const numbers = new Intl.NumberFormat(locale, { notation: 'compact', maximumFractionDigits: 2 });")
    lines.append("    return template.replace(/\\{(\\d+)\\}/g, (_, index) => {")
    lines.append("        const value = args[index];")
    lines.append("        return typeof value === 'number' ? numbers.format(value) : value;")
    lines.append("    });")
    lines.append("}")
    VIEWER_I18N.write_text("\n".join(lines) + "\n", encoding="utf-8")
    save_cache()
    print(f"wrote {VIEWER_I18N} ({len(messages)} languages)")


def main():
    try:
        if "--viewer-only" not in sys.argv:
            generate_resources()
        if "--resources-only" not in sys.argv:
            generate_viewer()
    finally:
        save_cache(force=True)


if __name__ == "__main__":
    main()
