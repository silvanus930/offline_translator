package com.translator.ocr;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.util.Log;

import com.googlecode.tesseract.android.TessBaseAPI;
import com.translator.utils.AssetUtils;

import java.io.File;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Offline OCR via tesseract4android (TessBaseAPI) + bundled tessdata.
 */
public final class TesseractOcrEngine implements OcrEngine {
    private static final String TAG = "TesseractOcrEngine";

    private final Context context;
    private final AtomicBoolean cancel = new AtomicBoolean(false);
    private TessBaseAPI api;
    private boolean initialized;

    public TesseractOcrEngine(Context context) {
        this.context = context.getApplicationContext();
    }

    @Override
    public synchronized void initialize() throws Exception {
        if (initialized) {
            return;
        }
        AssetUtils.ensureModelPackPresent(context);
        File tessdata = AssetUtils.tessdataRoot(context);
        File eng = new File(tessdata, "eng.traineddata");
        File jpn = new File(tessdata, "jpn.traineddata");
        if (!eng.exists() || !jpn.exists()) {
            throw new IllegalStateException(
                    "Missing tessdata under model pack: " + tessdata.getAbsolutePath());
        }
        // TessBaseAPI expects parent of tessdata/
        String dataPath = AssetUtils.packRoot(context).getAbsolutePath() + "/";
        api = new TessBaseAPI();
        if (!api.init(dataPath, "eng+jpn")) {
            api = null;
            throw new IllegalStateException("TessBaseAPI init failed for " + dataPath);
        }
        initialized = true;
        Log.i(TAG, "Tesseract ready via tesseract4android");
    }

    @Override
    public synchronized String recognize(byte[] imageBytes, String languageHint) throws Exception {
        if (!initialized) {
            initialize();
        }
        cancel.set(false);
        if (imageBytes == null || imageBytes.length == 0) {
            return "";
        }

        String langs = resolveLanguages(languageHint);
        api.init(AssetUtils.packRoot(context).getAbsolutePath() + "/", langs);

        Bitmap bitmap = BitmapFactory.decodeByteArray(imageBytes, 0, imageBytes.length);
        if (bitmap == null) {
            throw new IllegalArgumentException("Could not decode image bytes");
        }
        try {
            api.setImage(bitmap);
            if (cancel.get()) {
                throw new InterruptedException("OCR cancelled");
            }
            String text = api.getUTF8Text();
            return text == null ? "" : text.trim();
        } finally {
            bitmap.recycle();
        }
    }

    /**
     * Resolves Tess language string from Settings OCR mode or source-language hint.
     * Modes: auto | eng | jpn | jpn_vert
     */
    private String resolveLanguages(String languageHint) {
        if (languageHint != null) {
            String hint = languageHint.trim().toLowerCase();
            if ("eng".equals(hint) || hint.startsWith("en")) {
                return "eng";
            }
            if ("jpn_vert".equals(hint) || "jpn+jpn_vert".equals(hint)) {
                File vert = new File(AssetUtils.tessdataRoot(context), "jpn_vert.traineddata");
                return vert.exists() ? "jpn+jpn_vert" : "jpn";
            }
            if ("jpn".equals(hint) || hint.startsWith("ja") || hint.startsWith("jp")) {
                return "jpn";
            }
        }
        return "eng+jpn";
    }

    @Override
    public void cancel() {
        cancel.set(true);
        // TessBaseAPI has no cooperative cancel in all versions; flag checked around getUTF8Text.
    }

    @Override
    public synchronized void close() {
        cancel.set(true);
        if (api != null) {
            api.recycle();
            api = null;
        }
        initialized = false;
    }
}
