<#
.SYNOPSIS
    Check contour by diff (AGENTS.md section 10): plan and run without guesswork.

.DESCRIPTION
    Windows mirror of dev/tools/check-contour.sh: same plan, same verdict on Windows
    and Linux (AGENTS.md section 2). The plan prints canonical section 10 commands;
    the run uses gradlew.bat and dev/tools/quick-check.ps1. No regular expressions:
    the mechanical rules live once in Gradle. Plan parity with the .sh wrapper is
    checked by dev/tools/check-contour-selftest.sh when pwsh is available (CI).

.EXAMPLE
    powershell -NoProfile -ExecutionPolicy Bypass -File .\dev\tools\check-contour.ps1 -DryRun
#>
[CmdletBinding()]
param(
    [string]$Base = 'origin/main',
    [switch]$DryRun
)

$ErrorActionPreference = 'Stop'
function Write-Stderr([string]$message) { [Console]::Error.WriteLine($message) }

git rev-parse --show-toplevel *> $null
if ($LASTEXITCODE -ne 0) { Write-Stderr 'check-contour: run inside the project git repository'; exit 2 }
$root = @(git rev-parse --show-toplevel)[0].Trim()
git -C $root rev-parse --verify --quiet "$Base^{commit}" *> $null
if ($LASTEXITCODE -ne 0) { Write-Stderr "check-contour: no such ref: $Base"; exit 2 }

$raw = @(git -C $root diff --name-only $Base) + @(git -C $root ls-files --others --exclude-standard)
$files = @($raw | Where-Object { $_ } | Select-Object -Unique)
[System.Array]::Sort($files, [System.StringComparer]::Ordinal)
if ($files.Count -eq 0) { Write-Output "check-contour: diff against $Base is empty, nothing to run"; exit 0 }
$testKt = @(git -C $root ls-files -- app/src/test | Where-Object { $_ -like '*.kt' })

$rules = @(); $quick = @(); $release = @(); $other = @()
foreach ($f in $files) {
    if ($f -like 'app/proguard-rules.pro' -or $f -like 'gradle/libs.versions.toml' -or
        $f -like 'app/schemas/*' -or $f -like '*Migration*.kt' -or $f -like '*/data/local/db/AppDatabase.kt') {
        $release += $f
    } elseif ($f -like 'app/src/*.kt') { $quick += $f }
    elseif ($f -like 'dev/checks/*' -or $f -like '*.md' -or $f -like '*/strings.xml' -or $f -like '*/dimens.xml') { $rules += $f }
    else { $other += $f }
}

function Get-Fqcn([string]$path) {
    $prefix = 'app/src/test/java/'
    if ($path.StartsWith($prefix)) { $path = $path.Substring($prefix.Length) }
    if ($path.EndsWith('.kt')) { $path = $path.Substring(0, $path.Length - 3) }
    $path.Replace('/', '.')
}
$quickPlan = @(); $tests = @()
foreach ($f in $quick) {
    if ($f -like 'app/src/test/java/*.kt') {
        $fq = Get-Fqcn $f
        $quickPlan += "$f (test: $fq)"; $tests += $fq
    } else {
        $name = [System.IO.Path]::GetFileNameWithoutExtension($f)
        $found = @()
        foreach ($t in $testKt) {
            $b = Split-Path -Leaf $t
            if ($b -eq "${name}Test.kt" -or $b -like "${name}*Test.kt") { $found += Get-Fqcn $t }
        }
        $found = @($found | Select-Object -Unique)
        [System.Array]::Sort($found, [System.StringComparer]::Ordinal)
        if ($found.Count -gt 0) { $quickPlan += "$f (test: $($found -join ', '))"; $tests += $found }
        else { $quickPlan += "$f (no test)" }
    }
}
$tests = @($tests | Select-Object -Unique)
[System.Array]::Sort($tests, [System.StringComparer]::Ordinal)

if ($release.Count -gt 0) { $choice = '3 assembleRelease' }
elseif ($quick.Count -gt 0) { $choice = '2 quick-check --tests' }
elseif ($rules.Count -gt 0) { $choice = '1 checkRules' }
else { $choice = '' }

Write-Output "check-contour: base=$Base, files=$($files.Count)"
if ($rules.Count -gt 0) { Write-Output ('1 checkRules: ' + ($rules -join ', ')) }
if ($quick.Count -gt 0) { Write-Output ('2 quick-check --tests: ' + ($quickPlan -join ', ')) }
if ($release.Count -gt 0) { Write-Output ('3 assembleRelease: ' + ($release -join ', ')) }
if ($other.Count -gt 0) { Write-Output ('0 outside contour: ' + ($other -join ', ')) }
if (-not $choice) {
    Write-Output 'nothing to run: no contour from AGENTS.md section 10 matches the diff'
    exit 0
}
Write-Output "chosen contour: $choice"

$command = ''
if ($choice -like '1*') { $command = './gradlew checkRules' }
elseif ($choice -like '2*') {
    $command = 'dev/tools/quick-check.sh'
    foreach ($t in $tests) { $command = "$command --tests $t" }
} else { $command = './gradlew :app:assembleRelease' }
Write-Output "command: $command"
if ($DryRun) { Write-Output '(dry-run: nothing was executed)'; exit 0 }

Push-Location $root
try {
    if ($choice -like '1*') { & (Join-Path $root 'gradlew.bat') checkRules --console=plain }
    elseif ($choice -like '2*') {
        $quickCheck = Join-Path $root 'dev/tools/quick-check.ps1'
        if ($tests.Count -gt 0) { & $quickCheck -Tests $tests } else { & $quickCheck }
    } else { & (Join-Path $root 'gradlew.bat') :app:assembleRelease --console=plain }
    if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }
} finally {
    Pop-Location
}
