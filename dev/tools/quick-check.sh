#!/bin/sh
# Fast contour for a small change on Linux/macOS: rules, resources and Kotlin compilation.
# The rules live once in the Gradle task `checkRules`; this is only a wrapper.
#
#   dev/tools/quick-check.sh
#   dev/tools/quick-check.sh --tests "ru.procoins.reborn.domain.model.LedgerMathTest"
set -eu

root=$(CDPATH= cd -- "$(dirname -- "$0")/../.." && pwd)

tasks="checkRules :app:processDebugResources :app:compileDebugKotlin"
# Тесты — только под --tests; остальные аргументы (--offline и т. п.) уходят в Gradle как есть.
for arg in "$@"; do
    case $arg in
        --tests|--tests=*) tasks="$tasks :app:testDebugUnitTest"; break ;;
    esac
done

# shellcheck disable=SC2086  # tasks перечислены через пробел намеренно
exec sh "$root/gradlew" $tasks "$@" --console=plain
