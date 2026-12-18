<#
.SYNOPSIS
    Fast contour for a small change: mechanical rules, resources and Kotlin compilation.

.DESCRIPTION
    Thin Windows wrapper around the Gradle tasks. The rules live in `checkRules`
    (dev/checks/root-checks.gradle.kts); this script adds the resource and Kotlin stages and, optionally,
    the unit tests for the classes the change touched.

    Stages:
      1. checkRules                              (AGENTS.md sections 5-9)
      2. :app:processDebugResources              (resources and XML are valid)
      3. :app:compileDebugKotlin                 (allWarningsAsErrors, KSP/Room included)
      4. :app:testDebugUnitTest -Tests ...       (skipped by default)

    Gradle writes to ~/.gradle (Windows: %USERPROFILE%\.gradle), outside the project: in the
    DSH sandbox the run needs full disk access.

.PARAMETER Tests
    Fully qualified test classes or patterns for the unit-test stage.

.EXAMPLE
    powershell -NoProfile -ExecutionPolicy Bypass -File .\dev\tools\quick-check.ps1

.EXAMPLE
    powershell -NoProfile -ExecutionPolicy Bypass -File .\dev\tools\quick-check.ps1 -Tests "ru.procoins.reborn.domain.model.LedgerMathTest"
#>
[CmdletBinding()]
param(
    [string[]]$Tests = @()
)

$ErrorActionPreference = 'Stop'

$root = Split-Path -Parent (Split-Path -Parent $PSScriptRoot)
$watch = [System.Diagnostics.Stopwatch]::StartNew()

$gradleTasks = @('checkRules', ':app:processDebugResources', ':app:compileDebugKotlin')
if ($Tests.Count -gt 0) {
    $gradleTasks += ':app:testDebugUnitTest'
    foreach ($pattern in $Tests) { $gradleTasks += @('--tests', $pattern) }
}

Push-Location $root
try {
    & (Join-Path $root 'gradlew.bat') @gradleTasks '--console=plain'
    if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }
} finally {
    Pop-Location
}

$watch.Stop()
('quick-check: ok in {0:N0} s' -f $watch.Elapsed.TotalSeconds)
