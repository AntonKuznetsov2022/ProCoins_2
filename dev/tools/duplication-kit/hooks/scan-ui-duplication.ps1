# Scan Compose/Kotlin UI for hand-assembled copies of an existing shared component.
#
# What this is: a **clone-signature scanner**, not a generic diff tool. Each signature describes
# a shape that already has a canonical implementation in your app (a shared screen shell, a
# shared insets modifier, a label+field slot, ...). A hit means "that shared unit already
# exists - use it". Unknown copy/paste is found by the CPD audit (`scan-cpd.ps1`), not here.
#
# Precision over recall: a false positive trains the agent to ignore the hook, so every
# signature must be exact and every allowlist entry must carry a written reason.
#
# HOW TO ADAPT FOR ANOTHER APP
#  1. Edit `$script:DuplicateSignatures` below: one hashtable per shared UI unit you already
#     have (shared screen shell, shared insets modifier, shared label+field slot, ...).
#  2. For each signature add at least one positive fixture in `fixtures/ui-duplication/`
#     (`*.kt.txt`, first line `// expect: <id>`); add negative fixtures (`// expect: none`)
#     for shapes that must NOT hit. Run `test-scan-ui-duplication.ps1` - it must print OK.
#  3. Put the shared unit's defining file into `Allow` with a reason (the guard skips it).
#
# Signature fields:
#  - Kind 'text': `Re` is matched over the whole file on comment-free text (string literals
#    intact, newlines kept), so `\s` spans line breaks and spacing around operators is free.
#    Each match is reported at its first line.
#  - Kind 'fun':  `Require` (all present) + `Forbid` (none present), judged per top-level
#    function - a slot in a neighbouring function does not excuse a cloned shell.
# `Allow` maps repo-relative path -> mandatory reason. Adding an entry weakens the guard.
#
# ASCII only. Windows PowerShell reads .ps1 as the ANSI codepage, so non-ASCII literals
# corrupt the tokenizer and the script fails to parse (no BOM is emitted here).
#
# CLI:  -GitDiff  |  -All  |  -Path <file>[,<file>...]
#   -GitDiff : changed tracked files + new untracked files
#   -All     : every .kt under app/src/main (avoids the Windows command-line length limit)
#   -Path    : explicit files (relative or absolute)
# Dot-source this file to use Scan-UiDuplicationFiles / Scan-UiDuplicationText.
param(
    [switch]$GitDiff,
    [switch]$All,
    [string[]]$Path
)

$ErrorActionPreference = "Continue"
. (Join-Path $PSScriptRoot "lib\common.ps1")

# ---------------------------------------------------------------------------------------------
# SIGNATURES - replace with your app's shared UI units (see README.md for worked examples).
# ---------------------------------------------------------------------------------------------
$script:DuplicateSignatures = @(
    @{
        Id      = 'screen-shell-clone'
        Kind    = 'fun'
        Require = @('\bScaffold\s*\(', '\btopBar\s*=')
        Forbid  = @()
        Allow   = @{
            'app/src/main/java/ru/procoins/reborn/ui/components/AppScreenScaffold.kt' =
                'IS the shared screen shell (Scaffold + topBar + snackbar + insets)'
        }
        Msg     = 'screen shell assembled by hand -> use AppScreenScaffold(title, onBack, snackbarHostState, content)'
    }
    @{
        Id      = 'tab-shell-clone'
        Kind    = 'fun'
        Require = @('\bScaffold\s*\(', '\bcontentWindowInsets\s*=\s*WindowInsets\s*\(\s*0\s*\)', '\bconsumeWindowInsets\s*\(')
        Forbid  = @()
        Allow   = @{
            'app/src/main/java/ru/procoins/reborn/ui/navigation/AppNav.kt' =
                'IS the tab shell (MainScaffold: WindowInsets(0) + consumeWindowInsets + floating toolbar)'
        }
        Msg     = 'tab shell assembled by hand -> screens live inside MainScaffold, no own Scaffold'
    }
    @{
        Id      = 'ime-insets-inline'
        Kind    = 'text'
        Re      = 'inner\.calculate(?:Top|Bottom)Padding\(\)\s*\+'
        Allow   = @{
            'app/src/main/java/ru/procoins/reborn/ui/components/AppInsets.kt' =
                'defines appContentPadding / tabContentPadding - the single place content insets are composed'
        }
        Msg     = 'content insets assembled by hand -> use appContentPadding(inner) / tabContentPadding(inner)'
    }
    @{
        Id      = 'labeled-field-clone'
        Kind    = 'fun'
        Require = @('\bFieldLabel\s*\(', '\bBasicTextField\s*\(')
        Forbid  = @()
        Allow   = @{
            'app/src/main/java/ru/procoins/reborn/ui/components/AppFields.kt' =
                'defines AppTextField / FieldLabel - the single label + slot pair'
        }
        Msg     = 'label + field pair assembled by hand -> use AppTextField(label, value, onValueChange)'
    }
    @{
        Id      = 'chip-row-clone'
        Kind    = 'fun'
        Require = @('\bFilterChip\s*\(')
        Forbid  = @()
        Allow   = @{
            'app/src/main/java/ru/procoins/reborn/ui/components/AppChipRow.kt' =
                'defines AppChipRow - the single FilterChip row'
        }
        Msg     = 'FilterChip row assembled by hand -> use AppChipRow(options, selected, onSelected)'
    }
    @{
        Id      = 'search-field-clone'
        Kind    = 'fun'
        Require = @('\bIcons\.(?:Filled|Outlined|Rounded|Sharp|TwoTone)\.Search\b', '\bBasicTextField\s*\(')
        Forbid  = @()
        Allow   = @{
            'app/src/main/java/ru/procoins/reborn/ui/components/AppSearchField.kt' =
                'defines AppSearchField - the single search pill (icon + BasicTextField)'
        }
        Msg     = 'search field assembled by hand -> use AppSearchField(value, onValueChange, placeholder)'
    }
)

