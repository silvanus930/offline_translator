#!/usr/bin/env bash
# Push the ENCRYPTED model pack to a connected Android device.
set -euo pipefail

ROOT="$(cd "$(dirname "$0")/.." && pwd)"
PACK="$ROOT/model_pack_enc"
PKG="${PACKAGE_ID:-com.translator.offline}"

if [[ ! -d "$PACK" ]] || [[ ! -f "$PACK/manifest.json" ]]; then
  echo "Missing encrypted pack at $PACK" >&2
  echo "Build it with:  tools/.venv/bin/python tools/encrypt_model_pack.py --delete-src" >&2
  exit 1
fi

if ! command -v adb >/dev/null 2>&1; then
  echo "adb not found. Install Android platform-tools." >&2
  exit 1
fi

echo "Waiting for device..."
adb wait-for-device

EXT_ROOT="/sdcard/Android/data/${PKG}/files/model_pack_enc"
echo "Target: $EXT_ROOT"
adb shell mkdir -p "$EXT_ROOT"

echo "Pushing encrypted model_pack_enc/ (may take several minutes)..."
adb push "$PACK/." "$EXT_ROOT/"

echo
echo "Done. First app launch decrypts into app-private storage and verifies SHA-256."
echo "Staging listing:"
adb shell "ls -la $EXT_ROOT | head"
