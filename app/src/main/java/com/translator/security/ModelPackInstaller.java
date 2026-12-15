package com.translator.security;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.Log;

import com.translator.utils.AssetUtils;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

/**
 * Installs the encrypted model pack into app-private internal storage after
 * HMAC decrypt + SHA-256 verify against the APK-baked manifest.
 */
public final class ModelPackInstaller {
    private static final String TAG = "ModelPackInstaller";
    private static final String PREFS = "model_pack_install";
    private static final String KEY_PACK_ID = "installed_pack_id";
    private static final String MANIFEST_ASSET = "model_pack_manifest.json";

    private ModelPackInstaller() {
    }

    /** Internal decrypted roots (not world-readable). */
    public static File installedModelsRoot(Context context) {
        return new File(context.getFilesDir(), "models");
    }

    public static File installedTessdataRoot(Context context) {
        return new File(context.getFilesDir(), "tessdata");
    }

    /** Staging area for adb-pushed *.otm files. */
    public static File encryptedStagingRoot(Context context) {
        File ext = context.getExternalFilesDir(null);
        if (ext != null) {
            return new File(ext, "model_pack_enc");
        }
        return new File(context.getFilesDir(), "model_pack_enc");
    }

    public static synchronized void ensureInstalled(Context context) throws Exception {
        Context app = context.getApplicationContext();
        JSONObject manifest = loadApkManifest(app);
        String packId = manifest.getString("pack_id");
        SharedPreferences prefs = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        String installed = prefs.getString(KEY_PACK_ID, "");

        if (packId.equals(installed) && quickReady(app) && verifyInstalled(app, manifest, true)) {
            Log.i(TAG, "Encrypted pack already installed: " + packId);
            return;
        }

        File staging = encryptedStagingRoot(app);
        if (!staging.isDirectory()) {
            throw new IOException(
                    "Encrypted model pack not found.\n"
                            + "Push model_pack_enc/ with ./tools/push_models.sh\n"
                            + "Expected: " + staging.getAbsolutePath());
        }

        JSONArray files = manifest.getJSONArray("files");
        Log.i(TAG, "Decrypting " + files.length() + " files into internal storage…");
        for (int i = 0; i < files.length(); i++) {
            JSONObject entry = files.getJSONObject(i);
            String rel = entry.getString("path");
            String encRel = entry.optString("enc_path", rel + ".otm");
            String expectSha = entry.getString("sha256");
            long expectBytes = entry.getLong("bytes");

            File encFile = new File(staging, encRel);
            if (!encFile.isFile()) {
                // also accept flat staging without nested enc_path mismatch
                throw new IOException("Missing encrypted file: " + encFile.getAbsolutePath());
            }

            File out = resolveInstalledPath(app, rel);
            File parent = out.getParentFile();
            if (parent != null && !parent.exists() && !parent.mkdirs()) {
                throw new IOException("Cannot create " + parent);
            }

            ModelPackCrypto.decryptFile(app, encFile, out);
            if (out.length() != expectBytes) {
                //noinspection ResultOfMethodCallIgnored
                out.delete();
                throw new IOException("Size mismatch after decrypt: " + rel);
            }
            String actual = AssetUtils.sha256File(out);
            if (!expectSha.equalsIgnoreCase(actual)) {
                //noinspection ResultOfMethodCallIgnored
                out.delete();
                throw new IOException("SHA-256 mismatch after decrypt (rejected): " + rel);
            }
            Log.i(TAG, "OK " + rel);
        }

        if (!verifyInstalled(app, manifest, false)) {
            throw new IOException("Post-install verification failed");
        }
        prefs.edit().putString(KEY_PACK_ID, packId).apply();
        Log.i(TAG, "Model pack installed: " + packId);
    }

    private static boolean quickReady(Context context) {
        File en = new File(new File(installedModelsRoot(context), "en-ja"), "encoder_model.onnx");
        File ja = new File(new File(installedModelsRoot(context), "ja-en"), "encoder_model.onnx");
        return en.isFile() && ja.isFile();
    }

    private static boolean verifyInstalled(Context context, JSONObject manifest, boolean sampleOnly)
            throws Exception {
        JSONArray files = manifest.getJSONArray("files");
        int checked = 0;
        for (int i = 0; i < files.length(); i++) {
            JSONObject entry = files.getJSONObject(i);
            String rel = entry.getString("path");
            // Sample mode: only critical NMT encoders + vad + tessdata for speed on warm start.
            if (sampleOnly) {
                boolean critical = rel.endsWith("encoder_model.onnx")
                        || rel.endsWith("silero_vad.onnx")
                        || rel.endsWith("eng.traineddata")
                        || rel.endsWith("jpn.traineddata");
                if (!critical) {
                    continue;
                }
            }
            File f = resolveInstalledPath(context, rel);
            if (!f.isFile() || f.length() != entry.getLong("bytes")) {
                return false;
            }
            String actual = AssetUtils.sha256File(f);
            if (!entry.getString("sha256").equalsIgnoreCase(actual)) {
                Log.e(TAG, "Hash fail: " + rel);
                return false;
            }
            checked++;
        }
        return checked > 0 || files.length() == 0;
    }

    private static File resolveInstalledPath(Context context, String rel) {
        if (rel.startsWith("models/")) {
            return new File(context.getFilesDir(), rel);
        }
        if (rel.startsWith("tessdata/")) {
            return new File(context.getFilesDir(), rel);
        }
        return new File(context.getFilesDir(), rel);
    }

    private static JSONObject loadApkManifest(Context context) throws Exception {
        try (InputStream in = context.getAssets().open(MANIFEST_ASSET);
             ByteArrayOutputStream bos = new ByteArrayOutputStream()) {
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) >= 0) {
                bos.write(buf, 0, n);
            }
            return new JSONObject(new String(bos.toByteArray(), StandardCharsets.UTF_8));
        }
    }

    public static String installedPackId(Context context) {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .getString(KEY_PACK_ID, "");
    }

    public static String expectedPackId(Context context) {
        try {
            return loadApkManifest(context).getString("pack_id");
        } catch (Exception e) {
            return "";
        }
    }
}
