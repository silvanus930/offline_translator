#!/usr/bin/env python3
from pathlib import Path
from huggingface_hub import hf_hub_download, list_repo_files

root = Path(__file__).resolve().parents[1] / "app" / "src" / "main" / "assets" / "models"
pairs = {
    "en-ja": "Helsinki-NLP/opus-mt-en-jap",
    "ja-en": "Helsinki-NLP/opus-mt-ja-en",
}
wanted = {
    "vocab.json",
    "source.spm",
    "target.spm",
    "tokenizer_config.json",
    "sentencepiece.bpe.model",
    "source.model",
    "target.model",
}

for name, repo in pairs.items():
    out = root / name
    out.mkdir(parents=True, exist_ok=True)
    files = set(list_repo_files(repo))
    print(name, "files:", sorted(files))
    for f in sorted(files):
        base = f.split("/")[-1]
        if base in wanted or f.endswith(".spm") or base.endswith(".model") or base == "vocab.json":
            path = hf_hub_download(repo_id=repo, filename=f)
            dest = out / base
            dest.write_bytes(Path(path).read_bytes())
            print("saved", dest, dest.stat().st_size)

    # MarianTokenizer expects source.spm/target.spm — map common HF names.
    spm = out / "sentencepiece.bpe.model"
    if spm.exists():
        if not (out / "source.spm").exists():
            (out / "source.spm").write_bytes(spm.read_bytes())
        if not (out / "target.spm").exists():
            (out / "target.spm").write_bytes(spm.read_bytes())
        print("mapped sentencepiece.bpe.model -> source.spm/target.spm")

print("TOKENIZER_FETCH_DONE")
