#!/bin/sh
# Самотест commit-msg-хука: реальные коммиты во временном репозитории против
# хука dev/githooks/commit-msg. Запуск: dev/tools/commit-msg-selftest.sh
# (на Windows — Git Bash). Ненулевой код выхода — регресс: чинить хук или фикстуры.
set -u

repo_root=$(git rev-parse --show-toplevel)
hook="$repo_root/dev/githooks/commit-msg"
installer="$repo_root/dev/tools/install-hooks.sh"
[ -f "$hook" ] && [ -f "$installer" ] || { echo "нет хука или установщика в $repo_root"; exit 1; }

tmp="${TMPDIR:-/tmp}/commit-msg-selftest.$$"
mkdir -p "$tmp"
cleanup() { rm -rf "$tmp"; }
trap cleanup EXIT INT TERM

repo="$tmp/repo"
git init -q "$repo"
git -C "$repo" config user.name "SelfTest"
git -C "$repo" config user.email "selftest@example.invalid"

# Тот же layout, что в боевом репозитории: хуки лежат в dev/githooks.
mkdir -p "$repo/dev"
if ! ln -s "$repo_root/dev/githooks" "$repo/dev/githooks" 2>/dev/null; then
    cp -R "$repo_root/dev/githooks" "$repo/dev/githooks"
fi

echo base > "$repo/base.txt"
git -C "$repo" add base.txt
git -C "$repo" commit -q -m "dev: #0 база"
base_branch=$(git -C "$repo" symbolic-ref --short HEAD)

# install-hooks.sh включает хуки и прописывает core.hooksPath.
(cd "$repo" && sh "$installer" >/dev/null) || { echo "ОТКАЗ: install-hooks.sh упал"; exit 1; }
[ "$(git -C "$repo" config core.hooksPath)" = "dev/githooks" ] || { echo "ОТКАЗ: install-hooks.sh не прописал core.hooksPath"; exit 1; }

pass=0
fail=0

check_accept() { # $1 — тема, ожидание: коммит проходит
    if (cd "$repo" && git commit --allow-empty -q -m "$1") 2>"$tmp/err"; then
        pass=$((pass + 1))
    else
        echo "ОТКАЗ: тема с номером отклонена: $1"
        cat "$tmp/err"
        fail=$((fail + 1))
    fi
}

check_reject() { # $1 — тема, ожидание: коммит отклонён с примером формата
    if (cd "$repo" && git commit --allow-empty -q -m "$1") 2>"$tmp/err"; then
        echo "ОТКАЗ: тема без номера прошла: $1"
        fail=$((fail + 1))
    elif grep -q "нет номера задачи Vikunja" "$tmp/err" && grep -q "dev: #271" "$tmp/err"; then
        pass=$((pass + 1))
    else
        echo "ОТКАЗ: тема без номера отклонена, но не с примером формата: $1"
        cat "$tmp/err"
        fail=$((fail + 1))
    fi
}

check_accept "dev: #271 храповик покрытия"
check_accept "fix: #42 падение замка на пине"
check_accept "dev: правка с номером #271 не в начале"
check_reject "dev: храповик покрытия"
check_reject "Update README"
check_reject "dev: задача №271"
check_reject "dev: #храповик"

# Коммит из подкаталога: относительный core.hooksPath обязан работать и там.
mkdir -p "$repo/app"
if (cd "$repo/app" && git commit --allow-empty -q -m "dev: без номера из подкаталога") 2>"$tmp/err"; then
    echo "ОТКАЗ: коммит из подкаталога без номера прошёл — относительный hooksPath не работает"
    fail=$((fail + 1))
else
    pass=$((pass + 1))
fi

# Merge-коммит: git собирает тему сам, хук её не проверяет.
git -C "$repo" checkout -q -b side
echo side > "$repo/side.txt"
git -C "$repo" add side.txt
git -C "$repo" commit -q -m "dev: #1 сторона"
git -C "$repo" checkout -q "$base_branch"
if (cd "$repo" && git merge --no-ff --no-edit side) >/dev/null 2>"$tmp/err"; then
    pass=$((pass + 1))
else
    echo "ОТКАЗ: merge-коммит отклонён хуком"
    cat "$tmp/err"
    fail=$((fail + 1))
fi

# --no-verify остаётся обходом для владельца.
if (cd "$repo" && git commit --allow-empty -q --no-verify -m "обход без номера"); then
    pass=$((pass + 1))
else
    echo "ОТКАЗ: --no-verify не сработал как обход"
    fail=$((fail + 1))
fi

total=$((pass + fail))
if [ "$fail" -eq 0 ]; then
    echo "OK: $total проверок commit-msg пройдено ($hook)"
    exit 0
fi
echo "ПРОВАЛ: $fail из $total проверок commit-msg упало"
exit 1
