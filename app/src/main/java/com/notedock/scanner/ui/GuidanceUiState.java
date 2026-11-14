package com.notedock.scanner.ui;

public class GuidanceUiState {
    public boolean isFullView;
    public boolean isAngleValid;
    public boolean isLocked;
    public int clippingState; // 0=ALL_IN_FRAME, 1=RIGHT, 2=LEFT, 3=TOP, 4=BOTTOM, 5=CORNER, 6=NOT_FOUND
    public float panCorrectionDeg;
    public float tiltCorrectionDeg;
    public float obliqueAngleDeg;
    public float qualityScore;
    public float lockProgress;
    public String primaryMessage = "";
    public String secondaryMessage = "";
    public String gimbalPacket = "";
    public final float[] corners = new float[8];
    public final float[] confidences = new float[4];

    public void set(
            boolean isFullView,
            boolean isAngleValid,
            boolean isLocked,
            int clippingState,
            float panCorrectionDeg,
            float tiltCorrectionDeg,
            float obliqueAngleDeg,
            float qualityScore,
            float lockProgress,
            String primaryMessage,
            String secondaryMessage,
            String gimbalPacket,
            float[] cornersSrc,
            float[] confidencesSrc) {
        this.isFullView = isFullView;
        this.isAngleValid = isAngleValid;
        this.isLocked = isLocked;
        this.clippingState = clippingState;
        this.panCorrectionDeg = panCorrectionDeg;
        this.tiltCorrectionDeg = tiltCorrectionDeg;
        this.obliqueAngleDeg = obliqueAngleDeg;
        this.qualityScore = qualityScore;
        this.lockProgress = lockProgress;
        this.primaryMessage = primaryMessage != null ? primaryMessage : "";
        this.secondaryMessage = secondaryMessage != null ? secondaryMessage : "";
        this.gimbalPacket = gimbalPacket != null ? gimbalPacket : "";
        if (cornersSrc != null) {
            System.arraycopy(cornersSrc, 0, this.corners, 0, Math.min(8, cornersSrc.length));
        }
        if (confidencesSrc != null) {
            System.arraycopy(confidencesSrc, 0, this.confidences, 0, Math.min(4, confidencesSrc.length));
        }
    }
}
