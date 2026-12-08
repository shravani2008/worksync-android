package com.example.worksync.ui.intern.qrscan;

import android.Manifest;
import android.annotation.SuppressLint;
import android.content.Context;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.os.VibratorManager;
import android.text.InputType;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.TextView;
import android.widget.Toast;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.camera.core.Camera;
import androidx.camera.core.CameraSelector;
import androidx.camera.core.ImageAnalysis;
import androidx.camera.core.ImageProxy;
import androidx.camera.core.Preview;
import androidx.camera.lifecycle.ProcessCameraProvider;
import androidx.core.content.ContextCompat;
import com.example.worksync.data.model.AttendanceRecord;
import com.example.worksync.data.model.WorkType;
import com.example.worksync.data.repository.QRSessionRepository;
import com.example.worksync.databinding.ActivityQrScannerBinding;
import com.example.worksync.utils.DateTimeUtils;
import com.example.worksync.utils.PreferenceManager;
import com.example.worksync.utils.WindowInsetsHelper;
import com.google.common.util.concurrent.ListenableFuture;
import com.google.mlkit.vision.barcode.BarcodeScanner;
import com.google.mlkit.vision.barcode.BarcodeScannerOptions;
import com.google.mlkit.vision.barcode.BarcodeScanning;
import com.google.mlkit.vision.barcode.common.Barcode;
import com.google.mlkit.vision.common.InputImage;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;

public class QRScannerActivity extends AppCompatActivity {

    private ActivityQrScannerBinding binding;
    private QRSessionRepository repository;
    private PreferenceManager preferenceManager;

    private ExecutorService cameraExecutor;
    private BarcodeScanner barcodeScanner;
    private Camera camera;
    private boolean isTorchOn = false;
    private final AtomicBoolean isProcessing = new AtomicBoolean(false);
    private long lastWrongQrToastMs = 0L;

