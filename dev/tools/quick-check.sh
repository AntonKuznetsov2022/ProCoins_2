#!/bin/sh
# Fast contour for a small change on Linux/macOS: rules, resources and Kotlin compilation.
# The rules live once in the Gradle task `checkRules`; this is only a wrapper.
#
#   dev/tools/quick-check.sh
#   dev/tools/quick-check.sh --tests "ru.procoins.reborn.domain.model.LedgerMathTest"
set -eu

root=$(CDPATH= cd -- "$(dirname -- "$0")/../.." && pwd)

tasks="checkRules :app:processDebugResources :app:compileDebugKotlin"
if [ "$#" -gt 0 ]; then
    tasks="$tasks :app:testDebugUnitTest"
fi

# shellcheck disable=SC2086  # tasks перечислены через пробел намеренно
exec sh "$root/gradlew" $tasks "$@" --console=plain
