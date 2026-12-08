package com.example.worksync.ui.admin.qrmanagement;

import android.os.Bundle;
import android.os.CountDownTimer;
import android.view.View;
import android.widget.Toast;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import com.example.worksync.R;
import com.example.worksync.data.model.QRSession;
import com.example.worksync.data.model.QRSessionAction;
import com.example.worksync.data.model.WorkType;
import com.example.worksync.data.repository.QRSessionRepository;
import com.example.worksync.databinding.ActivityDynamicQrHostBinding;
import com.example.worksync.utils.Constants;
import com.example.worksync.utils.PreferenceManager;
import com.example.worksync.utils.WindowInsetsHelper;
import com.google.firebase.firestore.ListenerRegistration;

public class DynamicQRHostActivity extends AppCompatActivity {

    private ActivityDynamicQrHostBinding binding;
    private QRSessionRepository repository;
    private PreferenceManager preferenceManager;

    private QRSessionAction currentAction = QRSessionAction.ENTRY;
    private WorkType selectedWorkType = WorkType.SAMITI_WORK;
    private String selectedWorkLabel = "Samiti Projects";
    private double selectedHourlyRate = 70.0;
    private String selectedProjectName = "";
    private boolean awaitingCustomGenerate = false;
    private String currentSessionId;
    private CountDownTimer countDownTimer;
    private ListenerRegistration sessionListenerRegistration;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityDynamicQrHostBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());
        WindowInsetsHelper.applySystemBarInsets(binding.getRoot(), binding.toolbarQRHost);

        repository = new QRSessionRepository();
        preferenceManager = new PreferenceManager(this);

        String actionExtra = getIntent().getStringExtra(Constants.EXTRA_QR_ACTION);
        if (actionExtra != null) {
            currentAction = QRSessionAction.fromString(actionExtra);
        }

        initUI();
        generateNewSession();
    }

    private void initUI() {
        binding.toolbarQRHost.setNavigationOnClickListener(v -> finish());

        String actionTitle = (currentAction == QRSessionAction.ENTRY)
                ? "SESSION: ENTRY ATTENDANCE"
                : "SESSION: EXIT ATTENDANCE";
        binding.chipQRAction.setText(actionTitle);

        if (currentAction == QRSessionAction.ENTRY) {
            binding.cardWorkTypeSelector.setVisibility(View.VISIBLE);
            updateWorkTypeButtonStyles("SAMITI");
            binding.btnQrNonProject.setOnClickListener(v -> {
                selectedWorkType = WorkType.NO_WORK_TODAY;
                selectedWorkLabel = "Non Project";
                selectedHourlyRate = 50.0;
                selectedProjectName = "";
                awaitingCustomGenerate = false;
                binding.layoutOtherProjectInputs.setVisibility(View.GONE);
                updateWorkTypeButtonStyles("NON_PROJECT");
                updateLockedRateLabel();
                generateNewSession();
            });
            binding.btnQrSamitiProject.setOnClickListener(v -> {
                selectedWorkType = WorkType.SAMITI_WORK;
                selectedWorkLabel = "Samiti Projects";
                selectedHourlyRate = 70.0;
                selectedProjectName = "";
                awaitingCustomGenerate = false;
                binding.layoutOtherProjectInputs.setVisibility(View.GONE);
                updateWorkTypeButtonStyles("SAMITI");
                updateLockedRateLabel();
                generateNewSession();
            });
            binding.btnQrOtherProject.setOnClickListener(v -> {
                awaitingCustomGenerate = true;
                cancelExistingTimer();
                detachListener();
                if (currentSessionId != null) {
                    repository.markSessionExpiredIfActive(currentSessionId);
                    currentSessionId = null;
                }
                binding.ivQRCode.setImageBitmap(null);
                binding.tvCountdown.setText("Enter rate and tap Generate Other Project QR");
                binding.layoutOtherProjectInputs.setVisibility(View.VISIBLE);
                updateWorkTypeButtonStyles("OTHER");
                binding.tvLockedRateInfo.setText("Other Project: Type hourly rate below to generate QR");
                binding.etQrCustomRate.requestFocus();
            });
            binding.btnGenerateCustomQr.setOnClickListener(v -> {
                String rateStr = binding.etQrCustomRate.getText() != null
                        ? binding.etQrCustomRate.getText().toString().trim() : "";
                if (rateStr.isEmpty()) {
                    binding.etQrCustomRate.setError("Enter hourly rate in ₹");
                    binding.etQrCustomRate.requestFocus();
                    return;
                }
                try {
                    double rate = Double.parseDouble(rateStr);
                    if (rate <= 0 || rate > 5000) {
                        binding.etQrCustomRate.setError("Enter rate between ₹1 and ₹5000/hr");
                        binding.etQrCustomRate.requestFocus();
                        return;
                    }
                    selectedWorkType = WorkType.OUTSIDE_SAMITI_CUSTOM;
                    selectedWorkLabel = "Other Project";
                    selectedHourlyRate = rate;
                    selectedProjectName = binding.etQrCustomProjectName.getText() != null
                            ? binding.etQrCustomProjectName.getText().toString().trim() : "";
                    awaitingCustomGenerate = false;
                    updateLockedRateLabel();
                    generateNewSession();
                } catch (NumberFormatException ex) {
                    binding.etQrCustomRate.setError("Enter a valid numeric rate");
                    binding.etQrCustomRate.requestFocus();
                }
            });
            updateLockedRateLabel();
        } else {
            binding.cardWorkTypeSelector.setVisibility(View.GONE);
        }

        binding.btnForceRefresh.setOnClickListener(v -> {
            if (currentAction == QRSessionAction.ENTRY && awaitingCustomGenerate) {
                Toast.makeText(this, "Enter hourly rate and tap Generate Other Project QR.", Toast.LENGTH_SHORT).show();
                return;
            }
            generateNewSession();
        });

        binding.btnRevokeSession.setOnClickListener(v -> confirmRevocation());
    }

    private void updateWorkTypeButtonStyles(String activeKey) {
        int cobalt = ContextCompat.getColor(this, R.color.brand_navy);
        int white = ContextCompat.getColor(this, R.color.white);
        int surface = ContextCompat.getColor(this, R.color.surface_card);
        int textPrimary = ContextCompat.getColor(this, R.color.text_primary);
        int outline = ContextCompat.getColor(this, R.color.outline_subtle);

        applyChipButtonStyle(binding.btnQrNonProject, "NON_PROJECT".equals(activeKey), cobalt, white, surface, textPrimary, outline);
        applyChipButtonStyle(binding.btnQrSamitiProject, "SAMITI".equals(activeKey), cobalt, white, surface, textPrimary, outline);
        applyChipButtonStyle(binding.btnQrOtherProject, "OTHER".equals(activeKey), cobalt, white, surface, textPrimary, outline);
    }

    private void applyChipButtonStyle(com.google.android.material.button.MaterialButton btn, boolean active,
                                      int cobalt, int white, int surface, int textPrimary, int outline) {
        if (active) {
            btn.setBackgroundColor(cobalt);
            btn.setTextColor(white);
            btn.setStrokeWidth(0);
        } else {
            btn.setBackgroundColor(surface);
            btn.setTextColor(textPrimary);
            btn.setStrokeColor(android.content.res.ColorStateList.valueOf(outline));
            btn.setStrokeWidth(2);
        }
    }

    private void updateLockedRateLabel() {
        String label = String.format(java.util.Locale.ENGLISH,
                "Locked Rate: %s (₹%.0f/hr)%s",
                selectedWorkLabel,
                selectedHourlyRate,
                selectedProjectName != null && !selectedProjectName.isEmpty() ? " • " + selectedProjectName : "");
        binding.tvLockedRateInfo.setText(label);
    }

    private void generateNewSession() {
        if (currentAction == QRSessionAction.ENTRY && awaitingCustomGenerate) {
            return;
        }
        cancelExistingTimer();
        detachListener();
        if (currentSessionId != null) {
            repository.markSessionExpiredIfActive(currentSessionId);
        }

        binding.layoutQRLoading.setVisibility(View.VISIBLE);
        com.google.firebase.auth.FirebaseUser currentUser =
                com.google.firebase.auth.FirebaseAuth.getInstance().getCurrentUser();
        String adminUid = currentUser != null ? currentUser.getUid() : preferenceManager.getUid();

        repository.createDynamicQRSession(
                currentAction,
                adminUid != null ? adminUid : "ADMIN",
                600,
                selectedWorkType,
                selectedHourlyRate,
                selectedProjectName,
                selectedWorkLabel,
                new QRSessionRepository.SessionCallback<QRSessionRepository.QRSessionPayload>() {
                    @Override
                    public void onSuccess(QRSessionRepository.QRSessionPayload payload) {
                        binding.layoutQRLoading.setVisibility(View.GONE);
                        currentSessionId = payload.getSessionId();
                        binding.ivQRCode.setImageBitmap(payload.getQrBitmap());
                        binding.tvLiveScanCount.setText("0 Interns Scanned This Session");

                        startCountdownTimer(Constants.QR_SESSION_VALIDITY_SECONDS);
                        attachLiveListener(currentSessionId);
                    }

                    @Override
                    public void onError(String errorMessage) {
                        binding.layoutQRLoading.setVisibility(View.GONE);
                        Toast.makeText(DynamicQRHostActivity.this, "Failed to create session: " + errorMessage, Toast.LENGTH_LONG).show();
                    }
                });
    }

    private void attachLiveListener(String sessionId) {
        sessionListenerRegistration = repository.listenToSession(sessionId,
                new QRSessionRepository.SessionCallback<QRSession>() {
                    @Override
                    public void onSuccess(QRSession session) {
                        int count = session.getScannedUserIds().size();
                        binding.tvLiveScanCount.setText(count + (count == 1 ? " Intern Scanned" : " Interns Scanned This Session"));
                    }

                    @Override
                    public void onError(String errorMessage) {
                        // Silent live update failure
                    }
                });
    }

    private void startCountdownTimer(int durationSeconds) {
        binding.progressCountdown.setMax(durationSeconds);
        binding.progressCountdown.setProgress(durationSeconds);

        countDownTimer = new CountDownTimer(durationSeconds * 1000L, 1000L) {
            @Override
            public void onTick(long millisUntilFinished) {
                int secondsRemaining = (int) (millisUntilFinished / 1000L);
                binding.progressCountdown.setProgress(secondsRemaining);
                binding.tvCountdown.setText("Refreshing in " + secondsRemaining + "s");
            }

            @Override
            public void onFinish() {
                binding.tvCountdown.setText("Rotating session...");
                generateNewSession();
            }
        }.start();
    }

    private void confirmRevocation() {
        if (currentSessionId == null) return;

        new AlertDialog.Builder(this)
                .setTitle("Revoke QR Session")
                .setMessage("Are you sure you want to revoke this active attendance session? Any scans after revocation will be rejected.")
                .setPositiveButton("Revoke", (dialog, which) -> {
                    cancelExistingTimer();
                    detachListener();
                    String adminUid = preferenceManager.getUid();
                    repository.revokeSession(currentSessionId, adminUid != null ? adminUid : "ADMIN",
                            new QRSessionRepository.SessionCallback<Void>() {
                                @Override
                                public void onSuccess(Void data) {
                                    Toast.makeText(DynamicQRHostActivity.this, "QR Session Revoked.", Toast.LENGTH_SHORT).show();
                                    binding.tvCountdown.setText("Session Revoked");
                                }

                                @Override
                                public void onError(String errorMessage) {
                                    Toast.makeText(DynamicQRHostActivity.this, errorMessage, Toast.LENGTH_SHORT).show();
                                }
                            });
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void cancelExistingTimer() {
        if (countDownTimer != null) {
            countDownTimer.cancel();
            countDownTimer = null;
        }
    }

    private void detachListener() {
        if (sessionListenerRegistration != null) {
            sessionListenerRegistration.remove();
            sessionListenerRegistration = null;
        }
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        cancelExistingTimer();
        detachListener();
    }
}
