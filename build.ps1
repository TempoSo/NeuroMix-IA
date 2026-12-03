<#
  NeuroMix IA - script de compilacion reproducible
  Uso:
    .\build.ps1                       -> APK limpio (neuromix-ia.apk)
    .\build.ps1 -WithMotors           -> APK con librerias/dex de motors/ incluidos
    .\build.ps1 -WithMotors -OutName neuromix-ia-motores
    .\build.ps1 -Release              -> APK de release (dex sin depuracion)
    .\build.ps1 -Debuggable           -> APK android:debuggable (run-as en pruebas)
#>
param(
    [switch]$WithMotors,
    [switch]$Release,
    [switch]$Debuggable,
    [string]$OutName = ""
)

if ([string]::IsNullOrWhiteSpace($OutName)) {
    if ($Release) { $OutName = "neuromix-ia-release" }
    elseif ($Debuggable) { $OutName = "neuromix-ia-debug" }
    else { $OutName = "neuromix-ia" }
}

$ErrorActionPreference = "Stop"

$root       = Split-Path -Parent $MyInvocation.MyCommand.Path
$sdk        = Join-Path $env:LOCALAPPDATA "Android\Sdk"
$bt         = Join-Path $sdk "build-tools\36.0.0"
$androidJar = Join-Path $sdk "platforms\android-36\android.jar"
$jarTool    = Join-Path (Split-Path (Get-Command javac).Source) "jar.exe"

$buildDir   = Join-Path $root "build"
$classesDir = Join-Path $buildDir "classes"
$dexDir     = Join-Path $buildDir "dex"
$stageDir   = Join-Path $buildDir "stage"

function Fail([string]$msg) { throw $msg }

# ---- 0. Preparar ----
Remove-Item -Recurse -Force $classesDir, $dexDir, $stageDir -ErrorAction SilentlyContinue
New-Item -ItemType Directory -Force -Path $classesDir, $dexDir, $stageDir | Out-Null

# ---- 1. Java -> .class ----
$sources = Get-ChildItem (Join-Path $root "src") -Recurse -Filter *.java | ForEach-Object FullName
# javac escribe notas de deprecacion en stderr; con Stop, PowerShell 5.1 las
# convierte en error fatal aunque la compilacion haya salido bien.
$prevEap = $ErrorActionPreference
$ErrorActionPreference = "Continue"
& javac --release 8 -Xlint:-options -encoding UTF-8 -cp $androidJar -d $classesDir $sources
$ErrorActionPreference = $prevEap
if ($LASTEXITCODE -ne 0) { Fail "javac fallo" }

# ---- 2. Recursos ----
& (Join-Path $bt "aapt2.exe") compile --dir (Join-Path $root "res") -o (Join-Path $buildDir "compiled.flata")
if ($LASTEXITCODE -ne 0) { Fail "aapt2 compile fallo" }

$baseApk = Join-Path $buildDir "base.apk"
# versionCode y versionName salen de AndroidManifest.xml: aapt2 solo las
# inyecta si el manifiesto no las trae.
$aaptArgs = @(
    "link",
    "-o", $baseApk,
    "-I", $androidJar,
    "--manifest", (Join-Path $root "AndroidManifest.xml"),
    "-R", (Join-Path $buildDir "compiled.flata"),
    "--min-sdk-version", "24",
    "--target-sdk-version", "35",
    "--auto-add-overlay"
)
if ($Debuggable) { $aaptArgs += "--debug-mode" }
& (Join-Path $bt "aapt2.exe") $aaptArgs
if ($LASTEXITCODE -ne 0) { Fail "aapt2 link fallo" }

# ---- 3. .class -> classes.dex ----
$classFiles = Get-ChildItem $classesDir -Recurse -Filter *.class | ForEach-Object FullName
$d8args = @("--lib", $androidJar, "--min-api", "24", "--output", $dexDir)
if ($Release) { $d8args += "--release" }
& java -cp (Join-Path $bt "lib\d8.jar") com.android.tools.r8.D8 @d8args $classFiles
if ($LASTEXITCODE -ne 0) { Fail "d8 fallo" }

Push-Location $dexDir
& $jarTool u0f $baseApk classes.dex
Pop-Location
if ($LASTEXITCODE -ne 0) { Fail "no se pudo anadir classes.dex" }

# ---- 4. Motores (opcional) ----
if ($WithMotors) {
    $motorsRoot = Join-Path $root "motors"
    if (-not (Test-Path (Join-Path $motorsRoot "qt"))) {
        Write-Host "ADVERTENCIA: directorio motors/ no encontrado (clean-room). Se compila el APK simple." -ForegroundColor Yellow
        $WithMotors = $false
    }
}

if ($WithMotors) {
    $libStage = Join-Path $stageDir "lib\arm64-v8a"
    New-Item -ItemType Directory -Force -Path $libStage | Out-Null

    Get-ChildItem (Join-Path $motorsRoot "qt") -Filter *.so     | Copy-Item -Destination $libStage
    Get-ChildItem (Join-Path $motorsRoot "native") -Filter *.so | Copy-Item -Destination $libStage

    Push-Location $stageDir
    & $jarTool u0f $baseApk lib
    Pop-Location
    if ($LASTEXITCODE -ne 0) { Fail "no se pudo anadir librerias nativas" }

    $extraDex = @()
    $n = 2
    Get-ChildItem (Join-Path $motorsRoot "dex") -Filter *.dex | Sort-Object Name | ForEach-Object {
        Copy-Item $_.FullName (Join-Path $stageDir "classes$n.dex")
        $extraDex += "classes$n.dex"
        $n++
    }
    if ($extraDex.Count -gt 0) {
        Push-Location $stageDir
        & $jarTool u0f $baseApk @extraDex
        Pop-Location
        if ($LASTEXITCODE -ne 0) { Fail "no se pudo anadir dex externos" }
    }
    Write-Host "Motores integrados: $($extraDex.Count) dex + librerias arm64-v8a" -ForegroundColor Cyan
}

# ---- 5. Alinear ----
$aligned = Join-Path $buildDir "aligned.apk"
& (Join-Path $bt "zipalign.exe") -p -f 4 $baseApk $aligned
if ($LASTEXITCODE -ne 0) { Fail "zipalign fallo" }

# ---- 6. Firmar ----
$ks = Join-Path $buildDir "debug.jks"
if (-not (Test-Path $ks)) {
    & keytool -genkeypair -keystore $ks -storepass android -keypass android `
        -alias androiddebugkey -dname "CN=Android Debug,O=Android,C=US" `
        -validity 10000 -keyalg RSA
}

$outApk = Join-Path $root "$OutName.apk"
$signer = Join-Path $bt "lib\apksigner.jar"
& java -jar $signer sign --ks $ks --ks-pass pass:android --key-pass pass:android `
    --v1-signing-enabled true --v2-signing-enabled true --v3-signing-enabled true `
    --out $outApk $aligned
if ($LASTEXITCODE -ne 0) { Fail "apksigner fallo" }

& java -jar $signer verify --print-certs $outApk
if ($LASTEXITCODE -ne 0) { Fail "verificacion de firma fallo" }

$size = [math]::Round((Get-Item $outApk).Length / 1MB, 2)
Write-Host "LISTO -> $outApk ($size MB)" -ForegroundColor Green