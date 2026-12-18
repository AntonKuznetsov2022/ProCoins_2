# Shared helpers for .cursor/hooks scripts. Dot-source only:
#   . (Join-Path $PSScriptRoot "lib\common.ps1")
# Copy this file together with the scanners; the scripts rely on it being at
# `<repo>/.cursor/hooks/lib/common.ps1` (three levels below the repo root).
#
# ASCII only: Windows PowerShell reads .ps1 as the ANSI codepage.

function Get-RepoRoot {
    return (Resolve-Path (Join-Path $PSScriptRoot "..\..\..")).Path
}

function Write-HookJson([hashtable]$obj) {
    $obj | ConvertTo-Json -Compress -Depth 5
}

# Hook payload from stdin, or $null when stdin is empty or not JSON.
function Read-HookPayload {
    $inputJson = [Console]::In.ReadToEnd()
    if ([string]::IsNullOrWhiteSpace($inputJson)) { return $null }
    try { return ($inputJson | ConvertFrom-Json) } catch { return $null }
}

# Repo-relative path with forward slashes. Scripts run from the repo root.
function Get-Rel([string]$full) {
    $root = (Get-Location).Path
    $p = $full
    if ($p.StartsWith($root, [System.StringComparison]::OrdinalIgnoreCase)) {
        $p = $p.Substring($root.Length).TrimStart('\', '/')
    }
    return ($p -replace '\\', '/')
}

# Files under $under that differ from HEAD (worktree or index) or are new and untracked, filtered
# by extension regex. `git diff` never lists untracked files, and a new screen is exactly where a
# fresh copy of a shared unit appears.
function Get-ChangedFiles([string]$under, [string]$extRe) {
    $raw = @(git diff --name-only HEAD -- $under 2>$null)
    $raw += @(git diff --cached --name-only -- $under 2>$null)
    $raw += @(git ls-files --others --exclude-standard -- $under 2>$null)
    $raw | Where-Object { $_ -match $extRe } | Sort-Object -Unique
}

function Test-IsProdKotlin([string]$rel) {
    $n = $rel -replace '\\', '/'
    if ($n -notmatch '\.kt$') { return $false }
    if ($n -match '/(test|androidTest)/') { return $false }
    return $n -match '/src/main/' -or $n -match '^app/src/main/'
}

# CLI target list: `-File` hands `-Path a.kt,b.kt` over as ONE string, so split on commas.
function Split-Targets($targets) {
    return @($targets | ForEach-Object { $_ -split ',' } | Where-Object { $_ })
}

# CLI tail of the line scanners: print hits, exit 1 when there are any.
function Exit-WithHits($hits) {
    $real = @($hits | Where-Object { $_ })
    if ($real.Count -gt 0) {
        $real | ForEach-Object { Write-Output $_ }
        exit 1
    }
    exit 0
}
