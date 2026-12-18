# Self-test for scan-ui-duplication.ps1. Run after touching any signature or the normaliser:
#   powershell -NoProfile -ExecutionPolicy Bypass -File .cursor/hooks/test-scan-ui-duplication.ps1
#
# Checks:
#  1. every fixture in dev/checks/fixtures/ui-duplication/ yields exactly the signature ids on its first line
#     (`// expect: <id>[,<id>]` or `// expect: none`);
#  2. every signature has at least one positive fixture - an unpinned regex can rot silently;
#  3. every allowlisted path exists - a moved file turns its allowlist entry into a dead exemption
#     and the shared unit's new location is no longer exempt.
# Fixtures are `.kt.txt` so neither Gradle nor the edit hook treat them as app code.
# ProCoins: the signatures table is already filled - keep it in sync with dupSignatures in
# dev/checks/root-checks.gradle.kts (same ids, same regexes, same allowlists).
#
# ASCII only (Windows PowerShell reads .ps1 as ANSI).

$ErrorActionPreference = "Continue"
. (Join-Path $PSScriptRoot "scan-ui-duplication.ps1")

$failures = @()
# ProCoins: canonical fixtures live in dev/checks/fixtures/ui-duplication and are shared
# with the Gradle self-test (checkDuplicationSignatures) - one fixture set, two runners.
$fixtureDir = Join-Path (Get-RepoRoot) "dev\checks\fixtures\ui-duplication"
$fixtures = @()
if (Test-Path -LiteralPath $fixtureDir) {
    $fixtures = @(Get-ChildItem -LiteralPath $fixtureDir -Filter *.kt.txt | Sort-Object Name)
}
$covered = @{}

foreach ($f in $fixtures) {
    $text = Get-Content -LiteralPath $f.FullName -Raw -Encoding UTF8
    if ($text -notmatch '^\s*//\s*expect:\s*([\w,\- ]+)') {
        $failures += "$($f.Name): first line must be '// expect: <id>[,<id>]' or '// expect: none'"
        continue
    }
    $expected = @($Matches[1].Split(',') | ForEach-Object { $_.Trim() } | Where-Object { $_ -and $_ -ne 'none' } | Sort-Object)
    $hits = @(Scan-UiDuplicationText $f.Name "fixtures/$($f.Name)" $text | Where-Object { $_ })
    $actual = @($hits | ForEach-Object { if ($_ -match ' - \[([\w\-]+)\] ') { $Matches[1] } } | Sort-Object)
    foreach ($id in $actual) { $covered[$id] = $true }
    if (($expected -join ',') -ne ($actual -join ',')) {
        $failures += "$($f.Name): expected [$($expected -join ',')] got [$($actual -join ',')]"
        $hits | ForEach-Object { $failures += "    $_" }
    }
}

foreach ($sig in $script:DuplicateSignatures) {
    if (-not $covered.ContainsKey($sig.Id)) {
        $failures += "signature '$($sig.Id)' has no positive fixture"
    }
    if ($sig.Allow) {
        foreach ($p in $sig.Allow.Keys) {
            if (-not (Test-Path -LiteralPath (Join-Path (Get-RepoRoot) $p))) {
                $failures += "signature '$($sig.Id)' allowlists a missing file: $p"
            }
        }
    }
}

if ($failures.Count -gt 0) {
    $failures | ForEach-Object { Write-Output $_ }
    Write-Output "FAIL ($($failures.Count) problem(s), $($fixtures.Count) fixture(s))"
    exit 1
}
Write-Output "OK ($($fixtures.Count) fixtures, $($script:DuplicateSignatures.Count) signatures)"
exit 0
