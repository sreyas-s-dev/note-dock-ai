package com.notedock.scanner.ui;

public class GuidanceUiState {
    public boolean isFullView;
    public boolean isAngleValid;
    public boolean isLocked;
    public float panCorrectionDeg;
    public float tiltCorrectionDeg;
    public float obliqueAngleDeg;
    public float qualityScore;
    public float lockProgress;
    public String primaryMessage = "";
    public String secondaryMessage = "";
    public final float[] corners = new float[8];
    public final float[] confidences = new float[4];

    public void set(
            boolean isFullView,
            boolean isAngleValid,
            boolean isLocked,
            float panCorrectionDeg,
            float tiltCorrectionDeg,
            float obliqueAngleDeg,
            float qualityScore,
            float lockProgress,
            String primaryMessage,
            String secondaryMessage,
            float[] cornersSrc,
            float[] confidencesSrc) {
        this.isFullView = isFullView;
        this.isAngleValid = isAngleValid;
        this.isLocked = isLocked;
        this.panCorrectionDeg = panCorrectionDeg;
        this.tiltCorrectionDeg = tiltCorrectionDeg;
        this.obliqueAngleDeg = obliqueAngleDeg;
        this.qualityScore = qualityScore;
        this.lockProgress = lockProgress;
        this.primaryMessage = primaryMessage != null ? primaryMessage : "";
        this.secondaryMessage = secondaryMessage != null ? secondaryMessage : "";
        if (cornersSrc != null) {
            System.arraycopy(cornersSrc, 0, this.corners, 0, Math.min(8, cornersSrc.length));
        }
        if (confidencesSrc != null) {
            System.arraycopy(confidencesSrc, 0, this.confidences, 0, Math.min(4, confidencesSrc.length));
        }
    }
}
