#!/usr/bin/env python3
"""Раздаёт свежий APK по Tailscale: кнопка, QR, сведения о сборке.

Сервер отдаёт каталог сборки, а не один файл, поэтому пересобранный APK виден
на странице сразу — перезапускать сервер между сборками не нужно.

    python3 dev/tools/apk-drop.py                  # адрес Tailscale, порт 8787
    python3 dev/tools/apk-drop.py --port 9000
    python3 dev/tools/apk-drop.py --host 0.0.0.0   # все интерфейсы, видно в локалке

Маршруты: / — страница, /qr.png — QR на ссылку, /status — JSON, /<имя>.apk — файл.
"""

from __future__ import annotations

import argparse
import hashlib
import html
import json
import subprocess
import sys
import time
from datetime import datetime
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from pathlib import Path
from string import Template
from urllib.parse import unquote, urlsplit

ROOT = Path(__file__).resolve().parent.parent
DEFAULT_DIST = ROOT / "app" / "build" / "outputs" / "apk" / "debug"
DEFAULT_STATE = ROOT / "build" / "apk-drop"
APP_NAME = "gopinkmoney-apk-drop"
CHUNK = 256 * 1024


def human_size(size: int) -> str:
    if size >= 1 << 20:
        return f"{size / (1 << 20):.1f} МБ"
    return f"{size / 1024:.0f} КБ"


_sha_cache: dict[tuple[str, int, int], str] = {}


def sha256_of(path: Path) -> str:
    stat = path.stat()
    key = (str(path), stat.st_size, int(stat.st_mtime))
    if key not in _sha_cache:
        digest = hashlib.sha256()
        with path.open("rb") as stream:
            for block in iter(lambda: stream.read(1 << 20), b""):
                digest.update(block)
        _sha_cache.clear()
        _sha_cache[key] = digest.hexdigest()
    return _sha_cache[key]


_git_cache: tuple[float, dict[str, str]] = (0.0, {})


def git_info() -> dict[str, str]:
    global _git_cache
    now = time.monotonic()
    if now - _git_cache[0] < 3.0:
        return _git_cache[1]

    def run(*args: str) -> str:
        try:
            return subprocess.run(
                ("git", "-C", str(ROOT)) + args,
                capture_output=True, text=True, timeout=3, check=False,
            ).stdout.strip()
        except (OSError, subprocess.SubprocessError):
            return ""

    info = {
        "rev": run("rev-parse", "--short", "HEAD") or "?",
        "branch": run("rev-parse", "--abbrev-ref", "HEAD") or "?",
        "dirty": str(len(run("status", "--porcelain").splitlines())),
    }
    _git_cache = (now, info)
    return info


def apk_meta(dist: Path, apk_name: str) -> dict[str, object]:
    """Всё, что нужно странице; читается на каждый запрос, поэтому всегда свежее."""
    apk = dist / apk_name
    if not apk.is_file():
        return {"exists": False, "name": apk_name}
    stat = apk.stat()
    version = ""
    meta_file = dist / "output-metadata.json"
    if meta_file.is_file():
        try:
            payload = json.loads(meta_file.read_text(encoding="utf-8"))
            version = str(payload.get("elements", [{}])[0].get("versionName") or payload.get("versionName") or "")
        except (ValueError, OSError):
            version = ""
    return {
        "exists": True,
        "name": apk_name,
        "size": stat.st_size,
        "mtime": int(stat.st_mtime),
        "built": datetime.fromtimestamp(stat.st_mtime).strftime("%d.%m %H:%M:%S"),
        "version": version,
        "sha256": sha256_of(apk),
    }


