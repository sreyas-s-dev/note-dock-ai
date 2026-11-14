package com.notedock.scanner.math;

import android.util.Log;
import androidx.annotation.NonNull;
import com.notedock.scanner.ui.GuidanceUiState;
import com.notedock.scanner.vision.DocumentDetector;
import java.util.Locale;

public class ZeroOpenCvPoseMath {

    private static final String TAG = "ZeroOpenCvPoseMath";
    private static final float SAFE_MIN = 0.035f;
    private static final float SAFE_MAX = 0.965f;
    private static final float MIN_CORNER_CONFIDENCE = 0.50f;
    private static final float MIN_OBLIQUE_DEG = 15.0f;
    private static final float MAX_OBLIQUE_DEG = 58.0f;

    // Canonical notebook corners: standard ~1:sqrt(2) paper aspect ratio
    // Ordered: TL, TR, BR, BL
    private final float[] srcCanonicalPts = new float[] {
            -0.5f, -0.707f,
             0.5f, -0.707f,
             0.5f,  0.707f,
            -0.5f,  0.707f
    };

    // Pre-allocated buffers to prevent GC churn / 0 heap allocations per frame
    private final float[] dstScreenPts = new float[8];
    private final float[] hVals = new float[9];
    private final float[] r1 = new float[3];
    private final float[] r2 = new float[3];
    private final float[] normal = new float[3];
    private final float[][] a = new float[8][9];

    public void evaluate(
            @NonNull float[] corners,
            @NonNull float[] confidences,
            @NonNull CameraIntrinsicsHelper.Intrinsics intrinsics,
            @NonNull GuidanceUiState outState) {
        evaluate(corners, confidences, 0, intrinsics, outState);
    }

