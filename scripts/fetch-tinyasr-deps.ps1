param(
    [string]$ProjectRoot = (Split-Path -Parent $PSScriptRoot)
)

$ErrorActionPreference = "Stop"

$libsDir = Join-Path $ProjectRoot "app\libs"
$modelDir = Join-Path $ProjectRoot "app\src\main\assets\sensevoice-ko"

foreach ($legacy in @("app\src\main\assets\tinyasr-ko", "app\src\main\assets\asr-ko")) {
    $oldDir = Join-Path $ProjectRoot $legacy
    if (Test-Path $oldDir) {
        Remove-Item $oldDir -Recurse -Force
        Write-Output "Removed legacy model dir: $oldDir"
    }
}
New-Item -ItemType Directory -Force -Path $libsDir, $modelDir | Out-Null

function Get-IfMissing {
    param([string]$Url, [string]$OutPath, [long]$MinBytes)
    if ((Test-Path $OutPath) -and ((Get-Item $OutPath).Length -ge $MinBytes)) {
        Write-Output "Cached: $OutPath ($([math]::Round((Get-Item $OutPath).Length / 1MB, 2)) MB)"
        return
    }
    Write-Output "Downloading $OutPath ..."
    $tmp = "$OutPath.part"
    Remove-Item $tmp -Force -ErrorAction SilentlyContinue
    curl.exe -fL --retry 3 -o $tmp $Url
    if ($LASTEXITCODE -ne 0) {
        Remove-Item $tmp -Force -ErrorAction SilentlyContinue
        throw "curl failed ($LASTEXITCODE): $Url"
    }
    $len = (Get-Item $tmp).Length
    if ($len -lt $MinBytes) {
        Remove-Item $tmp -Force -ErrorAction SilentlyContinue
        throw "Downloaded file too small ($len B): $Url"
    }
    Move-Item $tmp $OutPath -Force
    Write-Output "OK: $OutPath ($([math]::Round($len / 1MB, 2)) MB)"
}

Get-IfMissing `
    -Url "https://github.com/k2-fsa/sherpa-onnx/releases/download/v2.0.4/sherpa-onnx-2.0.4.aar" `
    -OutPath (Join-Path $libsDir "sherpa-onnx-2.0.4.aar") `
    -MinBytes 20000000

$hfBase = "https://huggingface.co/csukuangfj/sherpa-onnx-sense-voice-zh-en-ja-ko-yue-2024-07-17/resolve/main"
Get-IfMissing -Url "$hfBase/model.int8.onnx" -OutPath (Join-Path $modelDir "model.int8.onnx") -MinBytes 150000000
Get-IfMissing -Url "$hfBase/tokens.txt"      -OutPath (Join-Path $modelDir "tokens.txt")      -MinBytes 100000

Write-Output "All SenseVoiceSmall INT8 Korean ASR dependencies ready."
