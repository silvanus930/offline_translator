# Third-party licenses (verify before redistribution)

This application redistributes third-party models and libraries. **Confirm each license and include required notices in the shipped app** before any public release.

| Component | Typical license (verify upstream) | Notes |
|---|---|---|
| Helsinki-NLP OPUS-MT / Tatoeba (`opus-tatoeba-en-ja`, `opus-mt-ja-en`) | Apache-2.0 | Model cards on Hugging Face; do not ship `opus-mt-en-jap` for general use |
| FuguMT (optional) | CC BY-SA 4.0 | Attribution + share-alike |
| ONNX Runtime | MIT | Microsoft |
| SentencePiece | Apache-2.0 | Google |
| whisper.cpp / Whisper weights | MIT / Apache-2.0 (check model) | ggml conversions may differ |
| Silero VAD | See Silero license | ONNX export |
| Sherpa-ONNX + voices | Apache-2.0 / voice-specific | Check each voice pack |
| Tesseract / tessdata | Apache-2.0 | Language data licenses |
| AndroidX / Material | Apache-2.0 | Google |

Add a Settings → Licenses screen (or `assets/licenses/`) with full text before Play Store / public distribution.
