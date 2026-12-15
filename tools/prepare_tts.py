#!/usr/bin/env python3
"""Normalize Sherpa-ONNX voice directories for the Android JNI bridge."""

from __future__ import annotations

import argparse
import shutil
from pathlib import Path


def normalize_voice(src: Path, dest: Path) -> None:
    dest.mkdir(parents=True, exist_ok=True)
    mapping = {
        "model.onnx": ["model.onnx", "vits.onnx", "*.onnx"],
        "tokens.txt": ["tokens.txt"],
    }
    # Copy tree; rename first onnx to model.onnx if needed.
    for item in src.iterdir():
        target = dest / item.name
        if item.is_dir():
            if target.exists():
                shutil.rmtree(target)
            shutil.copytree(item, target)
        else:
            shutil.copy2(item, target)
    onnx_files = list(dest.glob("*.onnx"))
    if onnx_files and not (dest / "model.onnx").exists():
        shutil.copy2(onnx_files[0], dest / "model.onnx")
    print("Prepared TTS voice at", dest)


def main() -> int:
    p = argparse.ArgumentParser()
    p.add_argument("--en-src", type=Path, required=True)
    p.add_argument("--ja-src", type=Path, required=True)
    p.add_argument("--out", type=Path, default=Path("model_pack/models/tts"))
    args = p.parse_args()
    normalize_voice(args.en_src, args.out / "en")
    normalize_voice(args.ja_src, args.out / "ja")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
