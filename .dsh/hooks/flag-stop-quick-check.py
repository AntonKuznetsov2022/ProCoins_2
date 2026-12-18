#!/usr/bin/env python3
"""DSH Stop: run quick-check after a code edit in this repo.

Blocks the stop (forces another model turn) when the contour is red.
Caps consecutive blocks per session: DSH always sends stop_hook_active=false.
A file outside this repository, or a turn with no pending code edit, is ignored.
"""
import json
import os
import subprocess
import sys

ROOT = os.path.abspath(os.path.join(os.path.dirname(__file__), "..", ".."))
STATE = os.path.join(ROOT, "build", "dsh-hooks", "state.json")
MAX_BLOCKS = 2


def emit(payload):
    json.dump(payload, sys.stdout, ensure_ascii=False)
    sys.stdout.write("\n")


def pass_through():
    emit({})


def inside_repo(path):
    if not path:
        return False
    root = os.path.realpath(ROOT)
    try:
        full = os.path.realpath(path)
    except OSError:
        full = os.path.abspath(path)
    try:
        return os.path.commonpath([root, full]) == root
    except ValueError:
        return False


def in_this_repo(payload):
    for candidate in (
        payload.get("cwd"),
        os.environ.get("CLAUDE_PROJECT_DIR"),
        os.getcwd(),
    ):
        if inside_repo(candidate):
            return True
    return False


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


def tail_failure(text, limit=40):
    lines = [line for line in text.splitlines() if line.strip()]
    return "\n".join(lines[-limit:])


def main():
    raw = sys.stdin.read()
    try:
        payload = json.loads(raw) if raw.strip() else {}
    except json.JSONDecodeError:
        pass_through()
        return
    if not in_this_repo(payload):
        pass_through()
        return
    session = str(payload.get("session_id") or "")
    state = load_state()
    if state.get("session_id") != session:
        state["session_id"] = session
        state["blocks"] = 0
    if not state.get("need_check"):
        pass_through()
        return
    try:
        proc = subprocess.run(
            [os.path.join(ROOT, "dev", "tools", "quick-check.sh")],
            cwd=ROOT,
            capture_output=True,
            text=True,
            timeout=230,
        )
    except (OSError, subprocess.TimeoutExpired) as exc:
        blocks = int(state.get("blocks") or 0)
        if blocks >= MAX_BLOCKS:
            state["need_check"] = False
            save_state(state)
            pass_through()
            return
        state["blocks"] = blocks + 1
        save_state(state)
        emit({
            "decision": "block",
            "reason": (
                "quick-check не запустился: %s. Исправь окружение (JAVA_HOME, "
                "полный доступ к диску) и не говори «готово»." % exc
            ),
        })
        return
    text = (proc.stdout or "") + "\n" + (proc.stderr or "")
    if proc.returncode == 0:
        state["need_check"] = False
        state["blocks"] = 0
        save_state(state)
        pass_through()
        return
    blocks = int(state.get("blocks") or 0)
    if blocks >= MAX_BLOCKS:
        state["need_check"] = False
        save_state(state)
        pass_through()
        return
    state["blocks"] = blocks + 1
    save_state(state)
    emit({
        "decision": "block",
        "reason": (
            "quick-check красный — не говори, что готово. Исправь и дождись "
            "зелёного контура (правила, ресурсы, компиляция). Если не можешь — "
            "назови, что сломано, и остановись.\n\n" + tail_failure(text)
        )[:4000],
    })


if __name__ == "__main__":
    main()
