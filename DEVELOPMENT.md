# OfflineTranslator — Developer Guide

Guide for understanding, building, testing, and maintaining this project.

Product overview and short install steps live in [`README.md`](README.md).  
Product/spec requirements live in [`../Java_Android_Offline_Translator_Pipeline.md`](../Java_Android_Offline_Translator_Pipeline.md).  
Licenses: [`LICENSES.md`](LICENSES.md).

---

## 1. What this project is

Fully offline **English ↔ Japanese** Android app (API 26+, **arm64-v8a** only):

| Mode | Pipeline |
|---|---|
| Text | Marian MT (ONNX Runtime Java) + SentencePiece JNI |
| Voice | Silero VAD → whisper.cpp STT → MT → Sherpa TTS (TTS optional / may be stubbed) |
| Camera | Tesseract OCR (Maven AAR) → MT |

**Hard rules**

- No runtime network / model downloads.
- No `INTERNET` permission in the merged manifest.
- **Small APK** + separate **encrypted model pack** (`model_pack_enc/`), not one fat APK with weights.

---

## 2. Repository layout

```text
OfflineTranslator/
├── app/
│   ├── build.gradle                 # SDK/NDK, deps, packaging
│   ├── src/main/
│   │   ├── AndroidManifest.xml
│   │   ├── java/com/translator/     # App (Java only)
│   │   ├── cpp/                     # JNI + CMake + third_party/
│   │   ├── jniLibs/arm64-v8a/       # Prebuilt .so shipped in APK
│   │   ├── assets/                  # model_pack_manifest.json (hashes only)
│   │   └── res/
│   └── .cxx/manual/                 # Local manual native build tree (gitignored)
├── model_pack/                      # Plaintext models (dev machine; encrypt from here)
├── model_pack_enc/                  # Encrypted *.otm pack pushed to devices
├── tools/                           # Model prep, encrypt, push, host protoc/flatc
├── local.properties                 # sdk.dir (gitignored)
├── README.md
└── DEVELOPMENT.md                   # this file
```

### Java packages (`app/src/main/java/com/translator/`)

| Package | Role |
|---|---|
| *(root)* | `TranslatorApp`, `MainActivity` |
| `ui` | Text / Voice / Camera / History / Settings fragments |
| `viewmodel` | MVVM state for text / voice / camera |
| `engine` | Marian ONNX encode/decode, beam search, `ModelManager` |
| `tokenizer` | SentencePiece JNI wrapper + Marian vocab |
| `speech` | VAD / STT / TTS engines + audio I/O |
| `ocr` | CameraX helper + Tesseract engine |
| `security` | Encrypted pack unlock + install |
| `data` | Room history + preferences |
| `utils` | Paths / ensure models installed |

### Native (`app/src/main/cpp/`)

| File | Role |
|---|---|
| `CMakeLists.txt` | Builds `liboffline_translator.so` |
| `sentencepiece_jni.cpp` | Tokenization |
| `whisper_jni.cpp` | STT |
| `sherpa_tts_jni.cpp` | TTS (stub if `OT_WITH_SHERPA_TTS=OFF`) |
| `tesseract_jni.cpp` | Unused when OCR is Maven AAR (`OT_WITH_TESSERACT=OFF`) |
| `pack_crypto_jni.cpp` | Package-gated pack key unlock |
| `pack_key_obf.inc` | Auto-generated obfuscated key (from encrypt script) |
| `third_party/` | Vendored sentencepiece, whisper.cpp, sherpa-onnx, … |

---

## 3. Architecture (runtime)

```text
UI (Fragments) → ViewModels → ExecutorService
                              ↓
                    AssetUtils.ensureModelsReady()
                              ↓
              ModelPackInstaller (decrypt + SHA-256 verify)
                              ↓
         filesDir/{models,tessdata}/  ← app-private plaintext
                              ↓
   ┌──────────────┬───────────────┬──────────────┐
   Text: ONNX MT  Voice: VAD/STT  Camera: OCR
   + SPM JNI      + whisper JNI   + Tesseract AAR
                  (+ TTS JNI)          ↓
                              MarianTranslationEngine
```

**On-device paths**

| Path | Purpose |
|---|---|
| `/sdcard/Android/data/com.translator.offline/files/model_pack_enc/` | Staging for adb-pushed `*.otm` |
| `/data/data/com.translator.offline/files/models/` | Decrypted NMT / VAD / STT / TTS |
| `/data/data/com.translator.offline/files/tessdata/` | Decrypted OCR data |
| APK `assets/model_pack_manifest.json` | Expected SHA-256 + pack id |

