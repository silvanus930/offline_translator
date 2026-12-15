#!/usr/bin/env python3
"""Download helper for whisper.cpp ggml models into assets/models/stt."""

from __future__ import annotations

import argparse
import hashlib
import urllib.request
from pathlib import Path

HF = "https://huggingface.co/ggerganov/whisper.cpp/resolve/main"

# Prefer quantized multilingual base for mobile size.
DEFAULT_MODEL = "ggml-base-q5_1.bin"


def sha256(path: Path) -> str:
    h = hashlib.sha256()
    with path.open("rb") as f:
        for chunk in iter(lambda: f.read(1024 * 1024), b""):
            h.update(chunk)
    return h.hexdigest()


def main() -> int:
    p = argparse.ArgumentParser()
    p.add_argument("--out", type=Path, default=Path("model_pack/models/stt"))
    p.add_argument("--model", default=DEFAULT_MODEL, help="Filename under ggerganov/whisper.cpp")
    p.add_argument("--download", action="store_true", help="Download the model into --out")
    args = p.parse_args()
    args.out.mkdir(parents=True, exist_ok=True)

    readme = args.out / "README.txt"
    readme.write_text(
        f"Preferred STT model: {DEFAULT_MODEL}\n"
        f"Source: {HF}/\n"
        "Verify SHA-256 and MIT license before redistribution.\n",
        encoding="utf-8",
    )

    if args.download:
        url = f"{HF}/{args.model}"
        dest = args.out / args.model
        print(f"Downloading {url} -> {dest}")
        urllib.request.urlretrieve(url, dest)
        print(f"OK {dest.stat().st_size} bytes sha256={sha256(dest)}")
    else:
        print(readme.read_text(encoding="utf-8"))
        print("Re-run with --download to fetch the preferred model.")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
