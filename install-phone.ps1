<#
.SYNOPSIS
    Builds and installs the Consus phone app over Wi-Fi (adb wireless debugging).

.DESCRIPTION
    No cable needed: the PC and the phone just have to be on the same Wi-Fi.

    ONE-TIME PAIRING (Android 11+):
      On the phone: Settings > Developer options > Wireless debugging > ON,
      then "Pair device with pairing code". It shows an IP:PORT and a 6-digit code.
      Run this script once with -PairAddress and -PairCode.

    EVERY TIME AFTER THAT:
      The Wireless debugging main screen shows a DIFFERENT IP:PORT (it changes on
      reboot and sometimes on reconnect). Pass that one as -PhoneAddress.

.EXAMPLE
    # First run: pair, then install
    .\install-phone.ps1 -PairAddress 192.168.1.31:37155 -PairCode 429518 -PhoneAddress 192.168.1.31:41233 -Build

.EXAMPLE
    # Later runs
    .\install-phone.ps1 -PhoneAddress 192.168.1.31:41233 -Build
#>
param(
    [Parameter(Mandatory = $true)]
    [string]$PhoneAddress,

    # Only for the first pairing. Different port than $PhoneAddress.
    [string]$PairAddress = "",
    [string]$PairCode = "",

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
    $Apk = "$PSScriptRoot\app\build\outputs\apk\$Variant\app-$Variant.apk"
}

if ($Build) {
    if ($Variant -eq "release") { $task = ":app:assembleRelease" } else { $task = ":app:assembleDebug" }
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
    if ($PairCode -eq "") { throw "-PairAddress needs -PairCode (the 6 digits the phone shows)" }
    Write-Host "Pairing with $PairAddress..."
    & $adb pair $PairAddress $PairCode
    if ($LASTEXITCODE -ne 0) { throw "adb pair failed. The pairing dialog must stay open on the phone." }
}

Write-Host "Connecting to $PhoneAddress..."
& $adb connect $PhoneAddress
if ($LASTEXITCODE -ne 0) { throw "adb connect failed" }

Write-Host "Installing $(Split-Path $Apk -Leaf)..."
& $adb -s $PhoneAddress install -r $Apk
if ($LASTEXITCODE -ne 0) { throw "adb install failed" }

Write-Host "Installed." -ForegroundColor Green
Write-Host ""
Write-Host "Next: open Consus Chat > Settings > 'Send to watch'." -ForegroundColor Yellow
