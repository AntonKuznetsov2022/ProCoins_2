#!/usr/bin/env python3
"""Static gate for the android-kotlin rule set — scoped by file role.

This is a grep-level checker, not a compiler. It is designed to be quiet on a mature
codebase: the theme/token layer is exempt from the "no raw values" rules, tests are exempt
from assertion-heavy bans, and Gradle scripts are exempt from Kotlin-code bans.

Suppress a line:            // android-rules:ignore
Suppress a line, one rule:  // android-rules:ignore=hardcoded-color
Suppress a file:            // android-rules:ignore-file   (in the first 5 lines)

Usage:
    python check_android_rules.py [PATH ...] [--verbose] [--json]
                                  [--fail-on error|warning|none]
                                  [--exclude dir1,dir2]

Exit codes: 0 = clean for the chosen level, 1 = findings at that level, 2 = bad invocation.
"""

from __future__ import annotations

import argparse
import json
import os
import re
import sys
from dataclasses import dataclass, field
from pathlib import Path

SKIP_DIRS = {"build", ".gradle", ".git", ".idea", ".dsh", "node_modules", "intermediates"}
TOKEN_DIRS = {"theme", "icons", "designsystem", "designsystemtheme"}
TOKEN_FILES = {"type.kt", "color.kt", "shape.kt", "tokens.kt", "typography.kt",
               "materialsymbols.kt", "dimens.kt"}


@dataclass(frozen=True)
class Rule:
    ident: str
    pattern: str
    severity: str          # "error" | "warning"
    message: str
    fix: str
    scope: str = "code"    # "code" (.kt) | "build" (.kts)
    skip_tests: bool = False
    skip_tokens: bool = False
    regex: re.Pattern = field(init=False, repr=False, compare=False, default=None)

    def __post_init__(self):
        object.__setattr__(self, "regex", re.compile(self.pattern))


RULES = (
    Rule("global-scope", r"\bGlobalScope\b", "error",
         "GlobalScope outlives every screen and cannot be cancelled.",
         "Use viewModelScope, lifecycleScope, or an injected CoroutineScope."),
    Rule("find-view-by-id", r"\bfindViewById\b", "error",
         "findViewById belongs to the XML View system.",
         "Use Compose and hoisted state."),
    Rule("async-task", r"\bAsyncTask\b", "error",
         "AsyncTask is deprecated and removed from modern guidance.",
         "Use a coroutine on an injected dispatcher."),
    Rule("collect-as-state", r"\bcollectAsState\s*\(\s*\)", "error",
         "collectAsState keeps collecting below STARTED.",
         "Use collectAsStateWithLifecycle().", skip_tests=True),
    Rule("run-blocking", r"\brunBlocking\b", "error",
         "runBlocking freezes the thread that runs it.",
         "Use suspend functions and a scoped coroutine.", skip_tests=True),
    Rule("thread-sleep", r"\bThread\.sleep\s*\(", "error",
         "Thread.sleep blocks the thread that runs it.",
         "Use delay() in a coroutine with an injected dispatcher.", skip_tests=True),
    Rule("eagerly", r"SharingStarted\.Eagerly", "error",
         "Eagerly keeps upstream collectors alive for the whole scope.",
         "Use SharingStarted.WhileSubscribed(5_000).", skip_tests=True),
    Rule("destructive-migration", r"fallbackToDestructiveMigration\s*\(", "error",
         "Destructive fallback wipes user data on a schema change.",
         "Write a Migration and add a migration test.", skip_tests=True),
    Rule("kotlin-android-plugin", r"org\.jetbrains\.kotlin\.android|id\s*\(\s*[\"']kotlin-android[\"']",
         "error",
         "AGP 9 compiles Kotlin itself and rejects the kotlin-android plugin.",
         "Remove the plugin from the root build file, the module, and the catalog.",
         scope="build"),
    Rule("kapt", r"\bkapt\s*\(|\bid\s*\(\s*[\"']kotlin-kapt[\"']", "error",
         "kapt is incompatible with AGP 9 built-in Kotlin.",
         "Use KSP: ksp(libs.x.compiler), or com.android.legacy-kapt during migration.",
         scope="build"),
    Rule("kotlin-options", r"\bkotlinOptions\s*\{|\bkotlinCompilerExtensionVersion\b|\bcomposeOptions\s*\{",
         "error",
         "kotlinOptions/composeOptions/kotlinCompilerExtensionVersion were removed.",
         "Apply org.jetbrains.kotlin.plugin.compose; use kotlin { compilerOptions { } }.",
         scope="build"),
    Rule("compose-artifact-version", r"androidx\.compose\.[\w.-]+:[\w.-]+:\d", "warning",
         "Compose artifacts should be versioned by the BOM, not individually.",
         "platform(libs.androidx.compose.bom) + unversioned artifacts.", scope="build"),
    Rule("not-null-assertion", r"!!(?!\s*=)", "warning",
         "!! turns a recoverable null into a crash.",
         "Use requireNotNull(x) { \"why\" }, ?: return, or a nullable type.", skip_tests=True),
    Rule("println", r"\bprintln\s*\(", "warning",
         "println is not captured by logcat tooling and ships in release.",
         "Use a logger behind a wrapper, or remove it.", skip_tests=True),
    Rule("hardcoded-text", r"\bText\s*\(\s*\"", "warning",
         "Hardcoded user-visible text cannot be translated.",
         "Use stringResource(R.string.x).", skip_tests=True, skip_tokens=True),
    Rule("mutable-state-exposed", r"^\s*val\s+\w+\s*(?::[^=]+)?=\s*MutableStateFlow", "warning",
         "MutableStateFlow exposed publicly lets the UI mutate state.",
         "private val _state = MutableStateFlow(...); val state = _state.asStateFlow().",
         skip_tests=True),
    Rule("hardcoded-color", r"\bColor\s*\(\s*0x|\bColor\.(Red|Blue|Green|Black|White|Gray)\b",
         "warning",
         "Hardcoded colors belong in the theme, not in a screen.",
         "Use MaterialTheme.colorScheme.* or a token from ui/theme.",
         skip_tests=True, skip_tokens=True),
    Rule("inline-typography", r"\bfontSize\s*=\s*\d|\bfontWeight\s*=\s*FontWeight\.|"
                              r"\bfontFamily\s*=\s*(?:FontFamily|Font)\(",
         "warning",
         "Inline typography bypasses the theme and will not scale with it.",
         "Use MaterialTheme.typography.* or a named text style.",
         skip_tests=True, skip_tokens=True),
)

