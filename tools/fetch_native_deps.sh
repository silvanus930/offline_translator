#!/usr/bin/env bash
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
TP="$ROOT/app/src/main/cpp/third_party"
mkdir -p "$TP"
cd "$TP"

clone_if_missing() {
  local name="$1"
  local url="$2"
  if [[ -d "$name/.git" ]]; then
    echo "OK $name"
  else
    echo "Cloning $name..."
    git clone --depth 1 "$url" "$name"
  fi
}

clone_if_missing sentencepiece https://github.com/google/sentencepiece.git
clone_if_missing whisper.cpp https://github.com/ggerganov/whisper.cpp.git
clone_if_missing sherpa-onnx https://github.com/k2-fsa/sherpa-onnx.git

echo "Done. For Tesseract/Leptonica see third_party/README.md (optional, larger build)."
echo "Enable Sherpa/Tesseract in app/build.gradle cmake arguments when ready."
