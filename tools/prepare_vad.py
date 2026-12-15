#!/usr/bin/env python3
"""Copy Silero VAD ONNX into assets (download separately; license check required)."""

from __future__ import annotations

import argparse
import shutil
from pathlib import Path


def main() -> int:
    p = argparse.ArgumentParser()
    p.add_argument("--src", type=Path, required=True, help="Path to silero_vad.onnx")
    p.add_argument("--out", type=Path, default=Path("model_pack/models/vad"))
    args = p.parse_args()
    args.out.mkdir(parents=True, exist_ok=True)
    dest = args.out / "silero_vad.onnx"
    shutil.copy2(args.src, dest)
    print("Copied", dest)
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
