package com.translator.security;

import android.content.Context;

import java.io.EOFException;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.util.Arrays;

import javax.crypto.Cipher;
import javax.crypto.Mac;
import javax.crypto.spec.IvParameterSpec;
import javax.crypto.spec.SecretKeySpec;

/**
 * Decrypts OTM1 model files. AES key material is unlocked only from native code
 * for package {@code com.translator.offline}.
 */
public final class ModelPackCrypto {
    private static final byte[] MAGIC = "OTM1".getBytes(StandardCharsets.US_ASCII);
    private static final int IV_LEN = 16;
    private static final int HMAC_LEN = 32;

    static {
        System.loadLibrary("offline_translator");
    }

    private ModelPackCrypto() {
    }

    public static native byte[] nativeUnlockKey(Context context);

    public static native String nativePackId();

    public static void decryptFile(Context context, File encrypted, File plainOut)
            throws IOException, GeneralSecurityException {
        byte[] material = nativeUnlockKey(context);
        if (material == null || material.length != 64) {
            throw new GeneralSecurityException("Invalid pack key material");
        }
        byte[] aesKey = Arrays.copyOfRange(material, 0, 32);
        byte[] macKey = Arrays.copyOfRange(material, 32, 64);
        Arrays.fill(material, (byte) 0);

        long total = encrypted.length();
        if (total < MAGIC.length + IV_LEN + HMAC_LEN) {
            throw new IOException("Encrypted file too small: " + encrypted);
        }
        long cipherLen = total - MAGIC.length - IV_LEN - HMAC_LEN;

        File parent = plainOut.getParentFile();
        if (parent != null && !parent.exists() && !parent.mkdirs()) {
            throw new IOException("Cannot create " + parent);
        }
        File tmp = new File(plainOut.getAbsolutePath() + ".partial");

        try (InputStream in = new FileInputStream(encrypted);
             OutputStream out = new FileOutputStream(tmp)) {
            byte[] magic = readFully(in, MAGIC.length);
            if (!Arrays.equals(magic, MAGIC)) {
                throw new IOException("Bad magic in " + encrypted.getName());
            }
            byte[] iv = readFully(in, IV_LEN);

            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(macKey, "HmacSHA256"));
            mac.update(MAGIC);
            mac.update(iv);

            Cipher cipher = Cipher.getInstance("AES/CTR/NoPadding");
            cipher.init(Cipher.DECRYPT_MODE, new SecretKeySpec(aesKey, "AES"),
                    new IvParameterSpec(iv));

            byte[] buf = new byte[1024 * 1024];
            long remaining = cipherLen;
            while (remaining > 0) {
                int n = in.read(buf, 0, (int) Math.min(buf.length, remaining));
                if (n < 0) {
                    throw new IOException("Unexpected EOF in ciphertext");
                }
                mac.update(buf, 0, n);
                byte[] plain = cipher.update(buf, 0, n);
                if (plain != null && plain.length > 0) {
                    out.write(plain);
                }
                remaining -= n;
            }
            byte[] last = cipher.doFinal();
            if (last != null && last.length > 0) {
                out.write(last);
            }

            byte[] expectMac = readFully(in, HMAC_LEN);
            byte[] actualMac = mac.doFinal();
            if (!MessageDigest.isEqual(expectMac, actualMac)) {
                //noinspection ResultOfMethodCallIgnored
                tmp.delete();
                throw new GeneralSecurityException("HMAC mismatch — tampered or wrong key: "
                        + encrypted.getName());
            }
            out.flush();
        } finally {
            Arrays.fill(aesKey, (byte) 0);
            Arrays.fill(macKey, (byte) 0);
        }

        if (plainOut.exists() && !plainOut.delete()) {
            // try rename over
        }
        if (!tmp.renameTo(plainOut)) {
            throw new IOException("Cannot finalize " + plainOut);
        }
    }

    private static byte[] readFully(InputStream in, int len) throws IOException {
        byte[] buf = new byte[len];
        int off = 0;
        while (off < len) {
            int n = in.read(buf, off, len - off);
            if (n < 0) {
                throw new EOFException("Expected " + len + " bytes");
            }
            off += n;
        }
        return buf;
    }
}
