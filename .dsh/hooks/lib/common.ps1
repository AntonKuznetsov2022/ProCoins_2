# Shared helpers for .dsh/hooks scripts. Dot-source only:
#   . (Join-Path $PSScriptRoot "lib\common.ps1")
# The scripts rely on it being at `<repo>/.dsh/hooks/lib/common.ps1` (three levels below the
# repo root). The rules themselves live in Gradle (AGENTS.md section 2), not here.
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

# CLI target list: `-File` hands `-Path a.kt,b.kt` over as ONE string, so split on commas.
function Split-Targets($targets) {
    return @($targets | ForEach-Object { $_ -split ',' } | Where-Object { $_ })
}
