# Собирает release-APK, подписывает его debug-ключом и ставит на устройство.
#
# Зачем: debug-сборка на устройстве остаётся в режиме dexopt `run-from-apk` — код исполняется
# интерпретатором ART, и первый проход по новому экрану даёт кадры 100-200 мс. Это читается как
# «опять тормозит», хотя в release (AOT) те же переходы укладываются в 1-2 кадра. Подпись
# debug-ключом совпадает с debug-сборкой, поэтому `install -r` ставится поверх и не стирает базу.
#
# Использование:
#   .\dev\tools\install-perf-apk.ps1              # сборка + подпись + установка + AOT-компиляция
#   .\dev\tools\install-perf-apk.ps1 -SkipBuild   # только подписать и поставить уже собранный APK

param(
    [switch]$SkipBuild,
    [string]$Serial = ""
)

$ErrorActionPreference = "Stop"

$projectRoot = Split-Path -Parent (Split-Path -Parent $PSScriptRoot)
$sdk = if ($env:ANDROID_SDK_ROOT) { $env:ANDROID_SDK_ROOT } else { "$env:LOCALAPPDATA\Android\Sdk" }
$adb = Join-Path $sdk "platform-tools\adb.exe"
$buildTools = Get-ChildItem (Join-Path $sdk "build-tools") -Directory |
    Sort-Object { [version]$_.Name } -Descending |
    Select-Object -First 1
if (-not $buildTools) { throw "Не найдены build-tools в $sdk\build-tools" }
$zipalign = Join-Path $buildTools.FullName "zipalign.exe"
$apksigner = Join-Path $buildTools.FullName "apksigner.bat"
$keystore = "$env:USERPROFILE\.android\debug.keystore"
if (-not (Test-Path $keystore)) { throw "Нет debug-ключа: $keystore" }

$package = "ru.procoins.reborn"
$releaseDir = Join-Path $projectRoot "app\build\outputs\apk\release"
$unsigned = Join-Path $releaseDir "app-release-unsigned.apk"
$aligned = Join-Path $releaseDir "app-release-aligned.apk"
$signed = Join-Path $releaseDir "app-release-debugkey.apk"

$deviceArgs = @()
if ($Serial) { $deviceArgs = @("-s", $Serial) }

if (-not $SkipBuild) {
    Push-Location $projectRoot
    try {
        & .\gradlew.bat :app:assembleRelease --console=plain
        if ($LASTEXITCODE -ne 0) { throw "assembleRelease упал" }
    } finally {
        Pop-Location
    }
}
if (-not (Test-Path $unsigned)) { throw "Нет $unsigned — сначала соберите release" }

& $zipalign -p -f 4 $unsigned $aligned
if ($LASTEXITCODE -ne 0) { throw "zipalign упал" }
& $apksigner sign --ks $keystore --ks-pass pass:android --key-pass pass:android `
    --ks-key-alias androiddebugkey --out $signed $aligned
if ($LASTEXITCODE -ne 0) { throw "apksigner упал" }

& $adb @deviceArgs install -r $signed
if ($LASTEXITCODE -ne 0) { throw "adb install упал" }

# Платформа компилирует APK сама, но для debuggable-сборок этого не делает вовсе, а для
# release через adb-install часто оставляет `verify` — первый проход по экрану всё равно идёт
# по интерпретатору. `speed` не зависит от профиля и даёт предсказуемые кадры (замер: 90-й
# перцентиль 9 мс, 95-й 23 мс против 44/143 мс на debug). База и настройки не трогаются —
# пересобирается только odex.
& $adb @deviceArgs shell cmd package compile -m speed -f $package
& $adb @deviceArgs shell am force-stop $package
& $adb @deviceArgs shell am start -n "$package/.MainActivity"

Write-Host "Готово: release-APK (debug-подпись) установлен, код скомпилирован AOT."
