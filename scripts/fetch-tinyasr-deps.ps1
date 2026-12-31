param(
    [string]$ProjectRoot = (Split-Path -Parent $PSScriptRoot)
)

$ErrorActionPreference = "Stop"

$libsDir = Join-Path $ProjectRoot "app\libs"
$modelDir = Join-Path $ProjectRoot "app\src\main\assets\tinyasr-ko"
New-Item -ItemType Directory -Force -Path $libsDir, $modelDir | Out-Null

function Get-IfMissing {
    param([string]$Url, [string]$OutPath, [long]$MinBytes)
    if ((Test-Path $OutPath) -and ((Get-Item $OutPath).Length -ge $MinBytes)) {
        Write-Output "Cached: $OutPath ($([math]::Round((Get-Item $OutPath).Length / 1MB, 2)) MB)"
        return
    }
    Write-Output "Downloading $OutPath ..."
    $tmp = "$OutPath.part"
    Invoke-WebRequest -Uri $Url -OutFile $tmp -UseBasicParsing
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

$hfBase = "https://huggingface.co/csukuangfj/sherpa-onnx-tiny-asr-zapformer-ko-int8/resolve/main"
Get-IfMissing -Url "$hfBase/encoder.int8.onnx" -OutPath (Join-Path $modelDir "encoder.int8.onnx") -MinBytes 50000000
Get-IfMissing -Url "$hfBase/decoder.int8.onnx" -OutPath (Join-Path $modelDir "decoder.int8.onnx") -MinBytes 1000000
Get-IfMissing -Url "$hfBase/joiner.int8.onnx"  -OutPath (Join-Path $modelDir "joiner.int8.onnx")  -MinBytes 1000000
Get-IfMissing -Url "$hfBase/tokens.txt"        -OutPath (Join-Path $modelDir "tokens.txt")        -MinBytes 10000

Write-Output "All TinyASR Korean dependencies ready."
