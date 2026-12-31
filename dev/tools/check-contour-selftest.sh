#!/bin/sh
# Самотест check-contour: реальные диффы во временном репозитории против
# dev/tools/check-contour.sh и паритет плана check-contour.ps1 (если есть pwsh;
# в CI ubuntu-latest он есть). Запуск: dev/tools/check-contour-selftest.sh.
# Ненулевой код выхода — регресс: чинить скрипты или сценарии.
set -u

repo_root=$(git rev-parse --show-toplevel) || exit 1
cc="$repo_root/dev/tools/check-contour.sh"
cc_ps1="$repo_root/dev/tools/check-contour.ps1"
[ -f "$cc" ] && [ -f "$cc_ps1" ] || { echo "нет check-contour.sh/.ps1 в $repo_root"; exit 1; }

tmp="${TMPDIR:-/tmp}/check-contour-selftest.$$"
mkdir -p "$tmp"
cleanup() { rm -rf "$tmp"; }
trap cleanup EXIT INT TERM

repo="$tmp/repo"
git init -q "$repo"
git -C "$repo" config user.name SelfTest
git -C "$repo" config user.email selftest@example.invalid
pkg=app/src/main/java/ru/procoins/reborn
tst=app/src/test/java/ru/procoins/reborn
mkdir -p "$repo/$pkg/ui/screens/budget" "$repo/$pkg/data/local/db" "$repo/app/src/main/res/values" \
    "$repo/app/schemas/ru.procoins.reborn.data.local.db.AppDatabase" "$repo/$tst/ui/screens/budget" \
    "$repo/dev/tools" "$repo/gradle"

# Каркас: пути как в боевом репозитории; подмены обвязки игнорируются git.
printf 'gradlew\ncalls.log\ndev/tools/quick-check.sh\n' > "$repo/.gitignore"
echo '<resources/>' > "$repo/app/src/main/res/values/strings.xml"
echo 'class BudgetViewModel' > "$repo/$pkg/ui/screens/budget/BudgetViewModel.kt"
echo 'class BudgetViewModelTest' > "$repo/$tst/ui/screens/budget/BudgetViewModelTest.kt"
echo 'object AppMigrations' > "$repo/$pkg/data/local/db/AppDatabase.kt"
echo '{}' > "$repo/app/schemas/ru.procoins.reborn.data.local.db.AppDatabase/3.json"
echo '' > "$repo/app/proguard-rules.pro"
echo '[versions]' > "$repo/gradle/libs.versions.toml"
echo 'placebo' > "$repo/dev/tools/placebo.txt"
git -C "$repo" add -A
git -C "$repo" commit -q -m "dev: #0 база"
git -C "$repo" tag base

printf '#!/bin/sh\necho gradlew "$@" >> calls.log\n' > "$repo/gradlew"
printf '#!/bin/sh\necho quick-check "$@" >> calls.log\n' > "$repo/dev/tools/quick-check.sh"

pass=0; fail=0
has() { # $1 файл вывода, $2.. — обязательные подстроки
    f=$1; shift
    for p in "$@"; do
        if grep -qF -- "$p" "$f"; then pass=$((pass + 1)); else
            echo "ОТКАЗ: в выводе нет: $p"; sed -n '1,20p' "$f"; fail=$((fail + 1))
        fi
    done
}
lacks() { # $1 файл вывода, $2.. — запрещённые подстроки
    f=$1; shift
    for p in "$@"; do
        if grep -qF -- "$p" "$f"; then echo "ОТКАЗ: в выводе лишнее: $p"; fail=$((fail + 1)); else pass=$((pass + 1)); fi
    done
}
rc=0
run_sh() { (cd "$repo" && sh "$cc" "$@" >"$tmp/out" 2>&1); rc=$?; }
ok_rc() {
    if [ "$rc" -eq "$1" ]; then pass=$((pass + 1)); else
        echo "ОТКАЗ: код выхода $rc, ожидался $1"; sed -n '1,20p' "$tmp/out"; fail=$((fail + 1))
    fi
}
commit() {
    git -C "$repo" add -A
    git -C "$repo" commit -q -m "dev: #0 шаг"
    git -C "$repo" tag -f base >/dev/null
}
save() { cp "$tmp/out" "$tmp/sh-$1"; }
parity() { # $1 — имя: план .ps1 обязан совпасть с планом .sh (если есть pwsh)
    command -v pwsh >/dev/null 2>&1 || return 0
    (cd "$repo" && pwsh -NoProfile -File "$cc_ps1" -Base base -DryRun >"$tmp/ps-$1" 2>&1)
    tr -d '\r' < "$tmp/ps-$1" > "$tmp/ps-$1.n"
    if diff -u "$tmp/sh-$1" "$tmp/ps-$1.n" >"$tmp/ps-diff"; then pass=$((pass + 1)); else
        echo "ОТКАЗ: план .ps1 разошёлся с .sh ($1)"; sed -n '1,30p' "$tmp/ps-diff"; fail=$((fail + 1))
    fi
}

# 1. Только правка строк -> checkRules.
echo '<resources/><!-- x -->' >> "$repo/app/src/main/res/values/strings.xml"
run_sh base --dry-run; ok_rc 0; save rules; parity rules
has "$tmp/out" "1 checkRules: app/src/main/res/values/strings.xml" "chosen contour: 1 checkRules" "command: ./gradlew checkRules" "(dry-run: nothing was executed)"
lacks "$tmp/out" "2 quick-check --tests:"
commit

