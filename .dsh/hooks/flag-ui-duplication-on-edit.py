#!/usr/bin/env python3
"""DSH PostToolUse: checkRules for a Kotlin file edited in this repo.

Stdin is the Claude Code hook payload (tool_name, tool_input, cwd).
Stdout is JSON with hookSpecificOutput.hookEventName = PostToolUse.
A hit is additionalContext and does not fail the edit.
The web profile loads one config for every session, so a file outside
this repository is ignored.

Also stamps build/dsh-hooks/state.json so the Stop hook runs quick-check.
"""
import json
import os
import re
import subprocess
import sys

ROOT = os.path.abspath(os.path.join(os.path.dirname(__file__), "..", ".."))
STATE = os.path.join(ROOT, "build", "dsh-hooks", "state.json")
PATCH_MARKERS = ("*** Update File: ", "*** Add File: ", "*** Move to: ")
RELEVANT_SUFFIXES = (".kt", ".kts", ".xml", ".pro")
APP_PREFIXES = ("app/", "gradle/", "dev/checks/")


def emit(message):
    if not message:
        payload = {}
    else:
        payload = {
            "hookSpecificOutput": {
                "hookEventName": "PostToolUse",
                "additionalContext": message[:2000],
            }
        }
    json.dump(payload, sys.stdout, ensure_ascii=False)
    sys.stdout.write("\n")


def inside_repo(path):
    root = os.path.realpath(ROOT)
    try:
        full = os.path.realpath(path)
    except OSError:
        full = os.path.abspath(path)
    try:
        return os.path.commonpath([root, full]) == root
    except ValueError:
        return False


def rel_of(path):
    return os.path.relpath(path, ROOT).replace("\\", "/")


def resolve_path(path, cwd):
    if not path:
        return None
    path = str(path).strip()
    if not path:
        return None
    if not os.path.isabs(path):
        base = cwd if cwd and os.path.isabs(str(cwd)) else ROOT
        path = os.path.join(base, path)
    if not inside_repo(path):
        return None
    return os.path.abspath(path)


def is_relevant(path):
    rel = rel_of(path)
    if rel.endswith(RELEVANT_SUFFIXES) and rel.startswith(APP_PREFIXES):
        return True
    name = os.path.basename(rel)
    return name in ("build.gradle.kts", "settings.gradle.kts", "libs.versions.toml", "gradle.properties")


def is_kotlin(path):
    return path.replace("\\", "/").endswith(".kt")


def paths_from_patch(text, cwd):
    found = []
    for line in str(text).splitlines():
        for marker in PATCH_MARKERS:
            if line.startswith(marker):
                resolved = resolve_path(line[len(marker):], cwd)
                if resolved and resolved not in found:
                    found.append(resolved)
    return found


def paths_of(payload):
    if not isinstance(payload, dict):
        return []
    cwd = payload.get("cwd") or ""
    tool = payload.get("tool_input") or payload.get("toolInput") or {}
    if not isinstance(tool, dict):
        tool = {}
    direct = None
    for source in (tool, payload):
        for key in ("file_path", "path", "filePath"):
            if source.get(key):
                direct = source[key]
                break
        if direct:
            break
    if direct:
        one = resolve_path(direct, cwd)
        return [one] if one else []
    patch = tool.get("input")
    if isinstance(patch, str) and "***" in patch:
        return paths_from_patch(patch, cwd)
    return []


def load_state():
    try:
        with open(STATE, encoding="utf-8") as fh:
            data = json.load(fh)
        return data if isinstance(data, dict) else {}
    except (OSError, json.JSONDecodeError):
        return {}


def save_state(data):
    os.makedirs(os.path.dirname(STATE), exist_ok=True)
    with open(STATE, "w", encoding="utf-8") as fh:
        json.dump(data, fh)


def mark_need_check():
    state = load_state()
    state["need_check"] = True
    save_state(state)


def scan(path):
    proc = subprocess.run(
        [
            os.path.join(ROOT, "gradlew"),
            "checkRules",
            "-PrulesPath=" + path,
            "--console=plain",
        ],
        cwd=ROOT,
        capture_output=True,
        text=True,
        timeout=90,
    )
    text = (proc.stdout or "") + "\n" + (proc.stderr or "")
    hit_re = re.compile(r"(:\d+\s{2}\S+\s{2}|\s{2}dup-ui\s{2})")
    hits = [line for line in text.splitlines() if hit_re.search(line)]
    return proc.returncode, hits, text


def main():
    raw = sys.stdin.read()
    try:
        payload = json.loads(raw) if raw.strip() else {}
    except json.JSONDecodeError:
        emit(None)
        return
    paths = [p for p in paths_of(payload)[:8] if p]
    relevant = [p for p in paths if is_relevant(p)]
    kotlin = [p for p in relevant if is_kotlin(p)]
    if relevant:
        mark_need_check()
    if not kotlin:
        emit(None)
        return
    hits = []
    failure = None
    for path in kotlin:
        try:
            code, found, text = scan(path)
        except (OSError, subprocess.TimeoutExpired) as exc:
            failure = "checkRules -PrulesPath failed: %s" % exc
            break
        hits.extend(found)
        if code != 0 and not found and failure is None:
            failure = "checkRules failed:\n" + "\n".join(text.splitlines()[-20:])
    if hits:
        shown = hits[:12]
        if len(hits) > 12:
            shown.append("(truncated, %d hits total)" % len(hits))
        emit(
            "checkRules: нарушение на только что правленном файле. "
            "Исправь, не копируй общий UI-юнит руками:\n" + "\n".join(shown)
        )
        return
    emit(failure)


if __name__ == "__main__":
    main()