Engines resolve models under internal `filesDir`, never from the APK assets tree (weights are not in the APK).

---

## 4. Prerequisites

| Tool | Version / notes |
|---|---|
| JDK | **17** |
| Android SDK | Platform **34**, build-tools **34.x**, platform-tools |
| NDK | **27.0.12077973** (required for C++ `<ranges>` / SentencePiece+absl) |
| CMake | **3.31.5** (3.24+ if re-enabling Sherpa WHOLE_ARCHIVE) |
| Host tools | `tools/host-bin/protoc`, `tools/host-bin/flatc` for SPM cross-compile |
| Device | **arm64-v8a** physical device preferred (emulator needs KVM) |
| Disk | Model pack ~2 GB encrypted; native trees + SDK are large |

### SDK install (cmdline)

```bash
export ANDROID_HOME=$HOME/Android/Sdk   # or your path
export PATH="$ANDROID_HOME/cmdline-tools/latest/bin:$ANDROID_HOME/platform-tools:$PATH"

sdkmanager --install \
  "platforms;android-34" \
  "build-tools;34.0.0" \
  "ndk;27.0.12077973" \
  "cmake;3.31.5" \
  "platform-tools" \
  "emulator" \
  "system-images;android-34;google_apis;x86_64"
```

Wire the project:

```bash
cp local.properties.example local.properties
# set: sdk.dir=/absolute/path/to/Android/Sdk
```

---

## 5. Day-one build & device setup

### 5.1 Build APK (current default)

Gradle currently ships **prebuilt** `jniLibs` (Gradle `externalNativeBuild` is disabled until host protoc/flatc is wired into AGP cmake reliably).

```bash
cd OfflineTranslator
./gradlew :app:assembleDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

Debug APK is typically ~20–25 MB (code + native libs, no weights).

### 5.2 Push encrypted models

```bash
./tools/push_models.sh
```

First launch decrypts into app-private storage and verifies hashes. Settings shows pack id / install status.

### 5.3 Airplane-mode smoke

1. Enable airplane mode.
2. Text: EN→JA and JA→EN short sentences.
3. Voice: record → transcript → translation (TTS may be stubbed — see §9).
4. Camera: photograph printed EN/JA text → OCR → translation.

---

## 6. Encrypted model pack (maintainers)

### Format (`.otm`)

```text
magic[4]="OTM1" | iv[16] | ciphertext[N] | hmac_sha256[32]
AES-256-CTR + HMAC-SHA256 (encrypt-then-MAC)
```

### Encrypt (after updating plaintext under `model_pack/`)

```bash
python3 -m venv tools/.venv
tools/.venv/bin/pip install -r tools/requirements.txt cryptography

# Place plaintext files per model_pack/ASSETS.md, then:
tools/.venv/bin/python tools/encrypt_model_pack.py --delete-src
```

**Outputs (must stay in sync)**

| Output | Consumed by |
|---|---|
| `model_pack_enc/` | Device via `push_models.sh` |
| `app/src/main/assets/model_pack_manifest.json` | APK integrity checks |
| `app/src/main/cpp/pack_key_obf.inc` | JNI key unlock |
| `tools/secrets/pack.key` | **Gitignored** developer secret |

Then **rebuild the APK** so native key + baked manifest match the pack.

Key unlock is gated to package id `com.translator.offline` in `pack_crypto_jni.cpp`. Changing `applicationId` requires updating that constant and retesting.

### Security expectations

- Stops casual USB/adb substitution of plaintext ONNX.
- Does **not** stop a determined attacker with root / RE of the `.so`.
- Integrity (HMAC + SHA-256 vs APK manifest) is the operational guarantee.

---

## 7. Model preparation (PC tools)

Work from a venv (`tools/.venv`). Scripts write into `model_pack/` (then encrypt).

| Script | Purpose |
|---|---|
| `export_models.py` | Export OPUS / Marian ONNX + tokenizer files |
| `quantize_models.py` | Optional INT8 / size reduction |
| `prepare_vad.py` | Silero VAD ONNX |
| `prepare_whisper.py` | whisper.cpp ggml weights |
| `prepare_tts.py` | Sherpa-compatible EN/JA voices |
| `prepare_ocr.py` | tessdata |
| `validate_models.py` | Layout / presence checks |
| `smoke_nmt.py` | PC ONNX NMT smoke |
| `fetch_tokenizers.py` | Tokenizer helpers |
| `benchmark.py` | Latency / quality helpers |
| `fetch_native_deps.sh` | Clone sentencepiece / whisper / sherpa into `cpp/third_party/` |

Expected plaintext layout: [`model_pack/ASSETS.md`](model_pack/ASSETS.md).

**NMT checkpoints (do not swap casually)**

- EN→JA: `Helsinki-NLP/opus-tatoeba-en-ja` (not `opus-mt-en-jap`)
- JA→EN: `Helsinki-NLP/opus-mt-ja-en`

---

## 8. Native library build

### Current production path (prebuilt jniLibs)

1. Native libs live in `app/src/main/jniLibs/arm64-v8a/`.
2. `app/build.gradle` has **`externalNativeBuild` disabled**.
3. `./gradlew :app:assembleDebug` packages those `.so` files.

Required runtime deps of `liboffline_translator.so` include (among others):  
`libwhisper.so`, `libggml*.so`, many `libabsl_*.so`, `libomp.so`, `libc++_shared.so`.  
ONNX Runtime and Tesseract also ship their own `.so` from Maven AARs.

### Rebuilding native from source

```bash
./tools/fetch_native_deps.sh

