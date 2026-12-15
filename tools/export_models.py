#!/usr/bin/env python3
"""Export Helsinki-NLP OPUS-MT EN<->JA to ONNX and copy tokenizer files into Android assets."""

from __future__ import annotations

import argparse
import shutil
import subprocess
import sys
from pathlib import Path


ROOT = Path(__file__).resolve().parents[1]
ASSETS = ROOT / "model_pack" / "models"


def run(cmd: list[str]) -> None:
    print("+", " ".join(cmd), flush=True)
    subprocess.check_call(cmd)


def export_one(model_id: str, dest: Path) -> None:
    dest.mkdir(parents=True, exist_ok=True)
    # Prefer optimum-cli if present
    try:
        run(
            [
                sys.executable,
                "-m",
                "optimum.commands.optimum_cli",
                "export",
                "onnx",
                "--model",
                model_id,
                "--task",
                "text2text-generation-with-past",
                str(dest),
            ]
        )
    except Exception:
        # Fallback: optimum-cli entrypoint
        run(
            [
                "optimum-cli",
                "export",
                "onnx",
                "--model",
                model_id,
                "--task",
                "text2text-generation-with-past",
                str(dest),
            ]
        )


def copy_into_assets(src: Path, name: str) -> None:
    out = ASSETS / name
    out.mkdir(parents=True, exist_ok=True)
    for pattern in (
        "encoder_model.onnx",
        "encoder_model.onnx_data",
        "decoder_model.onnx",
        "decoder_model.onnx_data",
        "decoder_with_past_model.onnx",
        "decoder_with_past_model.onnx_data",
        "vocab.json",
        "config.json",
        "generation_config.json",
        "tokenizer_config.json",
        "source.spm",
        "target.spm",
        "*.model",
        "spiece.model",
    ):
        for f in src.glob(pattern):
            shutil.copy2(f, out / f.name)
            print("copied", f.name, "->", out)

    # Helsinki OPUS-MT often ships sentencepiece as source.spm/target.spm after export,
    # or as *.model from the HF snapshot. Also copy any .spm files.
    for f in src.rglob("*.spm"):
        shutil.copy2(f, out / f.name)
        print("copied", f.name)

    # If exporter left tokenizer files under nested dirs, lift common ones.
    for name_file in ("source.spm", "target.spm", "vocab.json"):
        if not (out / name_file).exists():
            found = list(src.rglob(name_file))
            if found:
                shutil.copy2(found[0], out / name_file)
                print("lifted", name_file)


def main() -> int:
    p = argparse.ArgumentParser()
    p.add_argument("--work", type=Path, default=ROOT / "tools" / "_downloads" / "onnx_export")
    # opus-mt-en-jap is Bible-domain and unsuitable for general EN→JA.
    # Tatoeba EN→JA is Marian and quality-validated for everyday phrases.
    p.add_argument("--en-ja", default="Helsinki-NLP/opus-tatoeba-en-ja")
    p.add_argument("--ja-en", default="Helsinki-NLP/opus-mt-ja-en")
    args = p.parse_args()

    pairs = (("en-ja", args.en_ja), ("ja-en", args.ja_en))
    for name, model in pairs:
        dest = args.work / name
        print("=== Exporting", model, "->", dest, flush=True)
        export_one(model, dest)
        copy_into_assets(dest, name)
        # Sanity
        need = ["encoder_model.onnx", "decoder_model.onnx", "decoder_with_past_model.onnx", "vocab.json"]
        missing = [n for n in need if not (ASSETS / name / n).exists()]
        if missing:
            print("WARNING missing after export:", missing)
            print("Files in export dir:")
            for f in sorted(dest.rglob("*")):
                if f.is_file():
                    print(" ", f.relative_to(dest), f.stat().st_size)
        else:
            print("OK assets ready for", name)
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
