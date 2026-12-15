package com.translator.utils;

import android.content.Context;
import android.util.Log;

import com.translator.security.ModelPackInstaller;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.security.MessageDigest;

/**
 * Resolves decrypted models in app-private internal storage.
 *
 * <p>Flow: adb-push encrypted {@code model_pack_enc/} → app decrypts with native key →
 * verifies SHA-256 against APK manifest → uses {@code filesDir/models} + {@code tessdata}.
 */
public final class AssetUtils {
    private static final String TAG = "AssetUtils";

    private AssetUtils() {
    }

    /** Staging root for encrypted *.otm files (external app files). */
    public static File encryptedPackRoot(Context context) {
        return ModelPackInstaller.encryptedStagingRoot(context);
    }

    public static File packRoot(Context context) {
        return context.getFilesDir();
    }

    public static File modelsRoot(Context context) {
        return ModelPackInstaller.installedModelsRoot(context);
    }

    public static File tessdataRoot(Context context) {
        return ModelPackInstaller.installedTessdataRoot(context);
    }

    /**
     * Decrypts/installs the encrypted pack if needed, then verifies readiness.
     */
    public static void ensureModelPackPresent(Context context) throws IOException {
        try {
            ModelPackInstaller.ensureInstalled(context);
        } catch (IOException e) {
            throw e;
        } catch (Exception e) {
            throw new IOException(e.getMessage() == null ? e.toString() : e.getMessage(), e);
        }

        File enEnc = new File(new File(modelsRoot(context), "en-ja"), "encoder_model.onnx");
        File jaEnc = new File(new File(modelsRoot(context), "ja-en"), "encoder_model.onnx");
        if (!enEnc.isFile() || !jaEnc.isFile()) {
            throw new IOException(
                    "Decrypted models missing after install.\n"
                            + "Push encrypted pack: ./tools/push_models.sh\n"
                            + "Staging: " + encryptedPackRoot(context).getAbsolutePath());
        }
        Log.i(TAG, "Model pack ready under " + packRoot(context).getAbsolutePath());
    }

    /**
     * @deprecated Prefer {@link #ensureModelPackPresent(Context)}.
     */
    @Deprecated
    public static File ensureAssetTreeCopied(Context context, String assetPath, File destDir)
            throws IOException {
        ensureModelPackPresent(context);
        if ("models".equals(assetPath)) {
            return modelsRoot(context);
        }
        if ("tessdata".equals(assetPath)) {
            return tessdataRoot(context);
        }
        return destDir;
    }

    public static String sha256File(File file) throws IOException {
        MessageDigest digest;
        try {
            digest = MessageDigest.getInstance("SHA-256");
        } catch (Exception e) {
            throw new IOException(e);
        }
        try (InputStream in = new FileInputStream(file)) {
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) > 0) {
                digest.update(buf, 0, n);
            }
        }
        byte[] hash = digest.digest();
        StringBuilder sb = new StringBuilder(hash.length * 2);
        for (byte b : hash) {
            sb.append(String.format("%02x", b));
        }
        return sb.toString();
    }
}
