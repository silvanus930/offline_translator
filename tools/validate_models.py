#!/usr/bin/env python3
"""Validate bundled NMT assets. Prefer tools/smoke_nmt.py for ONNX decode checks."""

from __future__ import annotations

import argparse
import subprocess
import sys
from pathlib import Path


def main() -> int:
    root = Path(__file__).resolve().parents[1]
    p = argparse.ArgumentParser(description=__doc__)
    p.add_argument(
        "--hf-reference",
        action="store_true",
        help="Also run Hugging Face transformers pipelines (needs network/cache).",
    )
    p.add_argument("--en", default="Hello, how are you?")
    p.add_argument("--ja", default="こんにちは")
    args = p.parse_args()

    smoke = root / "tools" / "smoke_nmt.py"
    cmd = [sys.executable, str(smoke), "--en", args.en, "--ja", args.ja]
    print("+", " ".join(cmd), flush=True)
    rc = subprocess.call(cmd)
    if rc != 0:
        return rc

    if args.hf_reference:
        from transformers import pipeline

        print("=== HF reference ===")
        en_ja = pipeline("translation", model="Helsinki-NLP/opus-tatoeba-en-ja")
        ja_en = pipeline("translation", model="Helsinki-NLP/opus-mt-ja-en")
        print("en-ja ref:", en_ja(args.en))
        print("ja-en ref:", ja_en(args.ja))
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
