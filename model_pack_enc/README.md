# Encrypted model pack (OTM1)

Push this folder to the device with `../tools/push_models.sh`.

- Cipher: AES-256-CTR + HMAC-SHA256 (encrypt-then-MAC)
- Extension: `*.otm`
- Manifest: `manifest.json` (also baked into the APK)

Only app `com.translator.offline` can unlock the decryption key via JNI.