    public void evaluate(
            @NonNull float[] corners,
            @NonNull float[] confidences,
            int clippingState,
            @NonNull CameraIntrinsicsHelper.Intrinsics intrinsics,
            @NonNull GuidanceUiState outState) {

        boolean isFullView = (clippingState == DocumentDetector.CLIPPING_ALL_IN_FRAME);
        float uSum = 0f;
        float vSum = 0f;
        float confSum = 0f;

        for (int i = 0; i < 4; i++) {
            float u = corners[i * 2];
            float v = corners[i * 2 + 1];
            float c = (i < confidences.length) ? confidences[i] : 1.0f;

            if (u < SAFE_MIN || u > SAFE_MAX || v < SAFE_MIN || v > SAFE_MAX || c < MIN_CORNER_CONFIDENCE) {
                isFullView = false;
            }
            uSum += u;
            vSum += v;
            confSum += c;
        }

        float avgConfidence = confSum / 4.0f;
        float uCentroid = uSum / 4.0f;
        float vCentroid = vSum / 4.0f;

        // Centroid deviation from screen center (0.5, 0.5)
        float deltaU = uCentroid - 0.5f;
        float deltaV = vCentroid - 0.5f;

        // Base Pan and Tilt correction angles in degrees
        float panCorrectionDeg = (float) Math.toDegrees(Math.atan2(deltaU * intrinsics.width, intrinsics.fx));
        float tiltCorrectionDeg = (float) Math.toDegrees(Math.atan2(deltaV * intrinsics.height, intrinsics.fy));

        // When clipped, apply recovery bias toward the missing region
        if (clippingState == DocumentDetector.CLIPPING_RIGHT) {
            panCorrectionDeg = Math.max(panCorrectionDeg, 12.0f);
            isFullView = false;
        } else if (clippingState == DocumentDetector.CLIPPING_LEFT) {
            panCorrectionDeg = Math.min(panCorrectionDeg, -12.0f);
            isFullView = false;
        } else if (clippingState == DocumentDetector.CLIPPING_TOP) {
            tiltCorrectionDeg = Math.min(tiltCorrectionDeg, -10.0f);
            isFullView = false;
        } else if (clippingState == DocumentDetector.CLIPPING_BOTTOM) {
            tiltCorrectionDeg = Math.max(tiltCorrectionDeg, 10.0f);
            isFullView = false;
        }

        // 3D Oblique Angle estimation via K^-1 * H decomposition
        for (int i = 0; i < 4; i++) {
            dstScreenPts[i * 2] = corners[i * 2] * intrinsics.width;
            dstScreenPts[i * 2 + 1] = corners[i * 2 + 1] * intrinsics.height;
        }

        float obliqueAngleDeg = 0f;
        boolean isAngleValid = false;

        boolean polySuccess = computeHomography(srcCanonicalPts, dstScreenPts, hVals);
        if (polySuccess) {
            float h00 = hVals[0];
            float h01 = hVals[1];
            float h10 = hVals[3];
            float h11 = hVals[4];
            float h20 = hVals[6];
            float h21 = hVals[7];

            r1[0] = (h00 - intrinsics.cx * h20) / intrinsics.fx;
            r1[1] = (h10 - intrinsics.cy * h20) / intrinsics.fy;
            r1[2] = h20;

            r2[0] = (h01 - intrinsics.cx * h21) / intrinsics.fx;
            r2[1] = (h11 - intrinsics.cy * h21) / intrinsics.fy;
            r2[2] = h21;

            float norm1 = (float) Math.sqrt(r1[0] * r1[0] + r1[1] * r1[1] + r1[2] * r1[2]);
            float norm2 = (float) Math.sqrt(r2[0] * r2[0] + r2[1] * r2[1] + r2[2] * r2[2]);

            if (norm1 > 1e-6f && norm2 > 1e-6f) {
                r1[0] /= norm1;
                r1[1] /= norm1;
                r1[2] /= norm1;

                r2[0] /= norm2;
                r2[1] /= norm2;
                r2[2] /= norm2;

                normal[0] = r1[1] * r2[2] - r1[2] * r2[1];
                normal[1] = r1[2] * r2[0] - r1[0] * r2[2];
                normal[2] = r1[0] * r2[1] - r1[1] * r2[0];

                float normN = (float) Math.sqrt(
                        normal[0] * normal[0] + normal[1] * normal[1] + normal[2] * normal[2]);
                if (normN > 1e-6f) {
                    float nz = Math.abs(normal[2] / normN);
                    nz = Math.max(0.0f, Math.min(1.0f, nz));
                    obliqueAngleDeg = (float) Math.toDegrees(Math.acos(nz));
                    isAngleValid = (obliqueAngleDeg >= MIN_OBLIQUE_DEG && obliqueAngleDeg <= MAX_OBLIQUE_DEG);
                }
            }
        }

        // Determine guidance messages and lock status
        boolean isCentered = Math.abs(panCorrectionDeg) <= 3.0f && Math.abs(tiltCorrectionDeg) <= 3.0f;
        boolean isLocked = isFullView && isAngleValid && isCentered && avgConfidence >= MIN_CORNER_CONFIDENCE;

        float panScore = Math.max(0f, 1f - Math.abs(panCorrectionDeg) / 20f);
        float tiltScore = Math.max(0f, 1f - Math.abs(tiltCorrectionDeg) / 20f);
        float angleScore = isAngleValid ? 1.0f : Math.max(0f, 1f - Math.abs(obliqueAngleDeg - 35f) / 35f);
        float lockProgress = (panScore * 0.35f + tiltScore * 0.35f + angleScore * 0.3f);
        if (!isFullView) {
            lockProgress *= 0.5f;
        }

        String primaryMsg;
        String secondaryMsg;
        String stateStr = "TRACKING";

        if (avgConfidence < 0.25f || clippingState == DocumentDetector.CLIPPING_NOT_FOUND) {
            primaryMsg = "Align notebook within view";
            secondaryMsg = "Scanning surface for document...";
            lockProgress = 0f;
            stateStr = "NOT_FOUND";
        } else if (clippingState == DocumentDetector.CLIPPING_RIGHT) {
            primaryMsg = String.format(Locale.US, "Pan RIGHT %d° • Clipped on right", Math.round(panCorrectionDeg));
            secondaryMsg = "Right edge cut off — rotate gimbal right";
            stateStr = "RIGHT_CLIPPED";
        } else if (clippingState == DocumentDetector.CLIPPING_LEFT) {
            primaryMsg = String.format(Locale.US, "Pan LEFT %d° • Clipped on left", Math.round(Math.abs(panCorrectionDeg)));
            secondaryMsg = "Left edge cut off — rotate gimbal left";
            stateStr = "LEFT_CLIPPED";
        } else if (clippingState == DocumentDetector.CLIPPING_TOP) {
            primaryMsg = String.format(Locale.US, "Tilt UP %d° • Clipped on top", Math.round(Math.abs(tiltCorrectionDeg)));
            secondaryMsg = "Top edge cut off — tilt camera up";
            stateStr = "TOP_CLIPPED";
        } else if (clippingState == DocumentDetector.CLIPPING_BOTTOM) {
            primaryMsg = String.format(Locale.US, "Tilt DOWN %d° • Clipped on bottom", Math.round(tiltCorrectionDeg));
            secondaryMsg = "Bottom edge cut off — tilt camera down";
            stateStr = "BOTTOM_CLIPPED";
        } else if (clippingState == DocumentDetector.CLIPPING_CORNER || !isFullView) {
            primaryMsg = "Notebook clipped — adjust position";
            secondaryMsg = "Ensure all 4 corners are inside frame";
            stateStr = "CORNER_CLIPPED";
        } else if (!isCentered) {
            StringBuilder sb = new StringBuilder();
            if (Math.abs(panCorrectionDeg) > 2.0f) {
                sb.append(panCorrectionDeg > 0 ? "Pan RIGHT " : "Pan LEFT ")
                  .append(Math.round(Math.abs(panCorrectionDeg)))
                  .append("°");
            }
            if (Math.abs(tiltCorrectionDeg) > 2.0f) {
                if (sb.length() > 0) sb.append(" • ");
                sb.append(tiltCorrectionDeg > 0 ? "Tilt DOWN " : "Tilt UP ")
                  .append(Math.round(Math.abs(tiltCorrectionDeg)))
                  .append("°");
            }
            primaryMsg = sb.toString();
            secondaryMsg = String.format(Locale.US, "Oblique: %d° (Target: 15°-58°)", Math.round(obliqueAngleDeg));
            stateStr = "CENTERING";
        } else if (!isAngleValid) {
            primaryMsg = String.format(Locale.US, "Adjust tilt: %d°", Math.round(obliqueAngleDeg));
            secondaryMsg = "Aim for 15° to 58° oblique angle";
            stateStr = "ANGLE_ADJUST";
        } else {
            primaryMsg = "Locked & Positioned";
            secondaryMsg = String.format(Locale.US, "Oblique: %d° • Optimal alignment", Math.round(obliqueAngleDeg));
            lockProgress = 1.0f;
            stateStr = "LOCKED";
        }

        // ESP32 Serial / BLE gimbal protocol string
        String gimbalPacket = String.format(Locale.US,
                "GIMBAL:PAN=%+.1f,TILT=%+.1f,OBLIQUE=%.1f,STATE=%s\n",
                panCorrectionDeg, tiltCorrectionDeg, obliqueAngleDeg, stateStr);

        staticLogCounter++;
        if (staticLogCounter % 15 == 0) {
            Log.i("GimbalFeedback", gimbalPacket.trim());
        }

        outState.set(
                isFullView,
                isAngleValid,
                isLocked,
                clippingState,
                panCorrectionDeg,
                tiltCorrectionDeg,
                obliqueAngleDeg,
                avgConfidence,
                lockProgress,
                primaryMsg,
                secondaryMsg,
                gimbalPacket,
                corners,
                confidences
        );
    }

