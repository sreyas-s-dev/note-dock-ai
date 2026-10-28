package com.notedock.scanner.math;

import android.hardware.camera2.CameraCharacteristics;
import android.util.SizeF;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.camera.camera2.interop.Camera2CameraInfo;
import androidx.camera.core.CameraInfo;

public class CameraIntrinsicsHelper {

    public static class Intrinsics {
        public final float fx;
        public final float fy;
        public final float cx;
        public final float cy;
        public final int width;
        public final int height;

        public Intrinsics(float fx, float fy, float cx, float cy, int width, int height) {
            this.fx = fx;
            this.fy = fy;
            this.cx = cx;
            this.cy = cy;
            this.width = width;
            this.height = height;
        }

        public static Intrinsics createDefault(int width, int height) {
            // Default 60-degree FOV pinhole approximation
            float f = (float) (width / (2.0 * Math.tan(Math.toRadians(60.0) / 2.0)));
            return new Intrinsics(f, f, width / 2.0f, height / 2.0f, width, height);
        }
    }

    @androidx.annotation.OptIn(markerClass = androidx.camera.camera2.interop.ExperimentalCamera2Interop.class)
    @NonNull
    public static Intrinsics extractFromCameraInfo(@Nullable CameraInfo cameraInfo, int imageWidth, int imageHeight) {
        if (cameraInfo == null) {
            return Intrinsics.createDefault(imageWidth, imageHeight);
        }
        try {
            Camera2CameraInfo camera2Info = Camera2CameraInfo.from(cameraInfo);
            float[] focalLengths = camera2Info.getCameraCharacteristic(CameraCharacteristics.LENS_INFO_AVAILABLE_FOCAL_LENGTHS);
            SizeF sensorSize = camera2Info.getCameraCharacteristic(CameraCharacteristics.SENSOR_INFO_PHYSICAL_SIZE);

            if (focalLengths != null && focalLengths.length > 0 && sensorSize != null
                    && sensorSize.getWidth() > 0 && sensorSize.getHeight() > 0) {
                float fMm = focalLengths[0];
                float wMm = sensorSize.getWidth();
                float hMm = sensorSize.getHeight();

                float fx = (fMm / wMm) * imageWidth;
                float fy = (fMm / hMm) * imageHeight;
                float cx = imageWidth / 2.0f;
                float cy = imageHeight / 2.0f;
                return new Intrinsics(fx, fy, cx, cy, imageWidth, imageHeight);
            }
        } catch (Exception ignored) {
            // Fall back to default
        }
        return Intrinsics.createDefault(imageWidth, imageHeight);
    }
}
