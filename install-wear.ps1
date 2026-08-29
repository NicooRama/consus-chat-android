<#
.SYNOPSIS
    Builds and installs the Consus watch app on a Wear OS device over wireless debugging.

.DESCRIPTION
    Wear OS watches have no usable USB port, so the install goes over adb TCP/IP.
    The watch and the PC must be on the same Wi-Fi.

    On the watch: Settings > Developer options > enable "ADB debugging" and
    "Debug over Wi-Fi" (sometimes called "Wireless debugging").

    Depending on the Wear OS version you get one of two flows:
      a) It just shows an IP:PORT (usually :5555). Pass it as -WatchAddress.
      b) It offers "Pair new device" with a 6-digit code, like a phone. Then pass
         -PairAddress + -PairCode once, plus the -WatchAddress from the main screen
         (a DIFFERENT port).

    Either way, the watch pops a "Allow debugging?" prompt you must accept on its screen.

.EXAMPLE
    .\install-wear.ps1 -WatchAddress 192.168.1.42:5555 -Build

.EXAMPLE
    .\install-wear.ps1 -PairAddress 192.168.1.42:37155 -PairCode 429518 -WatchAddress 192.168.1.42:41233 -Build

.EXAMPLE
    .\install-wear.ps1 -WatchAddress 192.168.1.42:5555 -Build -Variant debug
#>
param(
    [Parameter(Mandatory = $true)]
    [string]$WatchAddress,

    # Only for the first pairing, on watches that use the pairing-code flow.
    [string]$PairAddress = "",
    [string]$PairCode = "",

    # release is minified, non-debuggable and ~2.9 MB; debug is ~26 MB. Both are signed
    # with the debug keystore, so either one upgrades the other in place.
    [ValidateSet("release", "debug")]
    [string]$Variant = "release",

    [string]$Apk = "",

    [switch]$Build,

    [string]$AdbPath = ""
)

$ErrorActionPreference = "Stop"

function Resolve-Adb {
    param([string]$Explicit)

    if ($Explicit -ne "") {
        if (Test-Path $Explicit) { return $Explicit }
        throw "adb not found at $Explicit"
    }
    $onPath = Get-Command adb -ErrorAction SilentlyContinue
    if ($null -ne $onPath) { return $onPath.Source }

    $candidates = @(
        "F:\Android\SDK\platform-tools\adb.exe",
        "$env:LOCALAPPDATA\Android\Sdk\platform-tools\adb.exe"
    )
    foreach ($candidate in $candidates) {
        if (Test-Path $candidate) { return $candidate }
    }
    throw "Could not find adb. Pass -AdbPath explicitly."
}

$adb = Resolve-Adb -Explicit $AdbPath
Write-Host "adb: $adb"

if ($Apk -eq "") {
    $Apk = "$PSScriptRoot\wear\build\outputs\apk\$Variant\wear-$Variant.apk"
}

if ($Build) {
    if ($Variant -eq "release") { $task = ":wear:assembleRelease" } else { $task = ":wear:assembleDebug" }
    Write-Host "Building $task..."
    $jbr = "F:\Program Files\Android\Android Studio\jbr"
    if (Test-Path $jbr) { $env:JAVA_HOME = $jbr }
    & "$PSScriptRoot\gradlew.bat" -p $PSScriptRoot $task
    if ($LASTEXITCODE -ne 0) { throw "Gradle build failed" }
}

if (-not (Test-Path $Apk)) {
    throw "APK not found at $Apk. Run with -Build first."
}

if ($PairAddress -ne "") {
    if ($PairCode -eq "") { throw "-PairAddress needs -PairCode (the 6 digits the watch shows)" }
    Write-Host "Pairing with $PairAddress..."
    & $adb pair $PairAddress $PairCode
    if ($LASTEXITCODE -ne 0) { throw "adb pair failed. The pairing screen must stay open on the watch." }
}

Write-Host "Connecting to $WatchAddress..."
Write-Host "Watch for an 'Allow debugging?' prompt on the watch and accept it." -ForegroundColor Yellow
& $adb connect $WatchAddress
if ($LASTEXITCODE -ne 0) { throw "adb connect failed" }

Write-Host "Installing $(Split-Path $Apk -Leaf)..."
& $adb -s $WatchAddress install -r $Apk
if ($LASTEXITCODE -ne 0) { throw "adb install failed" }

Write-Host "Installed. Launching..." -ForegroundColor Green
& $adb -s $WatchAddress shell am start -n "com.consus.chat/com.consus.chat.wear.MainActivity"

Write-Host ""
Write-Host "Next: open Consus Chat on the phone > Settings > 'Send to watch'." -ForegroundColor Yellow
