# DSH PostToolUse (write|edit|apply_patch): inject shared-UI-clone hits as additionalContext.
# This is the minimal hook for the duplication kit only; if your app already has a combined
# postToolUse hook (e.g. flag-banned-on-edit.ps1), dot-source scan-ui-duplication.ps1 there and
# call Scan-UiDuplicationFiles @($relNorm) instead of wiring this file.
#
# ASCII only (Windows PowerShell reads .ps1 as ANSI).

$ErrorActionPreference = "Continue"
. (Join-Path $PSScriptRoot "lib\common.ps1")

function Get-PathFromPayload($payload) {
    foreach ($name in @('file_path', 'path', 'filePath')) {
        $v = $payload.$name
        if ($v) { return [string]$v }
    }
    $ti = $payload.tool_input
    if ($ti) {
        foreach ($name in @('path', 'file_path', 'target_file')) {
            $v = $ti.$name
            if ($v) { return [string]$v }
        }
    }
    return $null
}

# Returns @(firstLine, lastLine) of the StrReplace new_string in the edited file, or $null when the
# whole file should be judged (Write, replace_all, or the text cannot be located).
function Get-EditedLineRange($payload, [string]$rel) {
    $ti = $payload.tool_input
    if (-not $ti) { return $null }
    $new = [string]$ti.new_string
    if ([string]::IsNullOrEmpty($new) -or $ti.replace_all) { return $null }
    $full = if ([System.IO.Path]::IsPathRooted($rel)) { $rel } else { Join-Path (Get-Location).Path $rel }
    if (-not (Test-Path -LiteralPath $full)) { return $null }
    $text = (Get-Content -LiteralPath $full -Raw -ErrorAction SilentlyContinue) -replace "`r`n", "`n"
    $new = $new -replace "`r`n", "`n"
    $idx = $text.IndexOf($new, [System.StringComparison]::Ordinal)
    if ($idx -lt 0) { return $null }
    $start = ($text.Substring(0, $idx).Split("`n")).Count
    $end = $start + ($new.TrimEnd("`n").Split("`n")).Count - 1
    return @($start, $end)
}

$payload = Read-HookPayload
if (-not $payload) {
    Write-HookJson @{}
    exit 0
}

$rel = Get-PathFromPayload $payload
if ([string]::IsNullOrWhiteSpace($rel)) {
    Write-HookJson @{}
    exit 0
}

Set-Location (Get-RepoRoot)

$relNorm = $rel -replace '\\', '/'
if ($relNorm -notmatch '\.kt$') {
    Write-HookJson @{}
    exit 0
}

. (Join-Path $PSScriptRoot "scan-ui-duplication.ps1")
$hits = @(Scan-UiDuplicationFiles @($relNorm))

# A StrReplace is judged by the lines it inserted: legacy hits elsewhere in the file are not this
# edit's fault. Per-function duplication hits (`(fun X)`) are never range-filtered: the edit that
# completes a cloned shell may touch any line of it.
$range = Get-EditedLineRange $payload $relNorm
if ($range) {
    $hits = @($hits | Where-Object {
        if ($_ -match ':(\d+) - ') {
            $n = [int]$Matches[1]
            return ($n -ge $range[0] -and $n -le $range[1])
        }
        return $true
    })
}

if ($hits.Count -eq 0) {
    Write-HookJson @{}
    exit 0
}

$shown = $hits
if ($shown.Count -gt 12) {
    $shown = $hits[0..11]
    $shown += "(truncated, $($hits.Count) hits total)"
}
$msg = "Shared UI component rebuilt by hand (duplication gate). Use the shared unit:"
$msg += "`n" + ($shown -join "`n")
if ($msg.Length -gt 2000) {
    $msg = $msg.Substring(0, 2000)
}
Write-HookJson @{
    hookSpecificOutput = @{
        hookEventName = "PostToolUse"
        additionalContext = $msg
    }
}
exit 0