# Comments and imports blanked to spaces, newlines kept, so match offsets map to real line
# numbers. String and char literals are matched first and left intact: `"http://x"` is not a
# comment, and the quote inside `'"'` does not open a string.
$script:KotlinNoiseRe = [regex]'"""[\s\S]*?"""|"(?:\\.|[^"\\\n])*"|''(?:\\.|[^''\\\n])''|//[^\n]*|/\*[\s\S]*?\*/|(?m)^[ \t]*(?:import|package)\s[^\n]*'

function ConvertTo-ScanText([string]$text) {
    $text = $text -replace "`r`n", "`n"
    return $script:KotlinNoiseRe.Replace($text, {
        param($m)
        if ($m.Value[0] -eq '"' -or $m.Value[0] -eq "'") { return $m.Value }
        return ($m.Value -replace '[^\n]', ' ')
    })
}

function Get-LineAt([string]$text, [int]$index) {
    return ($text.Substring(0, $index).Split("`n")).Count
}

# Top-level functions: a declaration starting in column 0 opens a new chunk.
$script:TopLevelFunRe = [regex]'(?m)^(?:(?:private|internal|public|inline)\s+)*fun\s+(?:<[^>]*>\s*)?(?:[\w.]+\.)?(\w+)'

function Get-FunChunks([string]$text) {
    $ms = $script:TopLevelFunRe.Matches($text)
    $chunks = @()
    for ($k = 0; $k -lt $ms.Count; $k++) {
        $start = $ms[$k].Index
        $end = if ($k + 1 -lt $ms.Count) { $ms[$k + 1].Index } else { $text.Length }
        $chunks += @{ Name = $ms[$k].Groups[1].Value; Body = $text.Substring($start, $end - $start) }
    }
    return $chunks
}

function Test-SignatureChunk([string[]]$require, [string[]]$forbid, [string]$text) {
    foreach ($p in $require) {
        if ($text -notmatch $p) { return $false }
    }
    foreach ($p in $forbid) {
        if ($text -match $p) { return $false }
    }
    return $true
}

# Hit format: `<display>:<line> - [<id>] <msg>` for text signatures (the edit hook filters those
# by the edited line range) and `<display> (fun <name>) - [<id>] <msg>` for function signatures,
# which are never range-filtered: the edit that completes a cloned shell may touch any line of it.
function Scan-UiDuplicationText([string]$display, [string]$relNorm, [string]$rawText) {
    $hits = @()
    $text = ConvertTo-ScanText $rawText
    foreach ($sig in $script:DuplicateSignatures) {
        if ($sig.Allow -and $sig.Allow.ContainsKey($relNorm)) { continue }
        if ($sig.Kind -eq 'text') {
            foreach ($m in [regex]::Matches($text, $sig.Re)) {
                $hits += "$display`:$(Get-LineAt $text $m.Index) - [$($sig.Id)] $($sig.Msg)"
            }
        } else {
            foreach ($c in (Get-FunChunks $text)) {
                if (Test-SignatureChunk -require $sig.Require -forbid $sig.Forbid -text $c.Body) {
                    $hits += "$display (fun $($c.Name)) - [$($sig.Id)] $($sig.Msg)"
                }
            }
        }
    }
    return $hits
}

function Scan-UiDuplicationFiles([string[]]$files) {
    $hits = @()
    $root = Get-RepoRoot
    foreach ($rel in $files) {
        if (-not $rel) { continue }
        if (-not (Test-IsProdKotlin $rel)) { continue }
        $full = if ([System.IO.Path]::IsPathRooted($rel)) { $rel } else { Join-Path $root $rel }
        if (-not (Test-Path -LiteralPath $full)) { continue }
        # Normalise to repo-relative so allowlists are machine-independent. A path outside the
        # repo keeps its own form: string has no length-safe substring here.
        $relNorm = if ([System.IO.Path]::IsPathRooted($rel) -and $full.StartsWith($root, [System.StringComparison]::OrdinalIgnoreCase)) {
            $full.Substring($root.Length).TrimStart('\', '/')
        } else {
            $rel
        }
        $relNorm = ($relNorm -replace '\\', '/')
        $text = Get-Content -LiteralPath $full -Raw -Encoding UTF8 -ErrorAction SilentlyContinue
        # Any Compose file can rebuild a shared unit, not only files under ui/.
        if (-not $text -or $text -notmatch '@Composable') { continue }
        $hits += @(Scan-UiDuplicationText $relNorm $relNorm $text)
    }
    return $hits
}

$dotSourced = $MyInvocation.InvocationName -eq '.'
if ($dotSourced) { return }

if ($All -and -not (Test-Path -LiteralPath (Join-Path (Get-RepoRoot) "app/src/main"))) {
    Write-Output "scan-ui-duplication: app/src/main not found under $(Get-RepoRoot) - copy hooks/ into <repo>/.cursor/hooks so the script sits three levels below the repo root"
    exit 2
}
$targets = if ($All) {
    Get-ChildItem -LiteralPath (Join-Path (Get-RepoRoot) "app/src/main") -Recurse -File -Filter *.kt |
        ForEach-Object { $_.FullName }
} elseif ($Path -and -not $GitDiff) { $Path } else { Get-ChangedFiles "app/src/main" '\.kt$' }
Exit-WithHits (Scan-UiDuplicationFiles (Split-Targets $targets))