PAGE = Template("""<!doctype html>
<html lang="ru">
<head>
<meta charset="utf-8">
<meta name="viewport" content="width=device-width, initial-scale=1">
<meta name="theme-color" content="#fff8f6" media="(prefers-color-scheme: light)">
<meta name="theme-color" content="#1d100c" media="(prefers-color-scheme: dark)">
<title>GoPinkMoney · сборка</title>
<style>
  :root {
    color-scheme: light dark;
    --fg: #261814; --muted: #5a4139; --bg: #fff8f6; --card: #ffffff; --outline: #e2bfb4;
    --accent: #ff692d; --on-accent: #5c1a00;
  }
  @media (prefers-color-scheme: dark) {
    :root { --fg: #f7ddd5; --muted: #e2bfb4; --bg: #1d100c; --card: #261814; --outline: #5a4139; }
  }
  * { box-sizing: border-box; }
  body { margin: 0 auto; padding: 28px 20px 56px; max-width: 520px; background: var(--bg); color: var(--fg);
         font: 16px/1.5 system-ui, -apple-system, "Segoe UI", Roboto, sans-serif; }
  h1 { font-size: 22px; margin: 0 0 2px; letter-spacing: -0.01em; }
  h2 { font-size: 13px; margin: 28px 0 8px; color: var(--muted); font-weight: 600; text-transform: uppercase; letter-spacing: 0.08em; }
  .muted { color: var(--muted); font-size: 14px; margin: 0; }
  .btn { display: block; margin: 22px 0 6px; padding: 18px; border-radius: 14px; background: var(--accent);
         color: var(--on-accent); text-align: center; font-size: 18px; font-weight: 650; text-decoration: none; }
  .btn small { display: block; font-size: 13px; font-weight: 400; margin-top: 2px; }
  dl { margin: 18px 0 0; padding: 14px 16px; border: 1px solid var(--outline); border-radius: 12px; background: var(--card); font-size: 14px; }
  dl div { display: flex; justify-content: space-between; gap: 12px; padding: 4px 0; }
  dt { color: var(--muted); }
  dd { margin: 0; text-align: right; word-break: break-all; }
  code { font: 13px/1.4 ui-monospace, "JetBrains Mono", Menlo, monospace; }
  ol { margin: 0; padding-left: 20px; font-size: 15px; }
  li { margin-bottom: 6px; }
  .qr { margin: 22px 0 0; text-align: center; }
  .qr img { width: 200px; height: 200px; border-radius: 12px; background: #fff; padding: 8px; }
  .url { margin-top: 10px; padding: 10px 12px; border: 1px solid var(--outline); border-radius: 10px; background: var(--card); font-size: 14px; user-select: all; }
</style>
</head>
<body>
<h1>GoPinkMoney</h1>
<p class="muted">$version_line</p>
$body
$qr_block
<div class="url"><code>$url</code></div>
<h2>Установка</h2>
<ol>
  <li>Телефон должен быть в Tailscale под тем же аккаунтом.</li>
  <li>Скачать APK → открыть файл → «Установить». В первый раз браузер спросит разрешение на установку.</li>
  <li>Play Protect может предупредить: APK подписан debug-ключом, поэтому «Всё равно установить».</li>
</ol>
<p class="muted" style="margin-top:14px">Ставится поверх предыдущей: подпись та же, база и настройки остаются.</p>
</body>
</html>
""")


def render_page(meta: dict[str, object], qr: bool, url: str, label: str) -> bytes:
    if not meta["exists"]:
        body = ('<p>Сборки пока нет. Соберите: <code>dev/tools/apk-drop.sh</code> '
                'или <code>./gradlew :app:assembleDebug</code>.</p>')
        return PAGE.substitute(version_line=html.escape(label), body=body, qr_block="",
                               url=html.escape(url)).encode("utf-8")

    git = git_info()
    git_line = f'{html.escape(git["rev"])} · {html.escape(git["branch"])}'
    if git["dirty"] != "0":
        git_line += f' · изменено {html.escape(git["dirty"])}'
    size = human_size(int(meta["size"]))
    body = (
        f'<a class="btn" href="/{html.escape(str(meta["name"]))}?v={meta["mtime"]}">'
        f'Скачать APK<small>{size} · {html.escape(str(meta["built"]))}</small></a>'
        '<dl>'
        f'<div><dt>версия</dt><dd>{html.escape(str(meta["version"]) or "—")}</dd></div>'
        f'<div><dt>git</dt><dd>{git_line}</dd></div>'
        f'<div><dt>sha256</dt><dd><code>{html.escape(str(meta["sha256"])[:16])}</code></dd></div>'
        '</dl>'
    )
    qr_block = ('<div class="qr"><img src="/qr.png" alt="QR на страницу" width="200" height="200">'
                '<p class="muted">или отсканируйте камерой телефона</p></div>') if qr else ""
    version_line = (f'{html.escape(label)} · {html.escape(str(meta["version"]) or "0.0.0")}'
                    f' · {html.escape(str(meta["built"]))}')
    return PAGE.substitute(version_line=version_line, body=body, qr_block=qr_block,
                           url=html.escape(url)).encode("utf-8")


def download_name(file: Path) -> str:
    """Имя в «Загрузках» телефона: версия и хвост sha, чтобы сборки не путались."""
    meta = apk_meta(file.parent, file.name)
    if not meta.get("exists"):
        return file.name
    version = "".join(str(meta.get("version") or "0").split()) or "0"
    return f'gopinkmoney-{version}-{str(meta.get("sha256"))[:7]}.apk'


