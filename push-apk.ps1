param(
    [string]$Source = "F:\Proyectos\consus-chat-android\app\build\outputs\apk\debug\app-debug.apk",
    [string]$DeviceName = "Z Fold6 de Nicolas",
    [string]$StorageName = "Almacenamiento interno",
    [string]$TargetSubPath = "APKs"
)

$ErrorActionPreference = "Stop"

if (-not (Test-Path $Source)) {
    Write-Host "ERROR: source APK not found at $Source" -ForegroundColor Red
    exit 1
}

$shell = New-Object -ComObject Shell.Application

# "This PC" namespace = 0x11 (ssfDRIVES)
$thisPc = $shell.NameSpace(0x11)
if (-not $thisPc) { Write-Host "ERROR: could not open This PC namespace" -ForegroundColor Red; exit 1 }

$device = $thisPc.Items() | Where-Object { $_.Name -eq $DeviceName } | Select-Object -First 1
if (-not $device) {
    Write-Host "ERROR: device '$DeviceName' not found. Make sure it is connected and unlocked (MTP mode)." -ForegroundColor Red
    Write-Host "Devices visible under This PC:" -ForegroundColor Yellow
    $thisPc.Items() | ForEach-Object { Write-Host " - $($_.Name)" }
    exit 1
}

$storage = $device.GetFolder.Items() | Where-Object { $_.Name -eq $StorageName } | Select-Object -First 1
if (-not $storage) {
    Write-Host "ERROR: storage '$StorageName' not found on device." -ForegroundColor Red
    Write-Host "Available storages:" -ForegroundColor Yellow
    $device.GetFolder.Items() | ForEach-Object { Write-Host " - $($_.Name)" }
    exit 1
}

# Walk / create the target sub-path
$current = $storage
foreach ($segment in $TargetSubPath.Split([char[]]@('\','/'))) {
    if ([string]::IsNullOrWhiteSpace($segment)) { continue }
    $next = $current.GetFolder.Items() | Where-Object { $_.Name -eq $segment } | Select-Object -First 1
    if (-not $next) {
        Write-Host "ERROR: folder '$segment' not found under '$($current.Name)'. Create it on the phone first." -ForegroundColor Red
        exit 1
    }
    $current = $next
}

$targetFolder = $current.GetFolder
$fileName = Split-Path $Source -Leaf

# If a file with the same name exists, delete it first (MTP CopyHere ignores the overwrite flags)
$existing = $targetFolder.Items() | Where-Object { $_.Name -eq $fileName } | Select-Object -First 1
if ($existing) {
    Write-Host "Removing existing $fileName on device..."
    $existing.InvokeVerb("delete")
    # Wait for the deletion to settle
    $waited = 0
    while (($targetFolder.Items() | Where-Object { $_.Name -eq $fileName }) -and $waited -lt 30) {
        Start-Sleep -Milliseconds 500
        $waited++
    }
}

Write-Host "Copying $fileName to $DeviceName\$StorageName\$TargetSubPath ..."
# 0x10 = yes-to-all, 0x14 = no progress dialog
$targetFolder.CopyHere($Source, 0x14)

# Wait for the copy to finish (MTP CopyHere is async)
$sourceSize = (Get-Item $Source).Length
$waited = 0
$maxWaitSeconds = 300
while ($waited -lt ($maxWaitSeconds * 2)) {
    Start-Sleep -Milliseconds 500
    $copied = $targetFolder.Items() | Where-Object { $_.Name -eq $fileName } | Select-Object -First 1
    if ($copied -and $copied.Size -ge $sourceSize) { break }
    $waited++
}

$final = $targetFolder.Items() | Where-Object { $_.Name -eq $fileName } | Select-Object -First 1
if ($final) {
    Write-Host "Done: $($final.Name) ($([math]::Round($final.Size/1MB,2)) MB) -> $DeviceName\$StorageName\$TargetSubPath" -ForegroundColor Green
    exit 0
} else {
    Write-Host "ERROR: copy did not complete within $maxWaitSeconds seconds." -ForegroundColor Red
    exit 1
}
