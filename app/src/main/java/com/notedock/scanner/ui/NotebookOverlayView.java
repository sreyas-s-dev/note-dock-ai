package com.notedock.scanner.ui;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.DashPathEffect;
import android.graphics.Paint;
import android.graphics.Path;
import android.util.AttributeSet;
import android.view.View;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import com.google.android.material.color.MaterialColors;
import com.notedock.scanner.vision.DocumentDetector;

public class NotebookOverlayView extends View {

    private final Paint strokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint cornerPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint arrowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint clippedEdgePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path quadPath = new Path();

    // Normalized coordinates [0, 1]
    private final float[] corners = new float[8];
    private boolean isLocked = false;
    private boolean hasValidDetection = false;
    private int clippingState = 0;
    private float panCorrectionDeg = 0f;
    private float tiltCorrectionDeg = 0f;

    private int primaryColor;
    private int primaryContainerColor;
    private int tertiaryColor;
    private int tertiaryContainerColor;
    private int errorColor;

    public NotebookOverlayView(Context context) {
        super(context);
        init();
    }

    public NotebookOverlayView(Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        init();
    }

    public NotebookOverlayView(Context context, @Nullable AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        init();
    }

    private void init() {
        primaryColor = MaterialColors.getColor(this, androidx.appcompat.R.attr.colorPrimary, 0xFF006C50);
        primaryContainerColor = MaterialColors.getColor(this, com.google.android.material.R.attr.colorPrimaryContainer, 0xFF8BF8CD);
        tertiaryColor = MaterialColors.getColor(this, com.google.android.material.R.attr.colorTertiary, 0xFF984715);
        tertiaryContainerColor = MaterialColors.getColor(this, com.google.android.material.R.attr.colorTertiaryContainer, 0xFFFFDBCF);
        errorColor = 0xFFE53935; // Bright red for clipped edges

        strokePaint.setStyle(Paint.Style.STROKE);
        strokePaint.setStrokeWidth(6.0f);
        strokePaint.setStrokeCap(Paint.Cap.ROUND);
        strokePaint.setStrokeJoin(Paint.Join.ROUND);

        clippedEdgePaint.setStyle(Paint.Style.STROKE);
        clippedEdgePaint.setStrokeWidth(8.0f);
        clippedEdgePaint.setColor(errorColor);
        clippedEdgePaint.setPathEffect(new DashPathEffect(new float[]{20f, 12f}, 0));

        cornerPaint.setStyle(Paint.Style.STROKE);
        cornerPaint.setStrokeWidth(12.0f);
        cornerPaint.setStrokeCap(Paint.Cap.ROUND);

        fillPaint.setStyle(Paint.Style.FILL);

        arrowPaint.setStyle(Paint.Style.STROKE);
        arrowPaint.setStrokeWidth(8.0f);
        arrowPaint.setStrokeCap(Paint.Cap.ROUND);
    }

    public void updateState(@NonNull GuidanceUiState state) {
        System.arraycopy(state.corners, 0, this.corners, 0, 8);
        this.isLocked = state.isLocked;
        this.hasValidDetection = state.qualityScore >= 0.25f && state.clippingState != DocumentDetector.CLIPPING_NOT_FOUND;
        this.clippingState = state.clippingState;
        this.panCorrectionDeg = state.panCorrectionDeg;
        this.tiltCorrectionDeg = state.tiltCorrectionDeg;
        postInvalidateOnAnimation();
    }