export ANDROID_NDK=$ANDROID_HOME/ndk/27.0.12077973
export SPM_PROTOC_EXECUTABLE="$PWD/tools/host-bin/protoc"
export SPM_FLATC_EXECUTABLE="$PWD/tools/host-bin/flatc"

BUILD=app/.cxx/manual/arm64-v8a
cmake -S app/src/main/cpp -B "$BUILD" \
  -DCMAKE_TOOLCHAIN_FILE=$ANDROID_NDK/build/cmake/android.toolchain.cmake \
  -DANDROID_ABI=arm64-v8a \
  -DANDROID_PLATFORM=android-26 \
  -DANDROID_STL=c++_shared \
  -DCMAKE_BUILD_TYPE=Release \
  -DOT_WITH_SENTENCEPIECE=ON \
  -DOT_WITH_WHISPER=ON \
  -DOT_WITH_SHERPA_TTS=OFF \
  -DOT_WITH_TESSERACT=OFF \
  -DSPM_PROTOC_EXECUTABLE=$SPM_PROTOC_EXECUTABLE \
  -DSPM_FLATC_EXECUTABLE=$SPM_FLATC_EXECUTABLE

cmake --build "$BUILD" -j$(nproc)

# Copy liboffline_translator.so + transitive shared deps into jniLibs
JNILIBS=app/src/main/jniLibs/arm64-v8a
cp -f "$BUILD"/liboffline_translator.so "$JNILIBS/"
# Also copy whisper/ggml/absl/omp/c++_shared as needed (check NEEDED with llvm-readelf)
```

**Important**

- Android-built `protoc`/`flatc` cannot run on the host — always use `tools/host-bin/*`.
- NDK **25** is insufficient (`<ranges>`); use **27**.
- Future dirty builds: if ninja fails on weird timestamps under ggml, `touch` the offending generated headers and rebuild.
- Prefer linking absl **statically** long-term to shrink jniLibs; today many `libabsl_*.so` are packaged.

### Re-enabling Gradle cmake

Restore `externalNativeBuild { cmake { … } }` in `app/build.gradle` and pass the same `-DOT_*` flags + host tool paths. Only do this after confirming AGP invokes cmake with `SPM_PROTOC_EXECUTABLE` / `SPM_FLATC_EXECUTABLE` set.

---

## 9. Feature flags & known gaps

| Flag | Default | Meaning |
|---|---|---|
| `OT_WITH_SENTENCEPIECE` | ON | Marian tokenization |
| `OT_WITH_WHISPER` | ON | STT |
| `OT_WITH_SHERPA_TTS` | **OFF** | In-tree Sherpa is heavy; TTS JNI stubs when off |
| `OT_WITH_TESSERACT` | **OFF** | OCR via `cz.adaptech.tesseract4android` AAR instead |

When a native feature is OFF, JNI stubs throw clear `IllegalStateException`s rather than crashing silently.

**Current intentional gaps**

- Sherpa TTS not linked in the default APK (voice path may lack speak-out).
- Emulator QA on hosts **without KVM** is unreliable (TCG boot often never reaches `sys.boot_completed`). Prefer physical arm64 devices.

---

## 10. Dependencies (Gradle)

Pinned in `app/build.gradle`:

- AndroidX AppCompat / Material / Navigation / CameraX / Room / Lifecycle  
- `com.microsoft.onnxruntime:onnxruntime-android:1.17.3`  
- `cz.adaptech.tesseract4android:tesseract4android:4.9.0` (via JitPack — `settings.gradle` must include `https://jitpack.io`)

OCR uses `TessBaseAPI.recycle()` (not deprecated `end()`). ONNX `close()` paths catch `OrtException`.

---

## 11. Testing checklist

### Host

```bash
tools/.venv/bin/python tools/validate_models.py
tools/.venv/bin/python tools/smoke_nmt.py --assets model_pack/models
./gradlew :app:assembleDebug
```

### Device

```bash
adb install -r app/build/outputs/apk/debug/app-debug.apk
./tools/push_models.sh
adb logcat -s ModelPackInstaller:* Marian*:TranslatorApp:*
```

### Regression after pack changes

1. Re-encrypt → new `pack_id`.
2. Rebuild APK (manifest + `pack_key_obf.inc`).
3. Reinstall APK + re-push pack.
4. Confirm Settings pack id matches and decrypt succeeds.
5. Airplane-mode text/voice/camera smoke.

### AVD (optional)

```bash
avdmanager create avd -n ot_api34 -k "system-images;android-34;google_apis;x86_64" -d pixel_6
emulator -avd ot_api34 -gpu swiftshader_indirect   # needs /dev/kvm for usable boots
```

---

## 12. Maintenance playbook

| Change | Steps |
|---|---|
| Java UI / engine only | Edit Java → `assembleDebug` → install |
| Native JNI / SPM / whisper | Rebuild `.so` (§8) → copy jniLibs → `assembleDebug` |
| New/updated models | Update `model_pack/` → encrypt → rebuild APK → push |
| Bump ONNX Runtime | Change Gradle dep → validate opset with exported graphs |
| Bump NDK | Update `ndkVersion` + rebuild all native libs |
| Enable TTS | Vendor sherpa, set `OT_WITH_SHERPA_TTS=ON`, fix cmake, ship new `.so` |
| Change `applicationId` | Update manifest/Gradle **and** `kExpectedPackage` in `pack_crypto_jni.cpp` |

### Do not commit

- `local.properties`
- `tools/secrets/`
- `tools/.venv/`, `tools/_downloads/`
- Large plaintext packs if policy excludes them (see `.gitignore` comments)
- Accidental `INTERNET` permission (strip in manifest with `tools:node="remove"`)

### Disk hygiene

SDK + NDK + system images + `model_pack*` + `.cxx` grow quickly. Clean old NDK versions and unused system images when space is tight.

---

## 13. Troubleshooting

| Symptom | Likely cause | Fix |
|---|---|---|
| “Encrypted model pack not found” | Pack not pushed | `./tools/push_models.sh` |
| HMAC / SHA-256 failure | Pack ≠ APK manifest/key | Re-encrypt + rebuild APK together |
| `pack_key_obf.inc missing` | Encrypt never run | Run `encrypt_model_pack.py` |
| UnsatisfiedLinkError | Missing transitive `.so` | `llvm-readelf -d liboffline_translator.so \| grep NEEDED` and copy into jniLibs |
| SPM cmake “Exec format error” | Android protoc on host | Use `tools/host-bin/protoc` + `flatc` |
| `<ranges>` compile errors | Old NDK | Use NDK 27 |
| Tess `end()` / compile error | API rename | Use `recycle()` |
| OrtException on close | Double-close / ORT quirk | Catch around `close()` |
| Emulator never boots | No KVM | Use physical device or KVM host |
| Fat APK again | Models in assets | Keep weights only in `model_pack_enc/` |

---

## 14. Coding conventions

- **Java only** in the app module (no Kotlin/Flutter).
- MVVM: Fragments observe ViewModels; heavy work on `TranslatorApp`’s `ExecutorService`.
- Engines implement small interfaces (`TranslationEngine`, `SttEngine`, …) and `AutoCloseable`.
- Prefer clear failures over silent stubs when models/native features are missing.
- Keep the APK free of weights; treat encrypt → manifest → key as one atomic release step.

---

## 15. Quick reference commands

```bash
# SDK path
export ANDROID_HOME=/path/to/Android/Sdk
export PATH="$ANDROID_HOME/platform-tools:$PATH"

# APK
./gradlew :app:assembleDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk

# Models
tools/.venv/bin/python tools/encrypt_model_pack.py --delete-src
./tools/push_models.sh

# Native deps
./tools/fetch_native_deps.sh

# Logs
adb logcat -s ModelPackInstaller:* WhisperSttEngine:* MarianTranslationEngine:*
```

When in doubt: **APK and encrypted pack are a pair** — never ship one without regenerating the other after crypto or model changes.