FILE_IGNORE = "android-rules:ignore-file"
LINE_IGNORE = re.compile(r"android-rules:ignore(?:=([\w,\- ]+))?")


def path_roles(path: Path) -> set[str]:
    parts = [p.lower() for p in path.parts]
    roles = set()
    if path.suffix == ".kts":
        roles.add("build")
    else:
        roles.add("code")
    if {"test", "androidtest", "testfixtures"} & set(parts) or path.name.endswith("Test.kt"):
        roles.add("test")
    if TOKEN_DIRS & set(parts) or path.name.lower() in TOKEN_FILES:
        roles.add("tokens")
    return roles


def file_ignored(lines: list[str]) -> bool:
    return any(FILE_IGNORE in line for line in lines[:5])


def line_ignores(line: str) -> tuple[bool, set[str]]:
    """Return (ignore_all, rule_ids)."""
    match = LINE_IGNORE.search(line)
    if not match:
        return False, set()
    if match.group(1) is None:
        return True, set()
    return False, {r.strip() for r in match.group(1).split(",") if r.strip()}


def iter_files(roots: list[Path], excluded: set[str]):
    lowered = {e.lower() for e in excluded}
    for root in roots:
        if root.is_file():
            if not any(e in str(root).lower() for e in lowered):
                yield root
            continue
        for dirpath, dirnames, filenames in os.walk(root):
            dirnames[:] = [
                d for d in dirnames
                if d not in SKIP_DIRS
                and not any(e in str(Path(dirpath, d)).lower() for e in lowered)
            ]
            for name in filenames:
                path = Path(dirpath) / name
                if path.suffix in {".kt", ".kts"} and not any(e in str(path).lower() for e in lowered):
                    yield path