    @Override
    protected void onDraw(@NonNull Canvas canvas) {
        super.onDraw(canvas);

        if (!hasValidDetection) {
            return;
        }

        int w = getWidth();
        int h = getHeight();

        // Screen pixel coordinates for 4 corners [TL, TR, BR, BL]
        float x0 = corners[0] * w; float y0 = corners[1] * h;
        float x1 = corners[2] * w; float y1 = corners[3] * h;
        float x2 = corners[4] * w; float y2 = corners[5] * h;
        float x3 = corners[6] * w; float y3 = corners[7] * h;

        int activeColor = isLocked ? primaryColor : tertiaryColor;
        int activeContainerColor = isLocked ? primaryContainerColor : tertiaryContainerColor;

        strokePaint.setColor(activeColor);
        cornerPaint.setColor(activeColor);

        // Translucent fill inside the quad
        fillPaint.setColor((activeContainerColor & 0x00FFFFFF) | 0x2A000000);

        // Draw Perspective Quadrilateral
        quadPath.rewind();
        quadPath.moveTo(x0, y0);
        quadPath.lineTo(x1, y1);
        quadPath.lineTo(x2, y2);
        quadPath.lineTo(x3, y3);
        quadPath.close();

        canvas.drawPath(quadPath, fillPaint);
        canvas.drawPath(quadPath, strokePaint);

        // Draw Corner Accents (Tick Marks)
        drawCornerAccent(canvas, x0, y0, x1 - x0, y1 - y0, x3 - x0, y3 - y0);
        drawCornerAccent(canvas, x1, y1, x0 - x1, y0 - y1, x2 - x1, y2 - y1);
        drawCornerAccent(canvas, x2, y2, x1 - x2, y1 - y2, x3 - x2, y3 - y2);
        drawCornerAccent(canvas, x3, y3, x2 - x3, y2 - y3, x0 - x3, y0 - y3);

        // Highlight clipped border edges with warning dashed line
        if (clippingState == DocumentDetector.CLIPPING_RIGHT) {
            canvas.drawLine(x1, y1, x2, y2, clippedEdgePaint); // Right edge
        } else if (clippingState == DocumentDetector.CLIPPING_LEFT) {
            canvas.drawLine(x0, y0, x3, y3, clippedEdgePaint); // Left edge
        } else if (clippingState == DocumentDetector.CLIPPING_TOP) {
            canvas.drawLine(x0, y0, x1, y1, clippedEdgePaint); // Top edge
        } else if (clippingState == DocumentDetector.CLIPPING_BOTTOM) {
            canvas.drawLine(x3, y3, x2, y2, clippedEdgePaint); // Bottom edge
        }

        // Draw 3D Guidance Vector Arrow pointing toward target direction
        if (!isLocked && (Math.abs(panCorrectionDeg) > 1.5f || Math.abs(tiltCorrectionDeg) > 1.5f)) {
            float cx = (x0 + x1 + x2 + x3) * 0.25f;
            float cy = (y0 + y1 + y2 + y3) * 0.25f;

            float arrowLen = Math.min(w, h) * 0.18f;
            float dirX = panCorrectionDeg * 4.0f;
            float dirY = tiltCorrectionDeg * 4.0f;
            float mag = (float) Math.sqrt(dirX * dirX + dirY * dirY);
            if (mag > 1e-3f) {
                float targetX = cx + (dirX / mag) * arrowLen;
                float targetY = cy + (dirY / mag) * arrowLen;

                arrowPaint.setColor(clippingState != 0 ? errorColor : activeColor);
                canvas.drawLine(cx, cy, targetX, targetY, arrowPaint);
                canvas.drawCircle(targetX, targetY, 10f, arrowPaint);
            }
        }
    }

    private void drawCornerAccent(Canvas canvas, float x, float y, float dx1, float dy1, float dx2, float dy2) {
        float len1 = (float) Math.sqrt(dx1 * dx1 + dy1 * dy1);
        float len2 = (float) Math.sqrt(dx2 * dx2 + dy2 * dy2);
        if (len1 < 1e-3f || len2 < 1e-3f) return;

        float tickLen = 28f;
        canvas.drawLine(x, y, x + (dx1 / len1) * tickLen, y + (dy1 / len1) * tickLen, cornerPaint);
        canvas.drawLine(x, y, x + (dx2 / len2) * tickLen, y + (dy2 / len2) * tickLen, cornerPaint);
    }
}
