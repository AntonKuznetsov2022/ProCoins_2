# Duplication gate for Windows: thin wrapper over the Gradle task scanUiDuplication.
#
# The engine and the only signature table live once in Gradle and
# dev/checks/ui-duplication-signatures.json (AGENTS.md section 2), so Windows and Linux give the
# same verdict. Signature self-test: `gradlew.bat checkDuplicationSignatures`.
# Linux twin: dev/tools/scan-ui-duplication.sh.
#
# ASCII only. Windows PowerShell reads .ps1 as the ANSI codepage.
#
# CLI:  -GitDiff  |  -All (default)  |  -Path <file>[,<file>...]
param(
    [switch]$GitDiff,
    [switch]$All,
    [string[]]$Path
)

$ErrorActionPreference = "Stop"
. (Join-Path $PSScriptRoot "lib\common.ps1")

$root = Get-RepoRoot
$gradlew = Join-Path $root "gradlew.bat"
Push-Location $root
try {
    if ($Path -and -not $GitDiff -and -not $All) {
        $code = 0
        foreach ($p in (Split-Targets $Path)) {
            & $gradlew scanUiDuplication "-PdupPath=$p" --console=plain
            if ($LASTEXITCODE -ne 0) { $code = $LASTEXITCODE }
        }
        exit $code
    }
    if ($GitDiff) { & $gradlew scanUiDuplication -PdupGitDiff --console=plain }
    else { & $gradlew scanUiDuplication --console=plain }
    exit $LASTEXITCODE
} finally {
    Pop-Location
}