    private final ActivityResultLauncher<String> requestPermissionLauncher =
            registerForActivityResult(new ActivityResultContracts.RequestPermission(), isGranted -> {
                if (isGranted) {
                    startCamera();
                } else {
                    Toast.makeText(this, "Camera permission is required to scan attendance QR codes.", Toast.LENGTH_LONG).show();
                    finish();
                }
            });

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityQrScannerBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());
        WindowInsetsHelper.applySystemBarInsets(binding.getRoot(), binding.scannerTopBar);

        repository = new QRSessionRepository();
        preferenceManager = new PreferenceManager(this);
        cameraExecutor = Executors.newSingleThreadExecutor();

        binding.btnCloseScanner.setOnClickListener(v -> finish());
        binding.btnToggleTorch.setOnClickListener(v -> toggleTorch());

        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) {
            startCamera();
        } else {
            requestPermissionLauncher.launch(Manifest.permission.CAMERA);
        }
    }

    private void startCamera() {
        ListenableFuture<ProcessCameraProvider> cameraProviderFuture = ProcessCameraProvider.getInstance(this);
        cameraProviderFuture.addListener(() -> {
            try {
                ProcessCameraProvider cameraProvider = cameraProviderFuture.get();
                bindCameraUseCases(cameraProvider);
            } catch (ExecutionException | InterruptedException e) {
                Toast.makeText(this, "Error starting camera: " + e.getMessage(), Toast.LENGTH_SHORT).show();
            }
        }, ContextCompat.getMainExecutor(this));
    }

    private void bindCameraUseCases(@NonNull ProcessCameraProvider cameraProvider) {
        Preview preview = new Preview.Builder().build();
        preview.setSurfaceProvider(binding.viewFinder.getSurfaceProvider());

        CameraSelector cameraSelector = CameraSelector.DEFAULT_BACK_CAMERA;

        ImageAnalysis imageAnalysis = new ImageAnalysis.Builder()
                .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                .build();

        BarcodeScannerOptions options = new BarcodeScannerOptions.Builder()
                .setBarcodeFormats(Barcode.FORMAT_QR_CODE)
                .build();
        barcodeScanner = BarcodeScanning.getClient(options);

        imageAnalysis.setAnalyzer(cameraExecutor, imageProxy -> processImageProxy(barcodeScanner, imageProxy));

        try {
            cameraProvider.unbindAll();
            camera = cameraProvider.bindToLifecycle(this, cameraSelector, preview, imageAnalysis);
        } catch (Exception e) {
            Toast.makeText(this, "Failed to bind camera use cases: " + e.getMessage(), Toast.LENGTH_SHORT).show();
        }
    }

    @SuppressLint("UnsafeOptInUsageError")
    private void processImageProxy(BarcodeScanner scanner, ImageProxy imageProxy) {
        if (isProcessing.get()) {
            imageProxy.close();
            return;
        }

        if (imageProxy.getImage() != null) {
            InputImage inputImage = InputImage.fromMediaImage(
                    imageProxy.getImage(),
                    imageProxy.getImageInfo().getRotationDegrees()
            );

            scanner.process(inputImage)
                    .addOnSuccessListener(barcodes -> {
                        for (Barcode barcode : barcodes) {
                            String rawValue = barcode.getRawValue();
                            if (rawValue != null && rawValue.startsWith("worksync://attendance")) {
                                if (isProcessing.compareAndSet(false, true)) {
                                    handleScannedQRCode(rawValue);
                                }
                                break;
                            } else if (rawValue != null && !rawValue.trim().isEmpty()) {
                                long now = System.currentTimeMillis();
                                if (now - lastWrongQrToastMs > 3000L) {
                                    lastWrongQrToastMs = now;
                                    runOnUiThread(() -> Toast.makeText(this,
                                            "Not a WorkSync Attendance QR code.", Toast.LENGTH_SHORT).show());
                                }
                            }
                        }
                    })
                    .addOnCompleteListener(task -> imageProxy.close());
        } else {
            imageProxy.close();
        }
    }

    private void handleScannedQRCode(String qrUrl) {
        runOnUiThread(() -> {
            triggerHapticFeedback();
            binding.layoutScannerProcessing.setVisibility(View.VISIBLE);

            try {
                Uri uri = Uri.parse(qrUrl.trim());
                String sessionId = uri.getQueryParameter("sessionId");
                String token = uri.getQueryParameter("token");
                String action = uri.getQueryParameter("action");

                if (sessionId == null || sessionId.trim().isEmpty()
                        || token == null || token.trim().isEmpty()
                        || action == null || action.trim().isEmpty()) {
                    showScanError("Invalid QR Code structure.");
                    return;
                }

                String internId = preferenceManager.getInternId();
                String internName = preferenceManager.getDisplayName();

                if (internId == null || internId.trim().isEmpty()) {
                    showScanError("Student profile is not linked yet. Please Sign Out and Sign In again.");
                    return;
                }

                // Rate & Work Category are pre-locked by Admin on the scanned Entry QR session.
                repository.verifyAndRecordAttendance(
                        sessionId.trim(),
                        token.trim(),
                        action.trim(),
                        internId.trim(),
                        internName != null ? internName : "Intern",
                        "General",
                        new QRSessionRepository.SessionCallback<AttendanceRecord>() {
                            @Override
                            public void onSuccess(AttendanceRecord record) {
                                binding.layoutScannerProcessing.setVisibility(View.GONE);
                                showSuccessDialog(record, action);
                            }

                            @Override
                            public void onError(String errorMessage) {
                                showScanError(errorMessage);
                            }
                        }
                );

            } catch (Exception e) {
                showScanError("Failed to parse attendance payload: " + e.getMessage());
            }
        });
    }

    private void showSuccessDialog(AttendanceRecord record, String action) {
        String title = "ENTRY".equalsIgnoreCase(action) ? "Check-In Confirmed!" : "Check-Out Confirmed!";
        String timeStr = "ENTRY".equalsIgnoreCase(action)
                ? DateTimeUtils.formatTime(record.getCheckInTime())
                : DateTimeUtils.formatTime(record.getCheckOutTime());

        StringBuilder msg = new StringBuilder();
        msg.append("Timestamp: ").append(timeStr).append("\n");
        msg.append("Date: ").append(record.getDate()).append("\n");
        msg.append("Work Type: ").append(record.getFormattedWorkSummary()).append("\n");
        if ("EXIT".equalsIgnoreCase(action)) {
            msg.append("Total Worked: ").append(DateTimeUtils.formatDuration(record.getTotalMinutes())).append("\n");
        }
        msg.append("Status: ").append(record.getStatus());

        new AlertDialog.Builder(this)
                .setTitle(title)
                .setMessage(msg.toString())
                .setCancelable(false)
                .setPositiveButton("Done", (dialog, which) -> finish())
                .show();
    }

    private void showScanError(String errorMessage) {
        binding.layoutScannerProcessing.setVisibility(View.GONE);
        new AlertDialog.Builder(this)
                .setTitle("Attendance Verification Failed")
                .setMessage(errorMessage)
                .setPositiveButton("Try Again", (dialog, which) -> isProcessing.set(false))
                .setNegativeButton("Cancel", (dialog, which) -> finish())
                .setOnCancelListener(dialog -> isProcessing.set(false))
                .show();
    }

    private void toggleTorch() {
        if (camera != null && camera.getCameraInfo().hasFlashUnit()) {
            isTorchOn = !isTorchOn;
            camera.getCameraControl().enableTorch(isTorchOn);
        }
    }

    private void triggerHapticFeedback() {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                VibratorManager manager = (VibratorManager) getSystemService(Context.VIBRATOR_MANAGER_SERVICE);
                if (manager != null) {
                    manager.getDefaultVibrator().vibrate(VibrationEffect.createOneShot(150, VibrationEffect.DEFAULT_AMPLITUDE));
                }
            } else {
                Vibrator v = (Vibrator) getSystemService(Context.VIBRATOR_SERVICE);
                if (v != null) {
                    v.vibrate(150);
                }
            }
        } catch (Exception ignored) {}
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (barcodeScanner != null) {
            barcodeScanner.close();
        }
        if (cameraExecutor != null) {
            cameraExecutor.shutdown();
        }
    }
}
