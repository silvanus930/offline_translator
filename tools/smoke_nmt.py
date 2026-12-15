#!/usr/bin/env python3
"""PC-side Marian ONNX smoke test for en-ja and ja-en assets (mirrors Java tokenizer)."""

from __future__ import annotations

import argparse
import json
from pathlib import Path

import numpy as np
import onnxruntime as ort
import sentencepiece as spm


def load_vocab(path: Path) -> tuple[dict[str, int], dict[int, str]]:
    raw = json.loads(path.read_text(encoding="utf-8"))
    if isinstance(raw, dict):
        piece_to_id = {str(k): int(v) for k, v in raw.items()}
    elif isinstance(raw, list):
        piece_to_id = {str(p): i for i, p in enumerate(raw)}
    else:
        raise ValueError("Unsupported vocab.json")
    id_to_piece = {v: k for k, v in piece_to_id.items()}
    return piece_to_id, id_to_piece


def special_ids(model_dir: Path) -> tuple[int, int, int]:
    gen = json.loads((model_dir / "generation_config.json").read_text(encoding="utf-8"))
    pad = int(gen["pad_token_id"])
    bos = int(gen.get("decoder_start_token_id", pad))
    eos = int(gen.get("eos_token_id", 0))
    return pad, bos, eos


def encode_source(
    text: str,
    sp_src: spm.SentencePieceProcessor,
    piece_to_id: dict[str, int],
    eos_id: int,
    unk_id: int = 1,
) -> np.ndarray:
    pieces = sp_src.encode(text.strip(), out_type=str)
    ids = [piece_to_id.get(p, unk_id) for p in pieces]
    ids.append(eos_id)
    return np.array([ids], dtype=np.int64)


def decode_target(
    ids: list[int],
    id_to_piece: dict[int, str],
    pad_id: int,
    eos_id: int,
) -> str:
    parts: list[str] = []
    for i in ids:
        if i in (pad_id, eos_id):
            continue
        piece = id_to_piece.get(i)
        if piece is None or piece in ("</s>", "<pad>", "<unk>"):
            continue
        parts.append(piece)
    joined = "".join(parts).replace("\u2581", " ").replace("▁", " ")
    return " ".join(joined.split()).strip()


def present_to_past_name(present_name: str) -> str:
    if not present_name.startswith("present."):
        raise ValueError(present_name)
    return "past_key_values." + present_name[len("present.") :]


def select_next(logits: np.ndarray, pad_id: int) -> int:
    row = logits[0, -1].copy()
    if 0 <= pad_id < row.shape[0]:
        row[pad_id] = -1e9
    return int(np.argmax(row))


def greedy_translate(model_dir: Path, text: str, max_new_tokens: int = 64) -> str:
    enc_path = model_dir / "encoder_model.onnx"
    dec_path = model_dir / "decoder_model.onnx"
    past_path = model_dir / "decoder_with_past_model.onnx"
    vocab_path = model_dir / "vocab.json"
    for p in (enc_path, dec_path, past_path, vocab_path, model_dir / "source.spm", model_dir / "target.spm"):
        if not p.exists():
            raise FileNotFoundError(p)

    pad_id, bos_id, eos_id = special_ids(model_dir)
    piece_to_id, id_to_piece = load_vocab(vocab_path)
    sp_src = spm.SentencePieceProcessor(model_file=str(model_dir / "source.spm"))

    opts = ort.SessionOptions()
    opts.intra_op_num_threads = 2
    enc = ort.InferenceSession(str(enc_path), opts, providers=["CPUExecutionProvider"])
    dec = ort.InferenceSession(str(dec_path), opts, providers=["CPUExecutionProvider"])
    past = ort.InferenceSession(str(past_path), opts, providers=["CPUExecutionProvider"])

    input_ids = encode_source(text, sp_src, piece_to_id, eos_id)
    attention = np.ones_like(input_ids, dtype=np.int64)
    encoder_hidden = enc.run(None, {"input_ids": input_ids, "attention_mask": attention})[0]

    outs0 = dec.run(
        None,
        {
            "input_ids": np.array([[bos_id]], dtype=np.int64),
            "encoder_hidden_states": encoder_hidden,
            "encoder_attention_mask": attention,
        },
    )
    past_feed: dict[str, np.ndarray] = {}
    for out_meta, val in zip(dec.get_outputs()[1:], outs0[1:]):
        past_feed[present_to_past_name(out_meta.name)] = val

    next_id = select_next(outs0[0], pad_id)
    out_ids: list[int] = []
    if next_id == eos_id:
        return ""
    out_ids.append(next_id)

    past_out_names = [o.name for o in past.get_outputs()[1:]]
    for _ in range(max_new_tokens - 1):
        feed: dict[str, np.ndarray] = {
            "input_ids": np.array([[next_id]], dtype=np.int64),
            "encoder_attention_mask": attention,
        }
        for name in (i.name for i in past.get_inputs()):
            if name.startswith("past_key_values."):
                feed[name] = past_feed[name]
        outs = past.run(None, feed)
        for out_name, val in zip(past_out_names, outs[1:]):
            past_feed[present_to_past_name(out_name)] = val
        next_id = select_next(outs[0], pad_id)
        if next_id == eos_id:
            break
        out_ids.append(next_id)

    return decode_target(out_ids, id_to_piece, pad_id, eos_id)


def main() -> int:
    root = Path(__file__).resolve().parents[1]
    default_assets = root / "model_pack" / "models"
    p = argparse.ArgumentParser(description=__doc__)
    p.add_argument("--assets", type=Path, default=default_assets)
    p.add_argument("--en", default="Hello, how are you?")
    p.add_argument("--ja", default="こんにちは")
    args = p.parse_args()

    ok = True
    for folder, text in (("en-ja", args.en), ("ja-en", args.ja)):
        model_dir = args.assets / folder
        print(f"=== {folder} ===")
        print(f"in:  {text}")
        try:
            out = greedy_translate(model_dir, text)
            print(f"out: {out}")
            if not out.strip():
                print("FAIL: empty output")
                ok = False
            else:
                print("OK")
        except Exception as e:
            print(f"FAIL: {e}")
            ok = False
    return 0 if ok else 1


if __name__ == "__main__":
    raise SystemExit(main())