    private static int staticLogCounter = 0;

    /**
     * Solves for 3x3 projective homography mapping 4 source points to 4 destination points
     * using Gaussian elimination with partial pivoting. 0 allocations.
     */
    private boolean computeHomography(float[] src, float[] dst, float[] outH) {
        for (int i = 0; i < 4; i++) {
            float x = src[i * 2];
            float y = src[i * 2 + 1];
            float u = dst[i * 2];
            float v = dst[i * 2 + 1];

            int r0 = i * 2;
            int r1 = i * 2 + 1;

            a[r0][0] = x;    a[r0][1] = y;    a[r0][2] = 1f;
            a[r0][3] = 0f;   a[r0][4] = 0f;   a[r0][5] = 0f;
            a[r0][6] = -u * x; a[r0][7] = -u * y; a[r0][8] = u;

            a[r1][0] = 0f;   a[r1][1] = 0f;   a[r1][2] = 0f;
            a[r1][3] = x;    a[r1][4] = y;    a[r1][5] = 1f;
            a[r1][6] = -v * x; a[r1][7] = -v * y; a[r1][8] = v;
        }

        // Forward elimination with partial pivoting
        for (int i = 0; i < 8; i++) {
            int maxRow = i;
            float maxVal = Math.abs(a[i][i]);
            for (int k = i + 1; k < 8; k++) {
                float val = Math.abs(a[k][i]);
                if (val > maxVal) {
                    maxVal = val;
                    maxRow = k;
                }
            }

            if (maxVal < 1e-7f) {
                return false;
            }

            if (maxRow != i) {
                for (int c = i; c < 9; c++) {
                    float tmp = a[i][c];
                    a[i][c] = a[maxRow][c];
                    a[maxRow][c] = tmp;
                }
            }

            float pivot = a[i][i];
            for (int r = i + 1; r < 8; r++) {
                float factor = a[r][i] / pivot;
                for (int c = i; c < 9; c++) {
                    a[r][c] -= factor * a[i][c];
                }
            }
        }

        // Back substitution
        for (int i = 7; i >= 0; i--) {
            float sum = a[i][8];
            for (int j = i + 1; j < 8; j++) {
                sum -= a[i][j] * outH[j];
            }
            outH[i] = sum / a[i][i];
        }
        outH[8] = 1.0f;
        return true;
    }
}
