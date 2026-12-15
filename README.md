# Offline EJ Translator (Native Android / Java)

Fully offline English ↔ Japanese translator (text / voice / camera). **No runtime internet.**

## Packaging

| Piece | Contents | Size |
|---|---|---|
| **APK** | App, JNI, **obfuscated pack key**, **SHA-256 manifest** | small |
| **`model_pack_enc/`** | AES-256-CTR encrypted models + HMAC (`.otm`) | ~2 GB |

Plain models are **not** shipped to the device. Only this app (package `com.translator.offline`) can unlock the key in native code, decrypt into **app-private** storage, and verify hashes against the APK manifest. Swapped / “poor” files fail HMAC or SHA-256 and are rejected.

## Build → install → push → use

```bash
cd OfflineTranslator
cp local.properties.example local.properties   # set sdk.dir
./gradlew :app:assembleDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk

# Push encrypted pack (once per device)
./tools/push_models.sh
```

On first launch the app:

1. Reads staging: `/sdcard/Android/data/com.translator.offline/files/model_pack_enc/`
2. Unlocks key in JNI (package-id gated)
3. Decrypts into `/data/data/com.translator.offline/files/{models,tessdata}/`
4. Verifies SHA-256 vs `assets/model_pack_manifest.json`

Then use Text / Voice / Camera offline. Settings shows pack id + install status.

## Re-encrypting models (developers)

```bash
# Place plaintext under model_pack/ then:
tools/.venv/bin/python tools/encrypt_model_pack.py --delete-src
# Writes: model_pack_enc/, app/.../model_pack_manifest.json, pack_key_obf.inc, tools/secrets/pack.key
```

Keep `tools/secrets/pack.key` private (gitignored). Rebuild the APK after re-encrypt so the native key + manifest match the pack.

## Security notes

- Stops casual USB/adb substitution of plaintext ONNX.
- Does **not** stop a determined attacker who extracts the key from a rooted device / reverse-engineered `.so`.
- Integrity (HMAC + SHA-256) is the main guarantee that only your published pack runs.

## Requirements

Android SDK 34 + NDK + CMake 3.22+, JDK 17, ARM64 device, `adb`.

## Spec & developer guide

- Product/spec: [`../Java_Android_Offline_Translator_Pipeline.md`](../Java_Android_Offline_Translator_Pipeline.md)
- Full development & maintenance guide: [`DEVELOPMENT.md`](DEVELOPMENT.md)
