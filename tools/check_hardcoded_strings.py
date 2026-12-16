#!/usr/bin/env python3
"""Fail when newly added Kotlin lines introduce visible Chinese string literals.

The checker parses full Kotlin files, so it understands triple-quoted multiline
strings and does not treat quoted Chinese text inside comments as UI copy.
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
CJK_RE = re.compile(r"[㐀-䶿一-鿿豈-﫿]")
HUNK_RE = re.compile(r"@@ -\d+(?:,\d+)? \+(\d+)(?:,(\d+))? @@")


def added_lines_by_file(diff_text: str):
    current_file = None
    new_line = None
    result = {}
    for raw in diff_text.splitlines():
        if raw.startswith("+++ b/"):
            current_file = raw[6:]
            result.setdefault(current_file, set())
            new_line = None
            continue
        if raw.startswith("+++ "):
            current_file = None
            continue
        hunk = HUNK_RE.match(raw)
        if hunk:
            new_line = int(hunk.group(1))
            continue
        if current_file is None or new_line is None:
            continue
        if raw.startswith("+") and not raw.startswith("+++"):
            result[current_file].add(new_line)
            new_line += 1
        elif raw.startswith("-"):
            continue
        elif raw.startswith("\\"):
            continue
        else:
            new_line += 1
    return result


def scan_kotlin_string_lines(text: str):
    """Yield (line_number, excerpt) for lines containing CJK inside Kotlin strings."""
    line = 1
    i = 0
    n = len(text)
    state = "code"
    string_lines = {}
    string_start_line = 0

    def note_cjk(fragment: str, fragment_line: int):
        if CJK_RE.search(fragment):
            string_lines[fragment_line] = (string_lines.get(fragment_line, "") + fragment).strip()[:100]

    while i < n:
        ch = text[i]
        nxt2 = text[i:i + 2]
        nxt3 = text[i:i + 3]
        if ch == chr(10):
            if state == "line_comment":
                state = "code"
            elif state == "string":
                state = "code"
            line += 1
            i += 1
            continue

        if state == "code":
            if nxt2 == "//":
                state = "line_comment"
                i += 2
                continue
            if nxt2 == "/*":
                state = "block_comment"
                i += 2
                continue
            if nxt3 == '"""':
                state = "triple_string"
                string_start_line = line
                i += 3
                continue
            if ch == '"':
                state = "string"
                string_start_line = line
                i += 1
                continue
            i += 1
            continue

        if state == "line_comment":
            i += 1
            continue

        if state == "block_comment":
            if nxt2 == "*/":
                state = "code"
                i += 2
            else:
                i += 1
            continue

        if state == "string":
            if ch == chr(92):
                i += 2
                continue
            if ch == '"':
                state = "code"
                i += 1
                continue
            note_cjk(ch, line)
            i += 1
            continue

        if state == "triple_string":
            if nxt3 == '"""':
                state = "code"
                i += 3
                continue
            note_cjk(ch, line)
            i += 1
            continue

    for line_no in sorted(string_lines):
        excerpt = string_lines[line_no]
        yield line_no, excerpt[:100] if excerpt else "多行字符串中的中文文案"


def findings_for_file(path: Path, target_lines: set[int]):
    if not path.exists():
        return []
    text = path.read_text(encoding="utf-8")
    lines = text.splitlines()
    findings = []
    for line_no, excerpt in scan_kotlin_string_lines(text):
        if line_no not in target_lines:
            continue
        source_line = lines[line_no - 1].strip() if line_no <= len(lines) else excerpt
        if "hardcoded-string-ok" in source_line:
            continue
        findings.append((str(path), line_no, source_line, excerpt))
    return findings


def collect_findings(diff_text: str):
    findings = []
    for file_name, target_lines in added_lines_by_file(diff_text).items():
        if not file_name.endswith(".kt"):
            continue
        if any(part in file_name for part in EXCLUDED_PATH_PARTS):
            continue
        findings.extend(findings_for_file(Path(file_name), target_lines))
    return findings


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

    findings = collect_findings(diff)
    for path, line_no, line, literal in findings:
        message = f"{path}:{line_no}: newly added Chinese string literal {literal} should use strings.xml: {line}"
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
