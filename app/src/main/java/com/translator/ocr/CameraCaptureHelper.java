package com.translator.ocr;

import android.content.Context;
import android.graphics.ImageFormat;
import android.graphics.Rect;
import android.graphics.YuvImage;
import android.util.Log;

import androidx.annotation.NonNull;
import androidx.camera.core.ImageCapture;
import androidx.camera.core.ImageCaptureException;
import androidx.camera.core.ImageProxy;
import androidx.core.content.ContextCompat;

import java.io.ByteArrayOutputStream;
import java.nio.ByteBuffer;
import java.util.concurrent.Executor;

/**
 * Captures a JPEG still from CameraX ImageCapture.
 */
public final class CameraCaptureHelper {
    private static final String TAG = "CameraCaptureHelper";

    public interface Callback {
        void onJpeg(byte[] jpeg);

        void onError(Exception e);
    }

    private final ImageCapture imageCapture;
    private final Executor mainExecutor;

    public CameraCaptureHelper(Context context, ImageCapture imageCapture) {
        this.imageCapture = imageCapture;
        this.mainExecutor = ContextCompat.getMainExecutor(context);
    }

    public void takePicture(Callback callback) {
        imageCapture.takePicture(mainExecutor, new ImageCapture.OnImageCapturedCallback() {
            @Override
            public void onCaptureSuccess(@NonNull ImageProxy image) {
                try {
                    byte[] jpeg = imageProxyToJpeg(image);
                    callback.onJpeg(jpeg);
                } catch (Exception e) {
                    callback.onError(e);
                } finally {
                    image.close();
                }
            }

            @Override
            public void onError(@NonNull ImageCaptureException exception) {
                Log.e(TAG, "capture error", exception);
                callback.onError(exception);
            }
        });
    }

    private static byte[] imageProxyToJpeg(ImageProxy image) {
        if (image.getFormat() == ImageFormat.JPEG) {
            ByteBuffer buffer = image.getPlanes()[0].getBuffer();
            byte[] bytes = new byte[buffer.remaining()];
            buffer.get(bytes);
            return bytes;
        }
        // YUV_420_888 -> NV21 -> JPEG
        byte[] nv21 = yuv420ToNv21(image);
        YuvImage yuv = new YuvImage(nv21, ImageFormat.NV21, image.getWidth(), image.getHeight(), null);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        yuv.compressToJpeg(new Rect(0, 0, image.getWidth(), image.getHeight()), 90, out);
        return out.toByteArray();
    }

    private static byte[] yuv420ToNv21(ImageProxy image) {
        int width = image.getWidth();
        int height = image.getHeight();
        int ySize = width * height;
        int uvSize = width * height / 4;
        byte[] nv21 = new byte[ySize + uvSize * 2];

        ByteBuffer yBuffer = image.getPlanes()[0].getBuffer();
        ByteBuffer uBuffer = image.getPlanes()[1].getBuffer();
        ByteBuffer vBuffer = image.getPlanes()[2].getBuffer();

        int rowStride = image.getPlanes()[0].getRowStride();
        int pos = 0;
        for (int row = 0; row < height; row++) {
            yBuffer.position(row * rowStride);
            yBuffer.get(nv21, pos, width);
            pos += width;
        }

        int chromaHeight = height / 2;
        int chromaWidth = width / 2;
        int uRowStride = image.getPlanes()[1].getRowStride();
        int vRowStride = image.getPlanes()[2].getRowStride();
        int uPixelStride = image.getPlanes()[1].getPixelStride();
        int vPixelStride = image.getPlanes()[2].getPixelStride();

        byte[] uRow = new byte[uRowStride];
        byte[] vRow = new byte[vRowStride];
        int uvPos = ySize;
        for (int row = 0; row < chromaHeight; row++) {
            uBuffer.position(row * uRowStride);
            vBuffer.position(row * vRowStride);
            uBuffer.get(uRow, 0, Math.min(uRowStride, uBuffer.remaining()));
            vBuffer.get(vRow, 0, Math.min(vRowStride, vBuffer.remaining()));
            for (int col = 0; col < chromaWidth; col++) {
                nv21[uvPos++] = vRow[col * vPixelStride];
                nv21[uvPos++] = uRow[col * uPixelStride];
            }
        }
        return nv21;
    }
}
