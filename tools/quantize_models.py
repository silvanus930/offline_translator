#!/usr/bin/env python3
"""Dynamic INT8 quantization helper for exported Marian ONNX graphs."""

from __future__ import annotations

import argparse
from pathlib import Path

from onnxruntime.quantization import QuantType, quantize_dynamic


def quantize_file(src: Path, dest: Path) -> None:
    dest.parent.mkdir(parents=True, exist_ok=True)
    quantize_dynamic(model_input=str(src), model_output=str(dest), weight_type=QuantType.QInt8)
    print(f"Quantized {src} -> {dest}")


def main() -> int:
    p = argparse.ArgumentParser()
    p.add_argument("model_dir", type=Path)
    p.add_argument("--out", type=Path, default=None)
    args = p.parse_args()
    out = args.out or (args.model_dir / "int8")
    for name in (
        "encoder_model.onnx",
        "decoder_model.onnx",
        "decoder_with_past_model.onnx",
    ):
        src = args.model_dir / name
        if src.exists():
            quantize_file(src, out / name)
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
