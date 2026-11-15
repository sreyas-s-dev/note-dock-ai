package com.notedock.scanner;

import android.content.Intent;
import android.os.Bundle;

import androidx.appcompat.app.AppCompatActivity;
import androidx.camera.core.CameraSelector;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;

import com.google.android.material.button.MaterialButton;
import com.notedock.scanner.ui.ScannerActivity;

public class MainActivity extends AppCompatActivity {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        WindowCompat.enableEdgeToEdge(getWindow());
        setContentView(R.layout.activity_main);
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main), (v, insets) -> {
            Insets systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom);
            return insets;
        });

        MaterialButton btnRearCamera = findViewById(R.id.btnRearCamera);
        MaterialButton btnFrontCamera = findViewById(R.id.btnFrontCamera);

        btnRearCamera.setOnClickListener(v -> launchScanner(CameraSelector.LENS_FACING_BACK));
        btnFrontCamera.setOnClickListener(v -> launchScanner(CameraSelector.LENS_FACING_FRONT));
    }

    private void launchScanner(int cameraFacing) {
        Intent intent = new Intent(this, ScannerActivity.class);
        intent.putExtra(ScannerActivity.EXTRA_CAMERA_FACING, cameraFacing);
        startActivity(intent);
    }
}