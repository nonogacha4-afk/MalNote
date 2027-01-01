param(
    [string]$ProjectRoot = (Split-Path -Parent $PSScriptRoot)
)

$ErrorActionPreference = "Stop"

$libsDir = Join-Path $ProjectRoot "app\libs"
$modelDir = Join-Path $ProjectRoot "app\src\main\assets\sensevoice-ko"
$diarDir = Join-Path $ProjectRoot "app\src\main\assets\diarization-campp"

foreach ($legacy in @("app\src\main\assets\tinyasr-ko", "app\src\main\assets\asr-ko")) {
    $oldDir = Join-Path $ProjectRoot $legacy
    if (Test-Path $oldDir) {
        Remove-Item $oldDir -Recurse -Force
        Write-Output "Removed legacy model dir: $oldDir"
    }
}
New-Item -ItemType Directory -Force -Path $libsDir, $modelDir, $diarDir | Out-Null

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
Get-IfMissing -Url "$hfBase/tokens.txt"      -OutPath (Join-Path $modelDir "tokens.txt")      -MinBytes 10000

# Offline speaker diarization (CAM++ + Pyannote segmentation 3.0)
Get-IfMissing `
    -Url "https://github.com/k2-fsa/sherpa-onnx/releases/download/speaker-recongition-models/3dspeaker_speech_campplus_sv_zh_en_16k-common_advanced.onnx" `
    -OutPath (Join-Path $diarDir "campplus.onnx") `
    -MinBytes 20000000

$pyannoteOut = Join-Path $diarDir "pyannote-seg.int8.onnx"
if (-not ((Test-Path $pyannoteOut) -and ((Get-Item $pyannoteOut).Length -ge 1000000))) {
    $tarTmp = Join-Path $env:TEMP "sherpa-onnx-pyannote-segmentation-3-0.tar.bz2"
    $extTmp = Join-Path $env:TEMP "pyannote-extract"
    Remove-Item $tarTmp, $extTmp -Recurse -Force -ErrorAction SilentlyContinue
    New-Item -ItemType Directory -Force -Path $extTmp | Out-Null
    Write-Output "Downloading pyannote-segmentation-3-0 ..."
    curl.exe -fL --retry 3 -o $tarTmp "https://github.com/k2-fsa/sherpa-onnx/releases/download/speaker-segmentation-models/sherpa-onnx-pyannote-segmentation-3-0.tar.bz2"
    if ($LASTEXITCODE -ne 0) { throw "pyannote download failed" }
    tar -xjf $tarTmp -C $extTmp
    $found = Get-ChildItem $extTmp -Recurse -Filter "model.int8.onnx" | Select-Object -First 1
    if (-not $found) { throw "model.int8.onnx not found in pyannote archive" }
    Copy-Item $found.FullName $pyannoteOut -Force
    Remove-Item $tarTmp, $extTmp -Recurse -Force -ErrorAction SilentlyContinue
    Write-Output "OK: $pyannoteOut ($([math]::Round((Get-Item $pyannoteOut).Length / 1MB, 2)) MB)"
} else {
    Write-Output "Cached: $pyannoteOut ($([math]::Round((Get-Item $pyannoteOut).Length / 1MB, 2)) MB)"
}

Write-Output "All SenseVoice + CAM++ diarization dependencies ready."
