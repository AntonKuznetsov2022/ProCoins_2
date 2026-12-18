#!/bin/sh
# Mechanical project rules (AGENTS.md sections 5-9) on Linux/macOS.
# The rules live once in the Gradle task `checkRules`; this is only a wrapper.
#
#   dev/tools/check-rules.sh
#   dev/tools/check-rules.sh --path app/src/main/java/.../Foo.kt
set -eu

root=$(CDPATH= cd -- "$(dirname -- "$0")/../.." && pwd)
path=
while [ $# -gt 0 ]; do
    case "$1" in
        --path)
            path=$2
            shift 2
            continue
            ;;
        --path=*)
            path=${1#--path=}
            shift
            continue
            ;;
    esac
    break
done

if [ -n "$path" ]; then
    exec sh "$root/gradlew" checkRules -PrulesPath="$path" --console=plain "$@"
fi
exec sh "$root/gradlew" checkRules --console=plain "$@"
