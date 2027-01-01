$ErrorActionPreference = "Stop"
$scriptDir = Split-Path -Parent $MyInvocation.MyCommand.Path
$rootDir = Split-Path -Parent $scriptDir
$drive = $rootDir.Substring(0, 1).ToLower()
$rest = ($rootDir.Substring(2) -replace '\\', '/')
$wslRoot = "/mnt/$drive$rest"
Write-Host "Building Blood Android core via WSL2 ($wslRoot)..."
wsl -d SpannerCG-Local -u root -- sed -i 's/\r$//' "$wslRoot/scripts/build-blood-android.sh"
wsl -d SpannerCG-Local -u root -- bash "$wslRoot/scripts/build-blood-android.sh"
if ($LASTEXITCODE -ne 0) {
    throw "Blood Android build failed (exit $LASTEXITCODE)"
}
