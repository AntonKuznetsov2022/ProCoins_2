<#
.SYNOPSIS
    Checks the mechanical project rules of GoPinkMoney (AGENTS.md sections 5-9).

.DESCRIPTION
    Thin Windows wrapper: the rules themselves live once in the Gradle task `checkRules`
    (dev/checks/root-checks.gradle.kts), so Windows and Linux give the same verdict. On Linux use
    dev/tools/check-rules.sh or `./gradlew checkRules`.

.EXAMPLE
    powershell -NoProfile -ExecutionPolicy Bypass -File .\dev\tools\check-rules.ps1
#>
[CmdletBinding()]
param()

$ErrorActionPreference = 'Stop'

$root = Split-Path -Parent (Split-Path -Parent $PSScriptRoot)

Push-Location $root
try {
    & (Join-Path $root 'gradlew.bat') checkRules --console=plain
    exit $LASTEXITCODE
} finally {
    Pop-Location
}
