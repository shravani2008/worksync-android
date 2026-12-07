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

                if ("ENTRY".equalsIgnoreCase(action.trim())) {
                    repository.validateEntrySessionBeforeWorkSelection(
                            sessionId.trim(),
                            token.trim(),
                            internId.trim(),
                            internName != null ? internName : "Intern",
                            "General",
                            new QRSessionRepository.SessionCallback<QRSessionRepository.ValidatedQrContext>() {
                                @Override
                                public void onSuccess(QRSessionRepository.ValidatedQrContext ctx) {
                                    binding.layoutScannerProcessing.setVisibility(View.GONE);
                                    showWorkTypeSelectionDialog(ctx);
                                }

                                @Override
                                public void onError(String errorMessage) {
                                    showScanError(errorMessage);
                                }
                            }
                    );
                } else {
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
                }

            } catch (Exception e) {
                showScanError("Failed to parse attendance payload: " + e.getMessage());
            }
        });
    }

    private void showWorkTypeSelectionDialog(QRSessionRepository.ValidatedQrContext ctx) {
        int pad = (int) (18 * getResources().getDisplayMetrics().density);
        LinearLayout container = new LinearLayout(this);
        container.setOrientation(LinearLayout.VERTICAL);
        container.setPadding(pad, pad / 2, pad, 0);

        TextView subtitle = new TextView(this);
        subtitle.setText("Choose today's work type & hourly rate before completing Check-In:");
        subtitle.setTextSize(13f);
        subtitle.setPadding(0, 0, 0, pad / 2);
        container.addView(subtitle);

        RadioGroup radioGroup = new RadioGroup(this);
        WorkType[] options = WorkType.values();
        int defaultRadioId = View.generateViewId();
        int selectedIdx = 1; // SAMITI_WORK (₹70/hr) default

        for (int i = 0; i < options.length; i++) {
            RadioButton rb = new RadioButton(this);
            rb.setId(i == selectedIdx ? defaultRadioId : View.generateViewId());
            rb.setTag(options[i]);
            rb.setText(options[i].getDisplayLabel());
            rb.setTextSize(14f);
            rb.setPadding(8, 10, 8, 10);
            radioGroup.addView(rb);
        }
        radioGroup.check(defaultRadioId);
        container.addView(radioGroup);

        EditText etCustomRate = new EditText(this);
        etCustomRate.setHint("Enter Hourly Price (₹/hr) * e.g. 120, 150");
        etCustomRate.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        etCustomRate.setVisibility(View.GONE);
        LinearLayout.LayoutParams rateParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        rateParams.topMargin = pad / 2;
        etCustomRate.setLayoutParams(rateParams);
        container.addView(etCustomRate);

        EditText etProjectName = new EditText(this);
        etProjectName.setHint("Outside Samiti Project Name (Optional)");
        etProjectName.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_WORDS);
        etProjectName.setVisibility(View.GONE);
        LinearLayout.LayoutParams etParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        etParams.topMargin = pad / 3;
        etProjectName.setLayoutParams(etParams);
        container.addView(etProjectName);

        radioGroup.setOnCheckedChangeListener((group, checkedId) -> {
            RadioButton checked = group.findViewById(checkedId);
            WorkType picked = checked != null ? (WorkType) checked.getTag() : WorkType.SAMITI_WORK;
            etCustomRate.setVisibility(picked != null && picked.isCustomRate() ? View.VISIBLE : View.GONE);
            etProjectName.setVisibility(picked != null && picked.isExternalProject() ? View.VISIBLE : View.GONE);
        });

        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle("Today's Work Type & Payment")
                .setView(container)
                .setCancelable(false)
                .setPositiveButton("Confirm Check-In", null)
                .setNegativeButton("Cancel", (d, which) -> isProcessing.set(false))
                .create();
        dialog.setOnShowListener(d -> dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            int checkedId = radioGroup.getCheckedRadioButtonId();
            RadioButton checked = radioGroup.findViewById(checkedId);
            WorkType chosen = checked != null ? (WorkType) checked.getTag() : WorkType.SAMITI_WORK;
            double rateToSave = chosen.getHourlyRate();
            if (chosen.isCustomRate()) {
                String rateStr = etCustomRate.getText() != null ? etCustomRate.getText().toString().trim() : "";
                if (rateStr.isEmpty()) {
                    etCustomRate.setError("Enter custom hourly rate in ₹");
                    etCustomRate.requestFocus();
                    return;
                }
                try {
                    rateToSave = Double.parseDouble(rateStr);
                    if (rateToSave <= 0 || rateToSave > 5000) {
                        etCustomRate.setError("Enter rate between ₹1 and ₹5000/hr");
                        etCustomRate.requestFocus();
                        return;
                    }
                } catch (NumberFormatException ex) {
                    etCustomRate.setError("Enter a valid numeric rate");
                    etCustomRate.requestFocus();
                    return;
                }
            }

            String projectNote = etProjectName.getText() != null ? etProjectName.getText().toString().trim() : "";
            dialog.dismiss();

            binding.layoutScannerProcessing.setVisibility(View.VISIBLE);
            repository.commitEntryCheckIn(ctx, chosen, rateToSave, projectNote,
                    new QRSessionRepository.SessionCallback<AttendanceRecord>() {
                        @Override
                        public void onSuccess(AttendanceRecord record) {
                            binding.layoutScannerProcessing.setVisibility(View.GONE);
                            showSuccessDialog(record, "ENTRY");
                        }

                        @Override
                        public void onError(String errorMessage) {
                            showScanError(errorMessage);
                        }
                    });
        }));
        dialog.show();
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