def scan_file(path: Path, forced: bool = False):
    findings = []
    try:
        lines = path.read_text(encoding="utf-8", errors="replace").splitlines()
    except OSError as exc:
        return [{"severity": "error", "file": str(path), "line": 0, "rule": "unreadable",
                 "message": str(exc), "fix": ""}]

    roles = path_roles(path)
    if not forced and file_ignored(lines):
        return findings

    for lineno, line in enumerate(lines, 1):
        stripped = line.lstrip()
        if stripped.startswith("//") or stripped.startswith("*") or stripped.startswith("import "):
            continue
        ignore_all, ignore_ids = line_ignores(line)
        for rule in RULES:
            if rule.scope not in roles:
                continue
            if rule.skip_tests and "test" in roles:
                continue
            if rule.skip_tokens and "tokens" in roles:
                continue
            if ignore_all or rule.ident in ignore_ids:
                continue
            if rule.regex.search(line):
                findings.append({
                    "severity": rule.severity, "file": str(path), "line": lineno,
                    "rule": rule.ident, "message": rule.message, "fix": rule.fix,
                })
    return findings


def check_build_files(roots: list[Path]):
    findings = []
    for root in roots:
        if not root.is_dir():
            continue
        for build_file in root.rglob("build.gradle.kts"):
            if any(part in SKIP_DIRS for part in build_file.parts):
                continue
            text = build_file.read_text(encoding="utf-8", errors="replace")
            if "com.android.application" not in text:
                continue
            if "compose = true" not in text:
                findings.append({
                    "severity": "warning", "file": str(build_file), "line": 0,
                    "rule": "compose-not-enabled",
                    "message": "App module does not enable buildFeatures { compose = true }.",
                    "fix": "Add buildFeatures { compose = true } and the compose compiler plugin.",
                })
            if "release" in text and "isMinifyEnabled = true" not in text:
                findings.append({
                    "severity": "warning", "file": str(build_file), "line": 0,
                    "rule": "release-not-minified",
                    "message": "Release build type is not minified.",
                    "fix": "Set isMinifyEnabled = true and keep proguard-android-optimize.txt.",
                })
    return findings


def main(argv: list[str]) -> int:
    parser = argparse.ArgumentParser(description="Scoped static gate for android-kotlin rules.")
    parser.add_argument("paths", nargs="*", default=["."], help="files or directories to scan")
    parser.add_argument("--verbose", action="store_true", help="print every finding")
    parser.add_argument("--json", action="store_true", help="machine-readable output")
    parser.add_argument("--fail-on", choices=("error", "warning", "none"), default="error")
    parser.add_argument("--exclude", default="", help="comma-separated dirs to skip")
    args = parser.parse_args(argv)

    roots = [Path(p) for p in args.paths]
    missing = [str(p) for p in roots if not p.exists()]
    if missing:
        print(f"error: path not found: {', '.join(missing)}", file=sys.stderr)
        return 2
    excluded = {e.strip() for e in args.exclude.split(",") if e.strip()}

    findings = []
    for path in iter_files(roots, excluded):
        findings.extend(scan_file(path))
    findings.extend(check_build_files(roots))

    def display(path: str) -> str:
        p = Path(path)
        for root in roots:
            if root.is_dir():
                try:
                    return str(p.relative_to(root))
                except ValueError:
                    continue
        return path

    for f in findings:
        f["file"] = display(f["file"])

    errors = sum(1 for f in findings if f["severity"] == "error")
    warnings = len(findings) - errors

    if args.json:
        print(json.dumps({"errors": errors, "warnings": warnings, "findings": findings},
                         indent=2, ensure_ascii=False))
    else:
        by_rule: dict[str, list[dict]] = {}
        for f in findings:
            by_rule.setdefault(f["rule"], []).append(f)
        for rule in sorted(by_rule, key=lambda r: (-len(by_rule[r]), r)):
            group = by_rule[rule]
            color = "\033[31m" if group[0]["severity"] == "error" else "\033[33m"
            reset = "\033[0m" if sys.stdout.isatty() else ""
            print(f"{color}{group[0]['severity']}{reset} {rule}  x{len(group)}")
            print(f"  {group[0]['message']}")
            if group[0]["fix"]:
                print(f"  fix: {group[0]['fix']}")
            shown = group if args.verbose else group[:3]
            for f in shown:
                where = f"{f['file']}:{f['line']}" if f["line"] else f["file"]
                print(f"  - {where}")
            if len(group) > len(shown):
                print(f"  ... {len(group) - len(shown)} more (use --verbose)")
            print()
        if findings:
            print(f"{errors} error(s), {warnings} warning(s)")
        else:
            print("clean: no rule violations found")

    if args.fail_on == "none":
        return 0
    if args.fail_on == "warning":
        return 1 if findings else 0
    return 1 if errors else 0


if __name__ == "__main__":
    raise SystemExit(main(sys.argv[1:]))
