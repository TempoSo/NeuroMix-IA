<#
  Suite reproducible sin dispositivo:
    .\e2e\run_all.ps1
  1) AutomixLogicTest (JVM, Handler fake)
  2) contract_checks.py (clean-room, contratos, artefactos)
  3) parity.py (matriz de features)
#>
$ErrorActionPreference = "Stop"
$root = Split-Path -Parent $MyInvocation.MyCommand.Path
$repo = Split-Path -Parent $root
$out = Join-Path $repo "build\e2e"

Remove-Item -Recurse -Force $out -ErrorAction SilentlyContinue
New-Item -ItemType Directory -Force -Path $out | Out-Null

$sources = @(
    (Join-Path $root "stubs\android\os\Handler.java"),
    (Join-Path $root "stubs\android\util\Log.java"),
    (Join-Path $repo "src\com\neuromix\ai\AutomixController.java"),
    (Join-Path $repo "src\com\neuromix\ai\MidiBleCodec.java"),
    (Join-Path $repo "src\com\neuromix\ai\MixMath.java"),
    (Join-Path $repo "src\com\neuromix\ai\PcmFormat.java"),
    (Join-Path $repo "src\com\neuromix\ai\Resample.java"),
    (Join-Path $repo "src\com\neuromix\ai\Wsola.java"),
    (Join-Path $repo "src\com\neuromix\ai\Biquad.java"),
    (Join-Path $repo "src\com\neuromix\ai\SchroederReverb.java"),
    (Join-Path $repo "src\com\neuromix\ai\DeckFx.java"),
    (Join-Path $repo "src\com\neuromix\ai\PcmTrack.java"),
    (Join-Path $repo "src\com\neuromix\ai\Camelot.java"),
    (Join-Path $repo "src\com\neuromix\ai\Sections.java"),
    (Join-Path $repo "src\com\neuromix\ai\BeatGrid.java"),
    (Join-Path $repo "src\com\neuromix\ai\HotCues.java"),
    (Join-Path $repo "src\com\neuromix\ai\LibraryFilter.java"),
    (Join-Path $root "AutomixLogicTest.java"),
    (Join-Path $root "MidiBleCodecTest.java"),
    (Join-Path $root "MixMathTest.java"),
    (Join-Path $root "PcmTrackTest.java"),
    (Join-Path $root "ResampleTest.java"),
    (Join-Path $root "TimeStretchTest.java"),
    (Join-Path $root "StretchQualityTest.java"),
    (Join-Path $root "FxChainTest.java"),
    (Join-Path $root "SectionsTest.java"),
    (Join-Path $root "BeatGridTest.java"),
    (Join-Path $root "HotCuesTest.java"),
    (Join-Path $root "LibraryFilterTest.java")
)
& javac -encoding UTF-8 -d $out $sources
if ($LASTEXITCODE -ne 0) { throw "javac e2e fallo" }

& java -cp $out com.neuromix.ai.AutomixLogicTest
if ($LASTEXITCODE -ne 0) { throw "AutomixLogicTest fallo" }

& java -cp $out com.neuromix.ai.MidiBleCodecTest
if ($LASTEXITCODE -ne 0) { throw "MidiBleCodecTest fallo" }

& java -cp $out com.neuromix.ai.MixMathTest
if ($LASTEXITCODE -ne 0) { throw "MixMathTest fallo" }

& java -cp $out com.neuromix.ai.PcmTrackTest
if ($LASTEXITCODE -ne 0) { throw "PcmTrackTest fallo" }

& java -cp $out com.neuromix.ai.ResampleTest
if ($LASTEXITCODE -ne 0) { throw "ResampleTest fallo" }

& java -cp $out com.neuromix.ai.TimeStretchTest
if ($LASTEXITCODE -ne 0) { throw "TimeStretchTest fallo" }

& java -cp $out com.neuromix.ai.StretchQualityTest
if ($LASTEXITCODE -ne 0) { throw "StretchQualityTest fallo" }

& java -cp $out com.neuromix.ai.FxChainTest
if ($LASTEXITCODE -ne 0) { throw "FxChainTest fallo" }

& java -cp $out com.neuromix.ai.SectionsTest
if ($LASTEXITCODE -ne 0) { throw "SectionsTest fallo" }

& java -cp $out com.neuromix.ai.BeatGridTest
if ($LASTEXITCODE -ne 0) { throw "BeatGridTest fallo" }

& java -cp $out com.neuromix.ai.HotCuesTest
if ($LASTEXITCODE -ne 0) { throw "HotCuesTest fallo" }

& java -cp $out com.neuromix.ai.LibraryFilterTest
if ($LASTEXITCODE -ne 0) { throw "LibraryFilterTest fallo" }

& python (Join-Path $root "contract_checks.py")
if ($LASTEXITCODE -ne 0) { throw "contract_checks fallo" }

& python (Join-Path $repo ".opencode\skills\replica-diff\parity.py") (Join-Path $repo "replica\features.csv")
if ($LASTEXITCODE -ne 0) { throw "parity fallo" }

Write-Host "SUITE COMPLETA OK"
