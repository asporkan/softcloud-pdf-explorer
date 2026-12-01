#!/usr/bin/env python3
"""Checks every translated values-xx folder against the English sources (values/strings*.xml).

For each language and each strings file: missing / extra keys, placeholder types (%s, %d, %1$s ...),
plurals quantities, unescaped apostrophes, and that the XML parses. Exit code 1 on any problem.

Usage: python3 tools/validate_translations.py [tr es de pt-rBR hi]   (default: all values-xx found)
"""
from __future__ import annotations

import re
import sys
import xml.etree.ElementTree as ET
from collections import Counter
from pathlib import Path

RES = Path(__file__).resolve().parents[1] / "app" / "src" / "main" / "res"
PLACEHOLDER = re.compile(r"%(?:(\d+)\$)?([sdif])")
# CLDR plural categories Android uses per language (others are allowed but not required).
REQUIRED_QUANTITIES = {
    "tr": {"one", "other"}, "es": {"one", "other"}, "de": {"one", "other"},
    "pt-rBR": {"one", "other"}, "hi": {"one", "other"},
}


def load(path: Path) -> tuple[dict[str, str], dict[str, dict[str, str]], list[str]]:
    problems: list[str] = []
    try:
        root = ET.parse(path).getroot()
    except ET.ParseError as e:
        return {}, {}, [f"{path.name}: XML error {e}"]
    strings, plurals = {}, {}
    for el in root:
        name = el.get("name")
        if el.tag == "string":
            if el.get("translatable") == "false":
                continue
            if name in strings:
                problems.append(f"{path.name}: duplicate {name}")
            strings[name] = "".join(el.itertext())
        elif el.tag == "plurals":
            plurals[name] = {i.get("quantity"): "".join(i.itertext()) for i in el}
    raw = path.read_text(encoding="utf-8")
    for m in re.finditer(r'<string name="([^"]+)"[^>]*>(.*?)</string>', raw, re.S):
        if re.search(r"(?<!\\)'", m.group(2)) and not m.group(2).startswith('"'):
            problems.append(f"{path.name}: unescaped apostrophe in {m.group(1)}")
    for m in re.finditer(r'<item quantity="[^"]+">(.*?)</item>', raw, re.S):
        if re.search(r"(?<!\\)'", m.group(1)):
            problems.append(f"{path.name}: unescaped apostrophe in a plurals item")
    return strings, plurals, problems


def types(text: str) -> Counter:
    return Counter((pos or "", typ) for pos, typ in PLACEHOLDER.findall(text.replace("%%", "")))


def check(lang_dir: Path) -> list[str]:
    lang = lang_dir.name.removeprefix("values-")
    problems: list[str] = []
    for en_file in sorted((RES / "values").glob("strings*.xml")):
        tr_file = lang_dir / en_file.name
        en_s, en_p, _ = load(en_file)
        if not en_s and not en_p:
            continue
        if not tr_file.exists():
            problems.append(f"{lang}: missing file {en_file.name}")
            continue
        tr_s, tr_p, p = load(tr_file)
        problems += [f"{lang}: {x}" for x in p]
        for k in sorted(set(en_s) - set(tr_s)):
            problems.append(f"{lang}/{en_file.name}: missing {k}")
        for k in sorted(set(tr_s) - set(en_s)):
            problems.append(f"{lang}/{en_file.name}: extra {k}")
        for k in sorted(set(en_s) & set(tr_s)):
            if types(en_s[k]) != types(tr_s[k]):
                problems.append(f"{lang}/{en_file.name}: placeholders differ in {k}")
        for k in sorted(set(en_p) - set(tr_p)):
            problems.append(f"{lang}/{en_file.name}: missing plurals {k}")
        for k in sorted(set(tr_p) - set(en_p)):
            problems.append(f"{lang}/{en_file.name}: extra plurals {k}")
        for k in sorted(set(en_p) & set(tr_p)):
            need = REQUIRED_QUANTITIES.get(lang, {"other"})
            if not need <= set(tr_p[k]):
                problems.append(f"{lang}/{en_file.name}: plurals {k} lacks {sorted(need - set(tr_p[k]))}")
            en_types = types(en_p[k].get("other", ""))
            for q, text in tr_p[k].items():
                if types(text) - en_types:
                    problems.append(f"{lang}/{en_file.name}: plurals {k}[{q}] has extra placeholders")
    return problems


def main() -> int:
    wanted = sys.argv[1:]
    dirs = [RES / f"values-{w}" for w in wanted] if wanted else sorted(
        d for d in RES.glob("values-*") if any(d.glob("strings*.xml"))
    )
    total = 0
    for d in dirs:
        problems = check(d)
        total += len(problems)
        print(f"{d.name}: {'OK' if not problems else f'{len(problems)} problem(s)'}")
        for p in problems[:40]:
            print("  -", p)
    print("RESULT:", "PASS" if total == 0 else "FAIL")
    return 0 if total == 0 else 1


if __name__ == "__main__":
    sys.exit(main())
