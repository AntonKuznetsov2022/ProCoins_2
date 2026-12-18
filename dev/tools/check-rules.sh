#!/bin/sh
# Mechanical project rules (AGENTS.md sections 5-9) on Linux/macOS.
# The rules live once in the Gradle task `checkRules`; this is only a wrapper.
set -eu

root=$(CDPATH= cd -- "$(dirname -- "$0")/../.." && pwd)
exec sh "$root/gradlew" checkRules --console=plain "$@"
