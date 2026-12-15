APK does not contain model weights.

Baked into this APK:
  - model_pack_manifest.json  (SHA-256 of every plaintext file)

On device, push encrypted model_pack_enc/ via tools/push_models.sh.
The app decrypts with a native package-gated key into private app storage.