# 2. Правка ViewModel -> quick-check --tests с существующим тестом.
echo '// v2' >> "$repo/$pkg/ui/screens/budget/BudgetViewModel.kt"
run_sh base --dry-run; ok_rc 0; save vm; parity vm
has "$tmp/out" "chosen contour: 2 quick-check --tests" "BudgetViewModel.kt (test: ru.procoins.reborn.ui.screens.budget.BudgetViewModelTest)" "command: dev/tools/quick-check.sh --tests ru.procoins.reborn.ui.screens.budget.BudgetViewModelTest"
commit

# 3. Правка миграции Room -> assembleRelease.
echo '// v1->v2' >> "$repo/$pkg/data/local/db/AppDatabase.kt"
echo '{}' > "$repo/app/schemas/ru.procoins.reborn.data.local.db.AppDatabase/4.json"
run_sh base --dry-run; ok_rc 0; save mig; parity mig
has "$tmp/out" "3 assembleRelease: " "chosen contour: 3 assembleRelease" "command: ./gradlew :app:assembleRelease"
commit

# 4. Смешанный дифф (строки + ViewModel) -> самый широкий из затронутых.
echo '<!-- y -->' >> "$repo/app/src/main/res/values/strings.xml"
echo '// v3' >> "$repo/$pkg/ui/screens/budget/BudgetViewModel.kt"
run_sh base --dry-run; ok_rc 0; save mixed; parity mixed
has "$tmp/out" "1 checkRules: app/src/main/res/values/strings.xml" "chosen contour: 2 quick-check --tests"
lacks "$tmp/out" "chosen contour: 1 checkRules"
commit

# 5. Смешанный с миграцией -> assembleRelease.
echo '// v4' >> "$repo/$pkg/data/local/db/AppDatabase.kt"
run_sh base --dry-run; ok_rc 0; save mixed2; parity mixed2
has "$tmp/out" "chosen contour: 3 assembleRelease"
lacks "$tmp/out" "chosen contour: 2 quick-check --tests"
commit

# 6. Только пути вне §10 -> ничего не запускается.
echo 'placebo2' >> "$repo/dev/tools/placebo.txt"
run_sh base --dry-run; ok_rc 0; save outside; parity outside
has "$tmp/out" "0 outside contour: dev/tools/placebo.txt" "nothing to run: no contour from AGENTS.md section 10 matches the diff"
lacks "$tmp/out" "command: "
commit

# 6b. Правка механики проверок -> checkRules (он тянет все самотесты).
mkdir -p "$repo/dev/checks"
echo '// rules' > "$repo/dev/checks/root-checks.gradle.kts"
run_sh base --dry-run; ok_rc 0; save checks; parity checks
has "$tmp/out" "1 checkRules: dev/checks/root-checks.gradle.kts" "chosen contour: 1 checkRules"
lacks "$tmp/out" "0 outside contour:"
commit

# 7. Незакоммиченный новый файл виден (git ls-files --others).
echo 'class NewWidget' > "$repo/$pkg/ui/screens/budget/NewWidget.kt"
run_sh base --dry-run; ok_rc 0; save untracked; parity untracked
has "$tmp/out" "NewWidget.kt (no test)" "chosen contour: 2 quick-check --tests" "command: dev/tools/quick-check.sh"
rm "$repo/$pkg/ui/screens/budget/NewWidget.kt"

# 8. Пустой дифф против base.
run_sh base --dry-run; ok_rc 0
has "$tmp/out" "is empty, nothing to run"

# 9. Несуществующий base -> код 2 и сообщение.
run_sh no-such-ref --dry-run; ok_rc 2
has "$tmp/out" "no such ref: no-such-ref"

# 10-12. Не-dry запуск зовёт нужную обвязку (подмены пишут в calls.log).
echo '<!-- r1 -->' >> "$repo/app/src/main/res/values/strings.xml"
: > "$repo/calls.log"
(cd "$repo" && sh "$cc" base >"$tmp/out" 2>&1)
has "$repo/calls.log" "gradlew checkRules --console=plain"
lacks "$repo/calls.log" "quick-check"
git -C "$repo" checkout -- app/src/main/res/values/strings.xml
echo '// r2' >> "$repo/$pkg/ui/screens/budget/BudgetViewModel.kt"
: > "$repo/calls.log"
(cd "$repo" && sh "$cc" base >"$tmp/out" 2>&1)
has "$repo/calls.log" "quick-check --tests ru.procoins.reborn.ui.screens.budget.BudgetViewModelTest"
lacks "$repo/calls.log" "gradlew"
git -C "$repo" checkout -- "$pkg/ui/screens/budget/BudgetViewModel.kt"
echo '// r3' >> "$repo/$pkg/data/local/db/AppDatabase.kt"
: > "$repo/calls.log"
(cd "$repo" && sh "$cc" base >"$tmp/out" 2>&1)
has "$repo/calls.log" "gradlew :app:assembleRelease --console=plain"

echo "check-contour-selftest: pass=$pass fail=$fail"
[ "$fail" = 0 ]
