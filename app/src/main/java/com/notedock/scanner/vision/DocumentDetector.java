package com.notedock.scanner.vision;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.camera.core.ImageProxy;
import java.nio.ByteBuffer;
import java.util.concurrent.atomic.AtomicBoolean;

public class DocumentDetector {

    public interface OnDetectionListener {
        void onDetection(float[] corners, float[] confidences, float boxConfidence, int clippingState);
    }

    public static final int CLIPPING_ALL_IN_FRAME = 0;
    public static final int CLIPPING_RIGHT = 1;
    public static final int CLIPPING_LEFT = 2;
    public static final int CLIPPING_TOP = 3;
    public static final int CLIPPING_BOTTOM = 4;
    public static final int CLIPPING_CORNER = 5;
    public static final int CLIPPING_NOT_FOUND = 6;

    public static final int FRAME_STRIDE = 2; // Process every 2nd frame (~15 Hz from 30 FPS stream)

    private final AtomicBoolean isPaused = new AtomicBoolean(false);
    private boolean isNativeLoaded = false;

    private final float[] rawOutput = new float[14];
    private final float[] outCorners = new float[8];
    private final float[] outConfidences = new float[4];

    private int frameCounter = 0;
    private OnDetectionListener listener;

    public DocumentDetector(@Nullable OnDetectionListener listener) {
        this.listener = listener;

        try {
            System.loadLibrary("notedock_vision");
            isNativeLoaded = true;
            nativeInit();
        } catch (UnsatisfiedLinkError e) {
            isNativeLoaded = false;
        }
    }

    public void setListener(@Nullable OnDetectionListener listener) {
        this.listener = listener;
    }

    public void setPaused(boolean paused) {
        isPaused.set(paused);
    }

    public boolean isPaused() {
        return isPaused.get();
    }

    /**
     * Processes Y-channel from CameraX ImageProxy using zero-copy native C++ CV pipeline.
     */
    public void detectFromYuv(@NonNull ImageProxy imageProxy) {
        if (isPaused.get()) {
            imageProxy.close();
            return;
        }

        frameCounter++;
        if ((frameCounter % FRAME_STRIDE) != 0) {
            imageProxy.close();
            return;
        }

        int imgW = imageProxy.getWidth();
        int imgH = imageProxy.getHeight();
        int rotationDegrees = (imageProxy.getImageInfo() != null)
                ? imageProxy.getImageInfo().getRotationDegrees()
                : 0;

        ImageProxy.PlaneProxy yPlane = imageProxy.getPlanes()[0];
        ByteBuffer yBuffer = yPlane.getBuffer();
        int rowStride = yPlane.getRowStride();

        if (isNativeLoaded) {
            boolean success = nativeDetect(yBuffer, imgW, imgH, rowStride, rotationDegrees, rawOutput);
            if (success) {
                float boxConf = rawOutput[0];
                for (int i = 0; i < 4; i++) {
                    outCorners[i * 2] = rawOutput[1 + i * 3];
                    outCorners[i * 2 + 1] = rawOutput[2 + i * 3];
                    outConfidences[i] = rawOutput[3 + i * 3];
                }
                int clippingState = (int) rawOutput[13];

                if (listener != null) {
                    listener.onDetection(outCorners, outConfidences, boxConf, clippingState);
                }
            }
        }

        imageProxy.close();
    }

    public synchronized void reset() {
        if (isNativeLoaded) {
            nativeReset();
        }
    }

    public synchronized void release() {
        if (isNativeLoaded) {
            nativeRelease();
        }
    }

    // Native JNI functions
    private static native boolean nativeInit();
    private static native boolean nativeDetect(ByteBuffer yPlaneBuf, int srcW, int srcH, int rowStride, int rotationDegrees, float[] outResult);
    private static native void nativeReset();
    private static native void nativeRelease();
}
