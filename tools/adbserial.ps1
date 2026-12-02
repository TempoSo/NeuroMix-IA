<#
  Devuelve el serial del movil conectado por depuracion inalambrica.
  Si no hay ninguno, intenta conectar al servicio _adb-tls-connect que anuncia
  mDNS (la IP de la pantalla del movil no siempre es la real).

  Uso:
    $serial = .\tools\adbserial.ps1
#>
$adb = Join-Path $env:LOCALAPPDATA "Android\Sdk\platform-tools\adb.exe"

function Get-AdbSerial {
    & $adb devices 2>$null | Select-String '_adb-tls-connect' |
        ForEach-Object { ($_.Line -split "`t")[0] } | Select-Object -First 1
}

$serial = Get-AdbSerial
if (-not $serial) {
    $svc = & $adb mdns services 2>$null | Select-String '_adb-tls-connect' | Select-Object -First 1
    if ($svc) {
        $hostport = ($svc.Line -split '\s+')[-1]
        & $adb connect $hostport 2>$null | Out-Null
        Start-Sleep -Seconds 2
        $serial = Get-AdbSerial
    }
}
if (-not $serial) { throw "sin dispositivo ADB (abre Depuracion inalambrica en el movil)" }
$serial
