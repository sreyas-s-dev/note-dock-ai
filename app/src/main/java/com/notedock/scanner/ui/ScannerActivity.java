package com.notedock.scanner.ui;

import android.Manifest;
import android.content.pm.PackageManager;
import android.hardware.SensorManager;
import android.os.Bundle;
import android.util.Size;
import android.view.Surface;
import android.widget.TextView;
import android.widget.Toast;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;
import androidx.camera.core.Camera;
import androidx.camera.core.CameraSelector;
import androidx.camera.core.ImageAnalysis;
import androidx.camera.core.Preview;
import androidx.camera.core.resolutionselector.ResolutionSelector;
import androidx.camera.core.resolutionselector.ResolutionStrategy;
import androidx.camera.lifecycle.ProcessCameraProvider;
import androidx.camera.view.PreviewView;
import androidx.core.content.ContextCompat;
import com.google.android.material.card.MaterialCardView;
import com.google.android.material.color.MaterialColors;
import com.google.android.material.progressindicator.CircularProgressIndicator;
import com.google.common.util.concurrent.ListenableFuture;
import com.notedock.scanner.R;
import com.notedock.scanner.math.CameraIntrinsicsHelper;
import com.notedock.scanner.math.ImuCornerPropagator;
import com.notedock.scanner.math.ZeroOpenCvPoseMath;
import com.notedock.scanner.vision.MnnZeroCopyDetector;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class ScannerActivity extends AppCompatActivity {

    private static final int TARGET_WIDTH = 640;
    private static final int TARGET_HEIGHT = 480;

    private PreviewView previewView;
    private NotebookOverlayView overlayView;
    private MaterialCardView hudCard;
    private TextView tvPrimaryMessage;
    private TextView tvSecondaryMessage;
    private CircularProgressIndicator lockProgressIndicator;

    private SensorManager sensorManager;
    private ImuCornerPropagator imuPropagator;
    private ZeroOpenCvPoseMath poseMath;
    private CameraIntrinsicsHelper.Intrinsics intrinsics;
    private final GuidanceUiState guidanceUiState = new GuidanceUiState();

    private MnnZeroCopyDetector mnnDetector;
    private ExecutorService cameraExecutor;

    private int surfaceContainerColor;
    private int primaryContainerColor;
    private int tertiaryContainerColor;

    private final ActivityResultLauncher<String> cameraPermissionLauncher =
            registerForActivityResult(new ActivityResultContracts.RequestPermission(), isGranted -> {
                if (isGranted) {
                    startCamera();
                } else {
                    Toast.makeText(this, "Camera permission is required for notebook scanning", Toast.LENGTH_LONG).show();
                    finish();
                }
            });

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_scanner);

        previewView = findViewById(R.id.previewView);
        overlayView = findViewById(R.id.overlayView);
        hudCard = findViewById(R.id.hudCard);
        tvPrimaryMessage = findViewById(R.id.tvPrimaryMessage);
        tvSecondaryMessage = findViewById(R.id.tvSecondaryMessage);
        lockProgressIndicator = findViewById(R.id.lockProgressIndicator);

        surfaceContainerColor = MaterialColors.getColor(hudCard, com.google.android.material.R.attr.colorSurfaceContainerHigh, 0xFF2A2A2A);
        primaryContainerColor = MaterialColors.getColor(hudCard, com.google.android.material.R.attr.colorPrimaryContainer, 0xFF8BF8CD);
        tertiaryContainerColor = MaterialColors.getColor(hudCard, com.google.android.material.R.attr.colorTertiaryContainer, 0xFFFFDBCF);

        sensorManager = (SensorManager) getSystemService(SENSOR_SERVICE);
        poseMath = new ZeroOpenCvPoseMath();
        intrinsics = CameraIntrinsicsHelper.Intrinsics.createDefault(TARGET_WIDTH, TARGET_HEIGHT);

        int currentRotation = getDisplay() != null ? getDisplay().getRotation() : Surface.ROTATION_90;
        imuPropagator = new ImuCornerPropagator(intrinsics, currentRotation,
                (corners, confidences) -> runOnUiThread(() -> onTrackerTick(corners, confidences)));

        mnnDetector = new MnnZeroCopyDetector(this,
                (corners, confidences, boxConfidence) -> imuPropagator.anchorFromMnnDetection(corners, confidences));

        cameraExecutor = Executors.newSingleThreadExecutor();

        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) {
            startCamera();
        } else {
            cameraPermissionLauncher.launch(Manifest.permission.CAMERA);
        }
    }

    private void onTrackerTick(float[] corners, float[] confidences) {
        poseMath.evaluate(corners, confidences, intrinsics, guidanceUiState);
        overlayView.updateState(guidanceUiState);

        tvPrimaryMessage.setText(guidanceUiState.primaryMessage);
        tvSecondaryMessage.setText(guidanceUiState.secondaryMessage);
        lockProgressIndicator.setProgressCompat((int) (guidanceUiState.lockProgress * 100), true);

        if (guidanceUiState.isLocked) {
            hudCard.setCardBackgroundColor(primaryContainerColor);
        } else if (!guidanceUiState.isFullView && guidanceUiState.qualityScore >= 0.35f) {
            hudCard.setCardBackgroundColor(tertiaryContainerColor);
        } else {
            hudCard.setCardBackgroundColor(surfaceContainerColor);
        }
    }

    private void startCamera() {
        ListenableFuture<ProcessCameraProvider> cameraProviderFuture = ProcessCameraProvider.getInstance(this);
        cameraProviderFuture.addListener(() -> {
            try {
                ProcessCameraProvider cameraProvider = cameraProviderFuture.get();

                Preview preview = new Preview.Builder().build();
                preview.setSurfaceProvider(previewView.getSurfaceProvider());

                ResolutionSelector resolutionSelector = new ResolutionSelector.Builder()
                        .setResolutionStrategy(new ResolutionStrategy(
                                new Size(TARGET_WIDTH, TARGET_HEIGHT),
                                ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER))
                        .build();

                ImageAnalysis imageAnalysis = new ImageAnalysis.Builder()
                        .setResolutionSelector(resolutionSelector)
                        .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                        .setOutputImageFormat(ImageAnalysis.OUTPUT_IMAGE_FORMAT_YUV_420_888)
                        .setImageQueueDepth(1)
                        .build();

                imageAnalysis.setAnalyzer(cameraExecutor, mnnDetector::detectFromYuv);

                CameraSelector cameraSelector = CameraSelector.DEFAULT_BACK_CAMERA;
                cameraProvider.unbindAll();
                Camera camera = cameraProvider.bindToLifecycle(this, cameraSelector, preview, imageAnalysis);

                // Update intrinsics with physical camera sensor values
                intrinsics = CameraIntrinsicsHelper.extractFromCameraInfo(camera.getCameraInfo(), TARGET_WIDTH, TARGET_HEIGHT);
                imuPropagator.setIntrinsics(intrinsics);

            } catch (Exception e) {
                Toast.makeText(this, "Failed to bind camera: " + e.getMessage(), Toast.LENGTH_SHORT).show();
            }
        }, ContextCompat.getMainExecutor(this));
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (getDisplay() != null) {
            imuPropagator.setDisplayRotation(getDisplay().getRotation());
        }
        imuPropagator.register(sensorManager);
    }

    @Override
    protected void onPause() {
        super.onPause();
        imuPropagator.unregister(sensorManager);
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (cameraExecutor != null) {
            cameraExecutor.shutdown();
        }
        if (mnnDetector != null) {
            mnnDetector.release();
        }
    }
}
