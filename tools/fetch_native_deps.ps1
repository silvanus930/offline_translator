$ErrorActionPreference = "Stop"
$Root = Split-Path -Parent $PSScriptRoot
$Tp = Join-Path $Root "app\src\main\cpp\third_party"
New-Item -ItemType Directory -Force -Path $Tp | Out-Null
Set-Location $Tp

function Clone-IfMissing($Name, $Url) {
    if (Test-Path (Join-Path $Name ".git")) {
        Write-Host "OK $Name"
    } else {
        Write-Host "Cloning $Name..."
        git clone --depth 1 $Url $Name
    }
}

Clone-IfMissing "sentencepiece" "https://github.com/google/sentencepiece.git"
Clone-IfMissing "whisper.cpp" "https://github.com/ggerganov/whisper.cpp.git"
Clone-IfMissing "sherpa-onnx" "https://github.com/k2-fsa/sherpa-onnx.git"

Write-Host "Done. See app/src/main/cpp/third_party/README.md for Tesseract."
