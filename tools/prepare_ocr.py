#!/usr/bin/env python3
"""Copy Tesseract traineddata into assets/tessdata."""

from __future__ import annotations

import argparse
import shutil
from pathlib import Path


def main() -> int:
    p = argparse.ArgumentParser()
    p.add_argument("--tessdata", type=Path, required=True, help="Folder containing *.traineddata")
    p.add_argument("--out", type=Path, default=Path("model_pack/tessdata"))
    args = p.parse_args()
    args.out.mkdir(parents=True, exist_ok=True)
    for name in ("eng.traineddata", "jpn.traineddata", "jpn_vert.traineddata"):
        src = args.tessdata / name
        if src.exists():
            shutil.copy2(src, args.out / name)
            print("Copied", name)
        else:
            print("Missing (skipped):", name)
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
