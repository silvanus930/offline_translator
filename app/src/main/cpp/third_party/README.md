# Native third-party dependencies

The Java app links a single shared library `liboffline_translator.so` built by `CMakeLists.txt`.

Clone dependencies into this folder **before** the first Android NDK build:

```bash
# From OfflineTranslator/
./tools/fetch_native_deps.sh
```

Or manually:

| Folder | Repo | Required for |
|---|---|---|
| `sentencepiece/` | https://github.com/google/sentencepiece | Marian tokenization |
| `whisper.cpp/` | https://github.com/ggerganov/whisper.cpp | Offline STT |
| `sherpa-onnx/` | https://github.com/k2-fsa/sherpa-onnx | Offline TTS (optional CMake flag) |
| `tesseract/` + `leptonica/` | tesseract-ocr / DanBloomberg | Offline OCR (optional CMake flag) |

### CMake flags (in `app/build.gradle` → `externalNativeBuild.cmake.arguments`)

- `-DOT_WITH_SENTENCEPIECE=ON` (default)
- `-DOT_WITH_WHISPER=ON` (default)
- `-DOT_WITH_SHERPA_TTS=ON` (enable after vendoring sherpa-onnx)
- `-DOT_WITH_TESSERACT=ON` (enable after vendoring tesseract+leptonica)

Without vendored sources, the project still compiles JNI stubs that throw clear `IllegalStateException`s at runtime explaining what is missing.
