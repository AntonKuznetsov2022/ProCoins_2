#!/bin/sh
# Дубли-гейт на Linux. Движок — Gradle (scanUiDuplication), таблица сигнатур одна:
# dev/checks/ui-duplication-signatures.json. PowerShell-копия лежит в .dsh/hooks
# и читает тот же файл; на этой машине PowerShell нет.
set -eu

root=$(CDPATH= cd -- "$(dirname -- "$0")/../.." && pwd)
path=
gitdiff=
while [ $# -gt 0 ]; do
    case "$1" in
        --git-diff) gitdiff=1 ;;
        --path)
            path=$2
            shift
            ;;
        *) path=$1 ;;
    esac
    shift
done

cd "$root"
if [ -n "$path" ]; then
    exec ./gradlew scanUiDuplication -PdupPath="$path" --console=plain
fi
if [ -n "$gitdiff" ]; then
    exec ./gradlew scanUiDuplication -PdupGitDiff --console=plain
fi
exec ./gradlew scanUiDuplication --console=plain
