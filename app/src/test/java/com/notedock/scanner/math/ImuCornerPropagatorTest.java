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
        ImuCornerPropagator propagator = new ImuCornerPropagator(intrinsics, Surface.ROTATION_90, (corners, confidences, state) -> {
            System.arraycopy(corners, 0, updatedCorners[0], 0, 8);
        });

        float[] initialCorners = new float[8];
        propagator.getCurrentCorners(initialCorners, null);

        float omegaPan = 0.5f; // rad/s
        float omegaTilt = 0.0f;
        float omegaRoll = 0.0f;
        float dt = 0.016f;

        propagator.propagateCorners(omegaPan, omegaTilt, omegaRoll, dt);

        float[] newCorners = new float[8];
        propagator.getCurrentCorners(newCorners, null);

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
    public void testAnchorFromVisionDetection_Blending() {
        CameraIntrinsicsHelper.Intrinsics intrinsics =
                new CameraIntrinsicsHelper.Intrinsics(500f, 500f, 320f, 240f, 640, 480);

        ImuCornerPropagator propagator = new ImuCornerPropagator(intrinsics, Surface.ROTATION_90, null);

        float[] visionCorners = new float[] { 0.1f, 0.1f, 0.9f, 0.1f, 0.9f, 0.9f, 0.1f, 0.9f };
        float[] visionConfidences = new float[] { 0.95f, 0.95f, 0.95f, 0.95f };

        // First anchor sets corners exactly
        propagator.anchorFromVisionDetection(visionCorners, visionConfidences, 0);

        float[] current = new float[8];
        float[] conf = new float[4];
        propagator.getCurrentCorners(current, conf);

        Assert.assertEquals(0.1f, current[0], 0.001f);
        Assert.assertEquals(0.95f, conf[0], 0.001f);

        // Second anchor blends 0.75 Vision + 0.25 current
        float[] visionCorners2 = new float[] { 0.2f, 0.2f, 0.8f, 0.2f, 0.8f, 0.8f, 0.2f, 0.8f };
        propagator.anchorFromVisionDetection(visionCorners2, visionConfidences, 0);

        propagator.getCurrentCorners(current, conf);
        float expectedU0 = 0.75f * 0.2f + 0.25f * 0.1f; // 0.15 + 0.025 = 0.175
        Assert.assertEquals(expectedU0, current[0], 0.001f);
    }
}
