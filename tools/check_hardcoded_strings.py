#!/usr/bin/env python3
"""Warn/fail when newly added Kotlin lines introduce visible Chinese string literals.

Domain vocabularies and tests are excluded: this check is for user-facing UI copy.
Use `// hardcoded-string-ok` on exceptional lines that are not user-visible copy.
"""
import re
import subprocess
import sys
from pathlib import Path

EXCLUDED_PATH_PARTS = (
    "app/src/test/",
    "app/src/androidTest/",
    "TimelineSearchFilter.kt",
    "SmartCategory.kt",
    "SampleArchiveSeeder.kt",
)
STRING_RE = re.compile(r'"(?:[^"\\\n]|\\.)*"')
CJK_RE = re.compile(r"[\u3400-\u4dbf\u4e00-\u9fff\uf900-\ufaff]")


def added_kotlin_lines(diff_text: str):
    current_file = None
    for raw in diff_text.splitlines():
        if raw.startswith("+++ b/"):
            current_file = raw[6:]
            continue
        if raw.startswith("+++ ") or raw.startswith("@@"):
            continue
        if not raw.startswith("+") or current_file is None:
            continue
        if not current_file.endswith(".kt"):
            continue
        if any(part in current_file for part in EXCLUDED_PATH_PARTS):
            continue
        line = raw[1:]
        stripped = line.strip()
        if stripped.startswith(("//", "*", "/*")) or "hardcoded-string-ok" in line:
            continue
        for literal in STRING_RE.findall(line):
            if CJK_RE.search(literal):
                yield current_file, line.strip(), literal


def main() -> int:
    strict = "--strict" in sys.argv
    revspec = next((arg for arg in sys.argv[1:] if not arg.startswith("--")), "HEAD")
    try:
        diff = subprocess.check_output(
            ["git", "diff", "--unified=0", revspec, "--", "app/src/main/java"],
            text=True,
            stderr=subprocess.STDOUT,
        )
    except subprocess.CalledProcessError as exc:
        print(exc.output, file=sys.stderr)
        return 2

    findings = list(added_kotlin_lines(diff))
    for path, line, literal in findings:
        message = f"{path}: newly added Chinese string literal {literal} should use strings.xml: {line}"
        if strict:
            print(message)
        else:
            print(f"::warning::{message}")
    if findings:
        print(f"hardcoded-string-check: {len(findings)} new user-visible Chinese literal(s) found")
    else:
        print("hardcoded-string-check: no new Chinese literals found")
    return 1 if strict and findings else 0


if __name__ == "__main__":
    raise SystemExit(main())
