package com.notedock.scanner.vision;

import android.content.Context;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.camera.core.ImageProxy;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.concurrent.atomic.AtomicBoolean;

public class MnnZeroCopyDetector {

    public interface OnDetectionListener {
        void onDetection(float[] corners, float[] confidences, float boxConfidence);
    }

    public static final int MODEL_INPUT_SIZE = 256;
    public static final int FRAME_STRIDE = 5;

    private final AtomicBoolean isPausedForHeavyWorkload = new AtomicBoolean(false);
    private boolean isNativeLoaded = false;
    private boolean isModelInitialized = false;

    // Single pre-allocated direct ByteBuffer for input tensor (256x256x3 floats)
    // Pinned off-heap to prevent GC churn and ensure 0 per-frame allocations
    private final ByteBuffer directInputBuffer;
    private final float[] rawOutput = new float[13];
    private final float[] outCorners = new float[8];
    private final float[] outConfidences = new float[4];

    private int frameCounter = 0;
    private OnDetectionListener listener;

    public MnnZeroCopyDetector(@Nullable Context context, @Nullable OnDetectionListener listener) {
        this.listener = listener;

        // Allocate 256 * 256 * 3 * 4 bytes for float32 RGB input
        directInputBuffer = ByteBuffer.allocateDirect(MODEL_INPUT_SIZE * MODEL_INPUT_SIZE * 3 * 4);
        directInputBuffer.order(ByteOrder.nativeOrder());

        try {
            System.loadLibrary("mnn_corner_jni");
            isNativeLoaded = true;
        } catch (UnsatisfiedLinkError ignored) {
            isNativeLoaded = false;
        }

        if (context != null) {
            loadModelFromAssets(context, "NanoCorner-256.mnn");
        }
    }

    public boolean loadModelFromAssets(@NonNull Context context, @NonNull String assetName) {
        if (!isNativeLoaded) return false;
        try (java.io.InputStream is = context.getAssets().open(assetName)) {
            java.io.ByteArrayOutputStream baos = new java.io.ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int n;
            while ((n = is.read(buf)) != -1) {
                baos.write(buf, 0, n);
            }
            byte[] modelBytes = baos.toByteArray();
            isModelInitialized = nativeInitFromBuffer(modelBytes, 2);
            return isModelInitialized;
        } catch (java.io.IOException ignored) {
            return false;
        }
    }

    public void setListener(@Nullable OnDetectionListener listener) {
        this.listener = listener;
    }

    /**
     * Atomic coexistence gate: instantly halts MNN ticks when 4K buffer or Qwen 3.5 2B takes over.
     */
    public void setPausedForHeavyWorkload(boolean paused) {
        isPausedForHeavyWorkload.set(paused);
    }

    public boolean isPausedForHeavyWorkload() {
        return isPausedForHeavyWorkload.get();
    }

    /**
     * Strided integer YUV-to-RGB direct sampling from ImageProxy planes into direct ByteBuffer.
     * Guaranteed 0 heap allocations per call.
     */
    public void detectFromYuv(@NonNull ImageProxy imageProxy) {
        // Drop immediately if heavy workload active
        if (isPausedForHeavyWorkload.get()) {
            imageProxy.close();
            return;
        }

        // Process only every 5th frame (~6 Hz from 30 FPS stream)
        frameCounter++;
        if ((frameCounter % FRAME_STRIDE) != 0) {
            imageProxy.close();
            return;
        }

        int imgW = imageProxy.getWidth();
        int imgH = imageProxy.getHeight();

        ImageProxy.PlaneProxy yPlane = imageProxy.getPlanes()[0];
        ByteBuffer yBuffer = yPlane.getBuffer();
        int yRowStride = yPlane.getRowStride();
        int yPixelStride = yPlane.getPixelStride();

        // Sample 640x480 YUV Y-channel directly into normalized float tensor [0.0, 1.0]
        directInputBuffer.rewind();
        for (int y = 0; y < MODEL_INPUT_SIZE; y++) {
            int srcY = (y * imgH) / MODEL_INPUT_SIZE;
            int rowOffset = srcY * yRowStride;
            for (int x = 0; x < MODEL_INPUT_SIZE; x++) {
                int srcX = (x * imgW) / MODEL_INPUT_SIZE;
                int pixelIndex = rowOffset + srcX * yPixelStride;
                int yVal = yBuffer.get(pixelIndex) & 0xFF;
                float normY = yVal / 255.0f;

                // Grayscale/Y channel replication to 3 RGB channels (standard YUV inference optimization)
                directInputBuffer.putFloat(normY);
                directInputBuffer.putFloat(normY);
                directInputBuffer.putFloat(normY);
            }
        }

        imageProxy.close();

        // Run native MNN inference if available
        if (isNativeLoaded && isModelInitialized) {
            boolean success = nativeDetect(directInputBuffer, rawOutput);
            if (success) {
                float boxConf = rawOutput[0];
                for (int i = 0; i < 4; i++) {
                    outCorners[i * 2] = rawOutput[1 + i * 3];
                    outCorners[i * 2 + 1] = rawOutput[2 + i * 3];
                    outConfidences[i] = rawOutput[3 + i * 3];
                }
                if (listener != null) {
                    listener.onDetection(outCorners, outConfidences, boxConf);
                }
            }
        }
    }

    public synchronized void release() {
        if (isNativeLoaded && isModelInitialized) {
            nativeRelease();
            isModelInitialized = false;
        }
    }

    private native boolean nativeInit(String modelPath, int numThreads);
    private native boolean nativeInitFromBuffer(byte[] modelBytes, int numThreads);
    private native boolean nativeDetect(ByteBuffer inputBuffer, float[] outCorners);
    private native void nativeRelease();
}