class Handler(BaseHTTPRequestHandler):
    server_version = "apk-drop/1"
    protocol_version = "HTTP/1.1"

    dist: Path = DEFAULT_DIST
    state: Path = DEFAULT_STATE
    apk_name: str = "app-debug.apk"
    public_url: str = ""
    label: str = "debug"

    def log_message(self, fmt: str, *args: object) -> None:
        sys.stderr.write(f'[{self.log_date_time_string()}] {self.address_string()} {fmt % args}\n')

    def _send(self, body: bytes, ctype: str, status: int = 200, head: bool = False) -> None:
        self.send_response(status)
        self.send_header("Content-Type", ctype)
        self.send_header("Content-Length", str(len(body)))
        self.send_header("Cache-Control", "no-store")
        self.send_header("X-Content-Type-Options", "nosniff")
        self.end_headers()
        if not head:
            self.wfile.write(body)

    def _meta(self) -> dict[str, object]:
        return apk_meta(self.dist, self.apk_name)

    def do_GET(self) -> None:
        self._route(head=False)

    def do_HEAD(self) -> None:
        self._route(head=True)

    def _route(self, *, head: bool) -> None:
        path = unquote(urlsplit(self.path).path)
        try:
            if path in ("/", "/index.html"):
                body = render_page(self._meta(), (self.state / "qr.png").is_file(),
                                   self.public_url, self.label)
                self._send(body, "text/html; charset=utf-8", head=head)
            elif path == "/status":
                meta = self._meta()
                meta.update({"app": APP_NAME, "url": self.public_url, "dist": str(self.dist)})
                self._send(json.dumps(meta, ensure_ascii=False).encode("utf-8"),
                           "application/json; charset=utf-8", head=head)
            elif path == "/qr.png":
                self._send_file(self.state / "qr.png", "image/png", "inline", head=head)
            elif path.endswith(".apk"):
                target = self.dist / path.lstrip("/")
                self._send_file(target, "application/vnd.android.package-archive", "attachment",
                                head=head, filename=download_name(target))
            else:
                self._send(b"not found\n", "text/plain; charset=utf-8", status=404, head=head)
        except (BrokenPipeError, ConnectionResetError):
            pass

    def _send_file(self, file: Path, ctype: str, disposition: str, *,
                   head: bool, filename: str | None = None) -> None:
        try:
            size = file.stat().st_size
        except OSError:
            self._send(b"not found\n", "text/plain; charset=utf-8", status=404, head=head)
            return

        # Одна диапазонная докачка: если связь на телефоне оборвалась, браузер
        # продолжит с места обрыва, а не с нуля.
        start, end, status = 0, size - 1, 200
        block = self.headers.get("Range", "").strip()
        if block.startswith("bytes=") and "," not in block:
            first, _, last = block[6:].partition("-")
            try:
                if not first:
                    start, end = max(0, size - int(last)), size - 1
                else:
                    start = int(first)
                    end = min(int(last), size - 1) if last else size - 1
                if start > end or start >= size:
                    raise ValueError
                status = 206
            except (ValueError, TypeError):
                start, end, status = 0, size - 1, 200

        with file.open("rb") as stream:
            stream.seek(start)
            self.send_response(status)
            self.send_header("Content-Type", ctype)
            self.send_header("Content-Length", str(end - start + 1))
            self.send_header("Content-Disposition", f'{disposition}; filename="{filename or file.name}"')
            self.send_header("Accept-Ranges", "bytes")
            if status == 206:
                self.send_header("Content-Range", f"bytes {start}-{end}/{size}")
            self.send_header("Cache-Control", "no-store")
            self.send_header("X-Content-Type-Options", "nosniff")
            self.end_headers()
            if head:
                return
            remaining = end - start + 1
            while remaining > 0:
                chunk = stream.read(min(CHUNK, remaining))
                if not chunk:
                    break
                self.wfile.write(chunk)
                remaining -= len(chunk)


def tailscale_address() -> str:
    try:
        out = subprocess.run(("tailscale", "ip", "-4"), capture_output=True, text=True,
                             timeout=5, check=False).stdout.split()
    except (OSError, subprocess.SubprocessError) as exc:
        raise SystemExit(f"tailscale недоступен: {exc}") from exc
    if not out:
        raise SystemExit("Tailscale не поднят: tailscale ip -4 ничего не вернул")
    return out[0]


def main() -> int:
    parser = argparse.ArgumentParser(description="Раздача APK по Tailscale")
    parser.add_argument("--host", default=None, help="адрес прослушивания (по умолчанию — Tailscale)")
    parser.add_argument("--port", type=int, default=8787)
    parser.add_argument("--dist", default=str(DEFAULT_DIST), help="каталог с APK")
    parser.add_argument("--state", default=str(DEFAULT_STATE), help="каталог с qr.png и логом")
    parser.add_argument("--apk", default="app-debug.apk")
    parser.add_argument("--label", default="debug", help="подпись варианта на странице")
    args = parser.parse_args()

    host = args.host or tailscale_address()
    Handler.dist = Path(args.dist)
    Handler.state = Path(args.state)
    Handler.apk_name = args.apk
    Handler.label = args.label
    Handler.public_url = f"http://{host}:{args.port}/"

    server = ThreadingHTTPServer((host, args.port), Handler)
    server.daemon_threads = True
    meta = apk_meta(Handler.dist, Handler.apk_name)
    size = human_size(int(meta["size"])) if meta["exists"] else "нет файла"
    print(f"apk-drop: {Handler.public_url} · APK {size}", flush=True)
    try:
        server.serve_forever()
    except KeyboardInterrupt:
        pass
    finally:
        server.server_close()
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
