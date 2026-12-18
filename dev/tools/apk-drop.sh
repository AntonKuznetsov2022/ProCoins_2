#!/bin/sh
# Собирает APK и раздаёт его по Tailscale: телефон открывает ссылку и ставит.
#
#   dev/tools/apk-drop.sh              # debug-сборка + сервер + ссылка
#   dev/tools/apk-drop.sh --perf       # benchmark-вариант: R8, без отладки, debug-подпись
#   dev/tools/apk-drop.sh --no-build   # только сервер, APK уже собран
#   dev/tools/apk-drop.sh --port=9000  # другой порт
#   dev/tools/apk-drop.sh --stop       # погасить сервер
#
# Сервер отдаёт каталог сборки, поэтому после следующей сборки ссылка та же,
# а файл на ней — новый.
set -eu

root=$(CDPATH= cd -- "$(dirname -- "$0")/../.." && pwd)
state="$root/build/apk-drop"
pidfile="$state/server.pid"
port=8787
build=1
stop=0
variant=debug

usage() {
    cat <<'TEXT'
    dev/tools/apk-drop.sh              debug-сборка + сервер + ссылка
    dev/tools/apk-drop.sh --perf       benchmark-вариант (R8, без отладки)
    dev/tools/apk-drop.sh --no-build   только сервер, APK уже собран
    dev/tools/apk-drop.sh --port=9000  другой порт
    dev/tools/apk-drop.sh --stop       погасить сервер
TEXT
}

for arg in "$@"; do
    case $arg in
        --perf) variant=perf ;;
        --no-build) build=0 ;;
        --stop) stop=1 ;;
        --port=*) port=$(printf '%s' "$arg" | cut -d= -f2) ;;
        -h|--help) usage; exit 0 ;;
        *) echo "Неизвестный аргумент: $arg" >&2; usage >&2; exit 2 ;;
    esac
done

if [ "$stop" -eq 1 ]; then
    if [ -f "$pidfile" ] && kill -0 "$(cat "$pidfile")" 2>/dev/null; then
        kill "$(cat "$pidfile")" && echo "Сервер остановлен."
    else
        echo "Сервер не запущен."
    fi
    rm -f "$pidfile"
    exit 0
fi

if [ "$variant" = perf ]; then
    task=":app:assembleRelease -PdebugSign"
    dist="$root/app/build/outputs/apk/release"
    apk="$dist/app-release.apk"
    label="release · R8 + профиль, debug-подпись"
else
    task=":app:assembleDebug"
    dist="$root/app/build/outputs/apk/debug"
    apk="$dist/app-debug.apk"
    label="debug"
fi

host=$(tailscale ip -4 2>/dev/null | head -1)
if [ -z "$host" ]; then
    echo "Tailscale не поднят: нет адреса. Проверьте 'tailscale status'." >&2
    exit 1
fi
mkdir -p "$state"

probe() {
    curl -fsS --max-time 2 "http://$host:$port/status" 2>/dev/null || true
}

start_server() {
    setsid nohup python3 "$root/dev/tools/apk-drop.py" --host "$host" --port "$port" \
        --dist "$dist" --apk "$(basename "$apk")" --label "$label" \
        --state "$state" >>"$state/server.log" 2>&1 </dev/null &
    echo $! >"$pidfile"
    i=0
    while [ "$i" -lt 60 ]; do
        if probe | grep -q "\"dist\": \"$dist\""; then return 0; fi
        i=$((i + 1))
        sleep 0.1
    done
    echo "Сервер не поднялся, хвост лога:" >&2
    tail -n 20 "$state/server.log" >&2 || true
    return 1
}

if [ "$build" -eq 1 ]; then
    started=$(date +%s)
    echo "Сборка $task…"
    # shellcheck disable=SC2086  # task перечислен строкой с флагом -PdebugSign
    sh "$root/gradlew" $task --console=plain -q
    echo "Сборка: $(( $(date +%s) - started )) с"
fi

if [ ! -f "$apk" ]; then
    echo "Нет $apk — соберите без --no-build." >&2
    exit 1
fi

if probe | grep -q "\"dist\": \"$dist\""; then
    echo "Сервер уже отдаёт: $label."
else
    if [ -f "$pidfile" ]; then kill "$(cat "$pidfile")" 2>/dev/null || true; fi
    start_server || exit 1
fi

url="http://$host:$port/"
if command -v node >/dev/null 2>&1; then
    node "$root/dev/tools/qr-png.js" "$url" "$state/qr.png" >/dev/null 2>&1 || true
fi

cat <<EOF

Готово.
  Вариант $label
  APK     $(basename "$apk") · $(du -h "$apk" | cut -f1) · $(date -r "$apk" '+%d.%m %H:%M')
  Ссылка  $url  (телефон должен быть в Tailscale)
  QR      $state/qr.png
  Стоп    dev/tools/apk-drop.sh --stop

EOF
