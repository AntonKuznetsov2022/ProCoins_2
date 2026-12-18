# Copy/paste audit over Kotlin sources with PMD CPD (token-based clone detection).
#
# Difference from scan-ui-duplication.ps1: that scanner knows a fixed list of shared units and
# runs on every edit; CPD finds copies nobody has described yet. It is an audit, not an edit hook
# (~30 s per run). Each real cluster it finds is either extracted (rule of three) or, when it is
# a copy of an existing shared unit, encoded as a signature in scan-ui-duplication.ps1 so the
# next copy is caught live.
#
# PMD is pinned (version + SHA256) and cached outside the repo in %LOCALAPPDATA%\pmd; the first
# run downloads ~135 MB. Requires `java` on PATH.
# Report: app/build/reports/cpd/cpd.csv (columns: lines,tokens,occurrences,{line,file}...).
#
# CLI:  [-MinTokens 75] [-Top 30] [-SourceDir app/src/main/java] [-Exclude <rel paths>] [-FailOnHits]
# Exit: 0 = done (hits are a report, not a failure), 1 = hits with -FailOnHits, 2 = tool error.
#
# ASCII only (Windows PowerShell reads .ps1 as ANSI).
param(
    [int]$MinTokens = 75,
    [int]$Top = 30,
    [string]$SourceDir = 'app/src/main/java',
    [string[]]$Exclude = @(),
    [switch]$FailOnHits
)

$ErrorActionPreference = "Stop"
. (Join-Path $PSScriptRoot "lib\common.ps1")

$PmdVersion = '7.30.0'
$PmdSha256 = '14FBF34DBCB51E895E27C33898CD6D7E9D028B1CC22AE23A5E8B100F7538446E'

# Repo-relative path -> reason. Same policy as the scan-ui-duplication allowlist: the reason must
# be a structural fact, not "too many hits". Example (generated icon vectors are data, not logic):
#   'app/src/main/java/com/example/app/ui/icons/GeneratedIcons.kt' = 'generated vector icon paths'
$CpdExclude = @{}

function Get-PmdLauncher {
    $cache = Join-Path $env:LOCALAPPDATA 'pmd'
    $launcher = Join-Path $cache "pmd-bin-$PmdVersion\bin\pmd.bat"
    if (Test-Path -LiteralPath $launcher) { return $launcher }
    New-Item -ItemType Directory -Force $cache | Out-Null
    $zip = Join-Path $cache "pmd-dist-$PmdVersion-bin.zip"
    if (-not (Test-Path -LiteralPath $zip)) {
        $url = "https://github.com/pmd/pmd/releases/download/pmd_releases%2F$PmdVersion/pmd-dist-$PmdVersion-bin.zip"
        Write-Output "Downloading PMD $PmdVersion (~135 MB) to $cache ..."
        $ProgressPreference = 'SilentlyContinue'
        Invoke-WebRequest -Uri $url -OutFile $zip -TimeoutSec 600
    }
    $hash = (Get-FileHash -LiteralPath $zip -Algorithm SHA256).Hash
    if ($hash -ne $PmdSha256) {
        Remove-Item -LiteralPath $zip -Force
        throw "PMD archive SHA256 mismatch: got $hash, expected $PmdSha256 (archive deleted)"
    }
    Expand-Archive -LiteralPath $zip -DestinationPath $cache -Force
    return $launcher
}

try {
    if (-not (Get-Command java -ErrorAction SilentlyContinue)) { throw "java is not on PATH" }
    $pmd = Get-PmdLauncher
} catch {
    Write-Output "scan-cpd: $($_.Exception.Message)"
    exit 2
}

$root = Get-RepoRoot
Set-Location $root
$reportDir = Join-Path $root 'app\build\reports\cpd'
New-Item -ItemType Directory -Force $reportDir | Out-Null
$report = Join-Path $reportDir 'cpd.csv'

$cpdArgs = @(
    'cpd', '--minimum-tokens', $MinTokens, '-l', 'kotlin',
    # Without it PMD reads sources in the ANSI codepage and non-ASCII KDoc turns into mojibake.
    '-e', 'UTF-8',
    '-d', $SourceDir, '-f', 'csv', '-r', $report,
    '--no-fail-on-violation'
)
$allExcludes = @()
if ($CpdExclude) { $allExcludes += $CpdExclude.Keys }
if ($Exclude) { $allExcludes += $Exclude }
foreach ($p in $allExcludes) { $cpdArgs += @('--exclude', $p) }

$ErrorActionPreference = "Continue"
$log = & $pmd @cpdArgs 2>&1
if ($LASTEXITCODE -ne 0 -or -not (Test-Path -LiteralPath $report)) {
    $log | ForEach-Object { Write-Output $_ }
    Write-Output "scan-cpd: PMD exited with $LASTEXITCODE"
    exit 2
}

# Ranked by duplicated tokens (tokens x extra copies): a 3-way clone outweighs a 2-way one.
$clusters = @(Get-Content -LiteralPath $report -Encoding UTF8 | Select-Object -Skip 1 | Where-Object { $_ } | ForEach-Object {
    $c = @($_.Split(',') | ForEach-Object { $_.Trim('"') })
    $occ = [int]$c[2]
    $locs = for ($i = 0; $i -lt $occ; $i++) { "$(Get-Rel $c[4 + 2 * $i]):$($c[3 + 2 * $i])" }
    [pscustomobject]@{
        Score = [int]$c[1] * ($occ - 1)
        Text  = "$($c[1]) tokens, $($c[0]) lines x$occ`n    " + ($locs -join "`n    ")
    }
} | Sort-Object Score -Descending)

if ($clusters.Count -eq 0) {
    Write-Output "scan-cpd: no clones >= $MinTokens tokens"
    exit 0
}
$clusters | Select-Object -First $Top | ForEach-Object { Write-Output $_.Text }
Write-Output "scan-cpd: $($clusters.Count) cluster(s) >= $MinTokens tokens; report $report"
if ($FailOnHits) { exit 1 }
exit 0
