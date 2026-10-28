package com.notedock.scanner.math;

import com.notedock.scanner.ui.GuidanceUiState;
import org.junit.Assert;
import org.junit.Test;

public class ZeroOpenCvPoseMathTest {

    @Test
    public void testFullViewBoundaryCheck_ClippedCorner() {
        ZeroOpenCvPoseMath poseMath = new ZeroOpenCvPoseMath();
        CameraIntrinsicsHelper.Intrinsics intrinsics =
                new CameraIntrinsicsHelper.Intrinsics(500f, 500f, 320f, 240f, 640, 480);
        GuidanceUiState state = new GuidanceUiState();

        // Corner 0 is outside safe boundary (u < 0.045)
        float[] corners = new float[] {
                0.02f, 0.2f,
                0.80f, 0.2f,
                0.80f, 0.8f,
                0.20f, 0.8f
        };
        float[] conf = new float[] { 0.9f, 0.9f, 0.9f, 0.9f };

        poseMath.evaluate(corners, conf, intrinsics, state);

        Assert.assertFalse("Should report not full view when a corner is clipped", state.isFullView);
        Assert.assertFalse("Should not be locked when clipped", state.isLocked);
        Assert.assertTrue(state.primaryMessage.contains("clipped"));
    }

    @Test
    public void testPanTiltAngleCorrectionCalculation() {
        ZeroOpenCvPoseMath poseMath = new ZeroOpenCvPoseMath();
        CameraIntrinsicsHelper.Intrinsics intrinsics =
                new CameraIntrinsicsHelper.Intrinsics(500f, 500f, 320f, 240f, 640, 480);
        GuidanceUiState state = new GuidanceUiState();

        // Centroid shifted to the right: uCentroid = 0.7 (deltaU = +0.2)
        // deltaU * W = 0.2 * 640 = 128 px
        // panAngle = atan2(128, 500) * 180 / PI ~ 14.36 degrees
        float[] corners = new float[] {
                0.6f, 0.4f,
                0.8f, 0.4f,
                0.8f, 0.6f,
                0.6f, 0.6f
        };
        float[] conf = new float[] { 0.9f, 0.9f, 0.9f, 0.9f };

        poseMath.evaluate(corners, conf, intrinsics, state);

        Assert.assertTrue("Should be in full view", state.isFullView);
        Assert.assertEquals(14.36f, state.panCorrectionDeg, 0.5f);
        Assert.assertEquals(0.0f, state.tiltCorrectionDeg, 0.5f);
        Assert.assertTrue("Message should advise panning right", state.primaryMessage.contains("Pan RIGHT"));
    }

    @Test
    public void testObliqueAngleRecoveryAndLock() {
        ZeroOpenCvPoseMath poseMath = new ZeroOpenCvPoseMath();
        CameraIntrinsicsHelper.Intrinsics intrinsics =
                new CameraIntrinsicsHelper.Intrinsics(500f, 500f, 320f, 240f, 640, 480);
        GuidanceUiState state = new GuidanceUiState();

        // Synthetic oblique projection of a notebook viewed from side-top
        // Centered roughly around (0.5, 0.5)
        // Perspective foreshortening: top edge shorter than bottom edge
        float[] corners = new float[] {
                0.32f, 0.22f, // TL
                0.68f, 0.22f, // TR
                0.78f, 0.78f, // BR
                0.22f, 0.78f  // BL
        };
        float[] conf = new float[] { 0.95f, 0.95f, 0.95f, 0.95f };

        poseMath.evaluate(corners, conf, intrinsics, state);

        Assert.assertTrue("Should be full view", state.isFullView);
        Assert.assertTrue("Oblique angle should be > 15 degrees", state.obliqueAngleDeg > 15.0f);
        Assert.assertTrue("Oblique angle should be < 58 degrees", state.obliqueAngleDeg < 58.0f);
        Assert.assertTrue("Angle should be marked valid", state.isAngleValid);
        Assert.assertTrue("Lock progress should be high", state.lockProgress > 0.8f);
    }

    @Test
    public void testLowConfidenceTriggersScanningState() {
        ZeroOpenCvPoseMath poseMath = new ZeroOpenCvPoseMath();
        CameraIntrinsicsHelper.Intrinsics intrinsics =
                new CameraIntrinsicsHelper.Intrinsics(500f, 500f, 320f, 240f, 640, 480);
        GuidanceUiState state = new GuidanceUiState();

        float[] corners = new float[] { 0.3f, 0.3f, 0.7f, 0.3f, 0.7f, 0.7f, 0.3f, 0.7f };
        float[] conf = new float[] { 0.2f, 0.1f, 0.2f, 0.1f }; // Low confidence

        poseMath.evaluate(corners, conf, intrinsics, state);

        Assert.assertFalse("Should not be locked", state.isLocked);
        Assert.assertEquals(0.0f, state.lockProgress, 0.01f);
        Assert.assertTrue("Should prompt scanning surface", state.secondaryMessage.contains("Scanning"));
    }
}
