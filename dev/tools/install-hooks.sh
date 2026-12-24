#!/bin/sh
# Включает гит-хуки репозитория: git config core.hooksPath dev/githooks.
# Запуск из любого каталога внутри клона: dev/tools/install-hooks.sh (dev/README.md).
set -eu

top=$(git rev-parse --show-toplevel)
git -C "$top" config core.hooksPath dev/githooks
echo "Гит-хуки включены: core.hooksPath = dev/githooks ($top/dev/githooks)"
