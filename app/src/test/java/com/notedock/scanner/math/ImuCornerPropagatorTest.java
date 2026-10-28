package com.notedock.scanner.math;

import android.view.Surface;
import org.junit.Assert;
import org.junit.Test;

public class ImuCornerPropagatorTest {

    @Test
    public void testPinholePropagationLandscape90_PanRight() {
        CameraIntrinsicsHelper.Intrinsics intrinsics =
                new CameraIntrinsicsHelper.Intrinsics(500f, 500f, 320f, 240f, 640, 480);

        final float[][] updatedCorners = new float[1][8];
        ImuCornerPropagator propagator = new ImuCornerPropagator(intrinsics, Surface.ROTATION_90, (corners, confidences) -> {
            System.arraycopy(corners, 0, updatedCorners[0], 0, 8);
        });

        float[] initialCorners = new float[8];
        propagator.getCurrentCorners(initialCorners, null);

        // In Landscape 90: omegaPan = +rawX
        // Camera pans right (omegaPan > 0), image features should flow LEFT (deltaU < 0)
        float omegaPan = 0.5f; // rad/s
        float omegaTilt = 0.0f;
        float omegaRoll = 0.0f;
        float dt = 0.016f; // ~60 Hz frame

        propagator.propagateCorners(omegaPan, omegaTilt, omegaRoll, dt);

        float[] newCorners = new float[8];
        propagator.getCurrentCorners(newCorners, null);

        // Verify all corner U coordinates decreased (flowed left)
        for (int i = 0; i < 4; i++) {
            float initialU = initialCorners[i * 2];
            float newU = newCorners[i * 2];
            Assert.assertTrue("Corner " + i + " U should decrease under rightward pan", newU < initialU);
        }
    }

    @Test
    public void testPinholePropagationLandscape90_TiltDown() {
        CameraIntrinsicsHelper.Intrinsics intrinsics =
                new CameraIntrinsicsHelper.Intrinsics(500f, 500f, 320f, 240f, 640, 480);

        ImuCornerPropagator propagator = new ImuCornerPropagator(intrinsics, Surface.ROTATION_90, null);

        float[] initialCorners = new float[8];
        propagator.getCurrentCorners(initialCorners, null);

        // Camera tilts down (omegaTilt > 0), image features should flow UP (deltaV < 0) or DOWN depending on sign
        // deltaV = (fy / H) * omegaTilt * dt
        float omegaPan = 0.0f;
        float omegaTilt = 0.5f; // rad/s
        float omegaRoll = 0.0f;
        float dt = 0.016f;

        propagator.propagateCorners(omegaPan, omegaTilt, omegaRoll, dt);

        float[] newCorners = new float[8];
        propagator.getCurrentCorners(newCorners, null);

        for (int i = 0; i < 4; i++) {
            float initialV = initialCorners[i * 2 + 1];
            float newV = newCorners[i * 2 + 1];
            Assert.assertTrue("Corner " + i + " V should increase with positive omegaTilt", newV > initialV);
        }
    }

    @Test
    public void testAnchorFromMnnDetection_Blending() {
        CameraIntrinsicsHelper.Intrinsics intrinsics =
                new CameraIntrinsicsHelper.Intrinsics(500f, 500f, 320f, 240f, 640, 480);

        ImuCornerPropagator propagator = new ImuCornerPropagator(intrinsics, Surface.ROTATION_90, null);

        float[] mnnCorners = new float[] { 0.1f, 0.1f, 0.9f, 0.1f, 0.9f, 0.9f, 0.1f, 0.9f };
        float[] mnnConfidences = new float[] { 0.95f, 0.95f, 0.95f, 0.95f };

        // First anchor sets corners exactly
        propagator.anchorFromMnnDetection(mnnCorners, mnnConfidences);

        float[] current = new float[8];
        float[] conf = new float[4];
        propagator.getCurrentCorners(current, conf);

        Assert.assertEquals(0.1f, current[0], 0.001f);
        Assert.assertEquals(0.95f, conf[0], 0.001f);

        // Second anchor blends 0.65 MNN + 0.35 current
        float[] mnnCorners2 = new float[] { 0.2f, 0.2f, 0.8f, 0.2f, 0.8f, 0.8f, 0.2f, 0.8f };
        propagator.anchorFromMnnDetection(mnnCorners2, mnnConfidences);

        propagator.getCurrentCorners(current, conf);
        float expectedU0 = 0.65f * 0.2f + 0.35f * 0.1f; // 0.13 + 0.035 = 0.165
        Assert.assertEquals(expectedU0, current[0], 0.001f);
    }
}
