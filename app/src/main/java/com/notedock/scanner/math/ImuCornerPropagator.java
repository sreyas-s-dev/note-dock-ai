package com.notedock.scanner.math;

import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.view.Surface;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

public class ImuCornerPropagator implements SensorEventListener {

    public interface OnCornersUpdatedListener {
        void onCornersUpdated(float[] corners, float[] confidences, int clippingState);
    }

    private static final float VISION_BLEND_WEIGHT = 0.75f;
    private static final float GYRO_BLEND_WEIGHT = 0.25f;

    // Corner points [u0, v0, u1, v1, u2, v2, u3, v3]
    private final float[] currentCorners = new float[8];
    private final float[] currentConfidences = new float[4];
    private int currentClippingState = 0;

    private long lastTimestampNs = 0;
    private int displayRotation = Surface.ROTATION_90;
    private CameraIntrinsicsHelper.Intrinsics intrinsics;
    private OnCornersUpdatedListener listener;
    private boolean hasAnchor = false;

    public ImuCornerPropagator(
            @NonNull CameraIntrinsicsHelper.Intrinsics intrinsics,
            int displayRotation,
            @Nullable OnCornersUpdatedListener listener) {
        this.intrinsics = intrinsics;
        this.displayRotation = displayRotation;
        this.listener = listener;

        setInitialCenteredCorners();
    }

    public void setDisplayRotation(int displayRotation) {
        this.displayRotation = displayRotation;
    }

    public void setIntrinsics(@NonNull CameraIntrinsicsHelper.Intrinsics intrinsics) {
        this.intrinsics = intrinsics;
    }

    public void setListener(@Nullable OnCornersUpdatedListener listener) {
        this.listener = listener;
    }

    private void setInitialCenteredCorners() {
        float halfW = 0.28f;
        float halfH = 0.38f;
        // TL
        currentCorners[0] = 0.5f - halfW;
        currentCorners[1] = 0.5f - halfH;
        // TR
        currentCorners[2] = 0.5f + halfW;
        currentCorners[3] = 0.5f - halfH;
        // BR
        currentCorners[4] = 0.5f + halfW;
        currentCorners[5] = 0.5f + halfH;
        // BL
        currentCorners[6] = 0.5f - halfW;
        currentCorners[7] = 0.5f + halfH;

        for (int i = 0; i < 4; i++) {
            currentConfidences[i] = 0.0f;
        }
    }

    /**
     * Anchors corners using native vision detection.
     * Blends 0.75 Vision + 0.25 Gyro to eliminate stepping.
     */
    public synchronized void getCurrentCorners(@NonNull float[] outCorners, @Nullable float[] outConfidences) {
        System.arraycopy(currentCorners, 0, outCorners, 0, Math.min(8, outCorners.length));
        if (outConfidences != null) {
            System.arraycopy(currentConfidences, 0, outConfidences, 0, Math.min(4, outConfidences.length));
        }
    }

    public synchronized void anchorFromVisionDetection(@NonNull float[] visionCorners,
                                                       @NonNull float[] visionConfidences,
                                                       int clippingState) {
        this.currentClippingState = clippingState;

        if (!hasAnchor) {
            System.arraycopy(visionCorners, 0, currentCorners, 0, Math.min(8, visionCorners.length));
            System.arraycopy(visionConfidences, 0, currentConfidences, 0, Math.min(4, visionConfidences.length));
            hasAnchor = true;
        } else {
            for (int i = 0; i < 8; i++) {
                currentCorners[i] = VISION_BLEND_WEIGHT * visionCorners[i] + GYRO_BLEND_WEIGHT * currentCorners[i];
            }
            System.arraycopy(visionConfidences, 0, currentConfidences, 0, Math.min(4, visionConfidences.length));
        }

        if (listener != null) {
            listener.onCornersUpdated(currentCorners, currentConfidences, currentClippingState);
        }
    }

    @Override
    public synchronized void onSensorChanged(SensorEvent event) {
        if (event.sensor.getType() != Sensor.TYPE_GYROSCOPE) {
            return;
        }

        long currentNs = event.timestamp;
        if (lastTimestampNs == 0) {
            lastTimestampNs = currentNs;
            return;
        }

        float dt = (currentNs - lastTimestampNs) * 1e-9f;
        lastTimestampNs = currentNs;

        if (dt <= 0f || dt > 0.1f) {
            return;
        }

        float rawX = event.values[0];
        float rawY = event.values[1];
        float rawZ = event.values[2];

        float omegaPan;
        float omegaTilt;
        float omegaRoll;

        if (displayRotation == Surface.ROTATION_270) {
            omegaPan = -rawX;
            omegaTilt = rawY;
            omegaRoll = rawZ;
        } else {
            omegaPan = rawX;
            omegaTilt = -rawY;
            omegaRoll = -rawZ;
        }

        propagateCorners(omegaPan, omegaTilt, omegaRoll, dt);
    }

    public synchronized void propagateCorners(float omegaPan, float omegaTilt, float omegaRoll, float dt) {
        float fxOverW = intrinsics.fx / (float) intrinsics.width;
        float fyOverH = intrinsics.fy / (float) intrinsics.height;

        for (int i = 0; i < 4; i++) {
            float u = currentCorners[i * 2];
            float v = currentCorners[i * 2 + 1];

            float deltaU = -fxOverW * omegaPan * dt + (v - 0.5f) * omegaRoll * dt;
            float deltaV = fyOverH * omegaTilt * dt - (u - 0.5f) * omegaRoll * dt;

            currentCorners[i * 2] = Math.max(-0.25f, Math.min(1.25f, u + deltaU));
            currentCorners[i * 2 + 1] = Math.max(-0.25f, Math.min(1.25f, v + deltaV));
        }

        if (listener != null) {
            listener.onCornersUpdated(currentCorners, currentConfidences, currentClippingState);
        }
    }

    @Override
    public void onAccuracyChanged(Sensor sensor, int accuracy) {}

    public void register(@NonNull SensorManager sensorManager) {
        Sensor gyro = sensorManager.getDefaultSensor(Sensor.TYPE_GYROSCOPE);
        if (gyro != null) {
            sensorManager.registerListener(this, gyro, SensorManager.SENSOR_DELAY_GAME);
        }
    }

    public void unregister(@NonNull SensorManager sensorManager) {
        sensorManager.unregisterListener(this);
    }
}
