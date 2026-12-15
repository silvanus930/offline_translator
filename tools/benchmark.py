#!/usr/bin/env python3
"""Placeholder PC benchmark harness for exported ONNX models."""

from __future__ import annotations

import argparse
import time
from pathlib import Path


def main() -> int:
    p = argparse.ArgumentParser()
    p.add_argument("--model-dir", type=Path, required=True)
    p.add_argument("--runs", type=int, default=5)
    args = p.parse_args()
    print("Model dir:", args.model_dir)
    print("Use onnxruntime on PC to time encoder/decoder once graphs are exported.")
    t0 = time.time()
    for _ in range(args.runs):
        pass
    print(f"Stub finished in {time.time() - t0:.3f}s")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
