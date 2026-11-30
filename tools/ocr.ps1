param([Parameter(Mandatory=$true)][string]$Path)

Add-Type -AssemblyName System.Runtime.WindowsRuntime

$StorageFile   = [Windows.Storage.StorageFile,Windows.Storage,ContentType=WindowsRuntime]
$FileAccess    = [Windows.Storage.FileAccessMode,Windows.Storage,ContentType=WindowsRuntime]
$BitmapDecoder = [Windows.Graphics.Imaging.BitmapDecoder,Windows.Graphics.Imaging,ContentType=WindowsRuntime]
$SoftwareBitmap= [Windows.Graphics.Imaging.SoftwareBitmap,Windows.Graphics.Imaging,ContentType=WindowsRuntime]
$OcrEngine     = [Windows.Media.Ocr.OcrEngine,Windows.Foundation,ContentType=WindowsRuntime]
$OcrResult     = [Windows.Media.Ocr.OcrResult,Windows.Foundation,ContentType=WindowsRuntime]
$IRandomStream = [Windows.Storage.Streams.IRandomAccessStream,Windows.Storage.Streams,ContentType=WindowsRuntime]

$asTaskGeneric = ([System.WindowsRuntimeSystemExtensions].GetMethods() | Where-Object {
    $_.Name -eq 'AsTask' -and $_.GetParameters().Count -eq 1 -and
    $_.GetParameters()[0].ParameterType.Name -eq 'IAsyncOperation`1'
})[0]

function Await($op, [type]$resultType) {
    $asTask = $asTaskGeneric.MakeGenericMethod($resultType)
    $task = $asTask.Invoke($null, @($op))
    $task.Wait(-1) | Out-Null
    $task.Result
}

$file   = Await ($StorageFile::GetFileFromPathAsync($Path)) $StorageFile
$stream = Await ($file.OpenAsync($FileAccess::Read)) $IRandomStream
$decoder= Await ($BitmapDecoder::CreateAsync($stream)) $BitmapDecoder
$bmp    = Await ($decoder.GetSoftwareBitmapAsync()) $SoftwareBitmap

$engine = $OcrEngine::TryCreateFromUserProfileLanguages()
if ($null -eq $engine) { $engine = $OcrEngine::TryCreateFromLanguage('es-ES') }
if ($null -eq $engine) { $engine = $OcrEngine::TryCreateFromLanguage('en-US') }
if ($null -eq $engine) { throw 'No hay motor OCR instalado' }

$result = Await ($engine.RecognizeAsync($bmp)) $OcrResult
"IDIOMA: $($engine.Language.LanguageTag)"
foreach ($line in $result.Lines) {
    $words = @($line.Words | ForEach-Object { $_.Text }) -join ' '
    # OcrLine no expone BoundingRect en este WinRT, pero OcrWord sí.
    if ($line.Words.Count -gt 0 -and $null -ne $line.Words[0].BoundingRect) {
        $r = @($line.Words[0].BoundingRect)[0]
        $x = [double]$r.X; $y = [double]$r.Y; $w = [double]$r.Width; $h = [double]$r.Height
        "{0,4},{1,4} {2,4}x{3,3} | {4}" -f [int]$x, [int]$y, [int]$w, [int]$h, $words
    } else {
        "   0,   0    0x  0 | $words"
    }
}
