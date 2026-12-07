package com.example.worksync.ui.admin.interns;

import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.os.Bundle;
import android.view.View;
import android.widget.EditText;
import android.widget.Toast;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.lifecycle.ViewModelProvider;
import com.example.worksync.data.model.Intern;
import com.example.worksync.data.model.InternStatus;
import com.example.worksync.databinding.ActivityInternDetailBinding;
import com.example.worksync.utils.Constants;
import com.example.worksync.utils.DateTimeUtils;
import com.example.worksync.utils.PreferenceManager;

public class InternDetailActivity extends AppCompatActivity {

    private ActivityInternDetailBinding binding;
    private InternManagementViewModel viewModel;
    private PreferenceManager preferenceManager;
    private Intern currentIntern;
    private String currentInternId;
    private InternStatus pendingStatusTarget;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityInternDetailBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        viewModel = new ViewModelProvider(this).get(InternManagementViewModel.class);
        preferenceManager = new PreferenceManager(this);

        binding.toolbarInternDetail.setNavigationOnClickListener(v -> finish());

        currentInternId = getIntent().getStringExtra(Constants.EXTRA_INTERN_ID);
        if (currentInternId == null) {
            Toast.makeText(this, "Intern ID not provided.", Toast.LENGTH_SHORT).show();
            finish();
            return;
        }

        observeViewModel();
        loadInternDetails(currentInternId);
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (currentInternId != null) {
            loadInternDetails(currentInternId);
        }
    }

    private void loadInternDetails(String internId) {
        // Fetch fresh intern from repository via ViewModel / Repository
        new com.example.worksync.data.repository.InternRepository().getInternById(internId,
                new com.example.worksync.data.repository.InternRepository.RepositoryCallback<Intern>() {
                    @Override
                    public void onSuccess(Intern intern) {
                        currentIntern = intern;
                        populateUI(intern);
                    }

                    @Override
                    public void onError(String errorMessage) {
                        Toast.makeText(InternDetailActivity.this, errorMessage, Toast.LENGTH_SHORT).show();
                        finish();
                    }
                });
    }

    private void populateUI(Intern intern) {
        binding.tvDetailFullName.setText(intern.getFullName());
        binding.tvDetailEnrollmentId.setText(intern.getInternId());
        binding.tvDetailDepartment.setText("Department: " + intern.getDepartmentName());
        binding.tvDetailEmail.setText(intern.getEmail());
        String secEmail = intern.getSecondaryEmail() != null ? intern.getSecondaryEmail().trim() : "";
        if (!secEmail.isEmpty()) {
            binding.llDetailSecondaryEmail.setVisibility(View.VISIBLE);
            binding.tvDetailSecondaryEmail.setText(secEmail);
        } else {
            binding.llDetailSecondaryEmail.setVisibility(View.GONE);
        }
        binding.tvDetailMobile.setText(intern.getMobileNumber());
        binding.tvDetailHourlyRate.setText("₹" + intern.getHourlyRate() + " / hour");

        String startDateStr = DateTimeUtils.formatDate(intern.getStartDate());
        String endDateStr = DateTimeUtils.formatDate(intern.getEndDate());
        binding.tvDetailDates.setText(startDateStr + " - " + endDateStr + " (" + intern.getDurationMonths() + " Months)");

        updateStatusBadge(intern.getInternStatus());

        binding.btnEditIntern.setOnClickListener(v -> {
            Intent intent = new Intent(this, AddInternActivity.class);
            intent.putExtra(Constants.EXTRA_INTERN_ID, intern.getInternId());
            startActivity(intent);
        });
        binding.btnToggleStatus.setOnClickListener(v -> confirmStatusChange());
        binding.btnMarkCompleted.setOnClickListener(v -> confirmMarkCompleted());
        binding.btnDeleteIntern.setOnClickListener(v -> confirmDeleteIntern());
        binding.btnEditHourlyRate.setOnClickListener(v -> showEditHourlyRateDialog());
    }

    private void showEditHourlyRateDialog() {
        if (currentIntern == null) return;

        android.widget.LinearLayout layout = new android.widget.LinearLayout(this);
        layout.setOrientation(android.widget.LinearLayout.VERTICAL);
        layout.setPadding(48, 24, 48, 24);

        final EditText etNewRate = new EditText(this);
        etNewRate.setHint("New Hourly Rate (e.g. 70.0)");
        etNewRate.setInputType(android.text.InputType.TYPE_CLASS_NUMBER | android.text.InputType.TYPE_NUMBER_FLAG_DECIMAL);
        etNewRate.setText(String.valueOf(currentIntern.getHourlyRate()));
        layout.addView(etNewRate);

        final EditText etRateReason = new EditText(this);
        etRateReason.setHint("Mandatory Reason for rate change");
        layout.addView(etRateReason);

        new AlertDialog.Builder(this)
                .setTitle("Change Hourly Rate")
                .setMessage("Enter new hourly rate for " + currentIntern.getFullName() + ". Historical attendance will retain its original rate.")
                .setView(layout)
                .setPositiveButton("Update", (dialog, which) -> {
                    String rateStr = etNewRate.getText().toString().trim();
                    String reason = etRateReason.getText().toString().trim();
                    if (rateStr.isEmpty() || reason.isEmpty()) {
                        Toast.makeText(this, "Both new rate and reason are mandatory.", Toast.LENGTH_SHORT).show();
                        return;
                    }
                    try {
                        double newRate = Double.parseDouble(rateStr);
                        String adminUid = preferenceManager.getUid();
                        viewModel.updateHourlyRate(currentIntern.getInternId(), newRate, adminUid != null ? adminUid : "ADMIN", reason);
                    } catch (NumberFormatException e) {
                        Toast.makeText(this, "Invalid rate format.", Toast.LENGTH_SHORT).show();
                    }
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void updateStatusBadge(InternStatus status) {
        binding.chipDetailStatus.setText(status.name());
        if (status == InternStatus.ACTIVE) {
            binding.chipDetailStatus.setChipBackgroundColor(ColorStateList.valueOf(Color.parseColor("#DCFCE7")));
            binding.chipDetailStatus.setTextColor(Color.parseColor("#15803D"));
            binding.btnToggleStatus.setText("Deactivate Intern");
            binding.btnMarkCompleted.setVisibility(View.VISIBLE);
            binding.btnDeleteIntern.setVisibility(View.GONE);
        } else if (status == InternStatus.COMPLETED) {
            binding.chipDetailStatus.setChipBackgroundColor(ColorStateList.valueOf(Color.parseColor("#DBEAFE")));
            binding.chipDetailStatus.setTextColor(Color.parseColor("#1D4ED8"));
            binding.btnToggleStatus.setText("Reactivate Intern");
            binding.btnMarkCompleted.setVisibility(View.GONE);
            binding.btnDeleteIntern.setVisibility(View.VISIBLE);
        } else {
            binding.chipDetailStatus.setChipBackgroundColor(ColorStateList.valueOf(Color.parseColor("#FEE2E2")));
            binding.chipDetailStatus.setTextColor(Color.parseColor("#B91C1C"));
            binding.btnToggleStatus.setText("Activate Intern");
            binding.btnMarkCompleted.setVisibility(View.VISIBLE);
            binding.btnDeleteIntern.setVisibility(View.GONE);
        }
    }

    private void confirmStatusChange() {
        if (currentIntern == null) return;

        InternStatus targetStatus = (currentIntern.getInternStatus() == InternStatus.ACTIVE)
                ? InternStatus.INACTIVE
                : InternStatus.ACTIVE;

        final EditText etReason = new EditText(this);
        etReason.setHint("Reason for status change");

        new AlertDialog.Builder(this)
                .setTitle((targetStatus == InternStatus.ACTIVE ? "Activate" : "Deactivate") + " Intern")
                .setMessage("Are you sure you want to change " + currentIntern.getFullName() + "'s account status to " + targetStatus.name() + "?")
                .setView(etReason)
                .setPositiveButton("Confirm", (dialog, which) -> {
                    String reason = etReason.getText().toString().trim();
                    String adminUid = preferenceManager.getUid();
                    pendingStatusTarget = targetStatus;
                    viewModel.updateInternStatus(currentIntern.getInternId(), targetStatus, adminUid != null ? adminUid : "ADMIN", reason);
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void confirmMarkCompleted() {
        if (currentIntern == null) return;

        new AlertDialog.Builder(this)
                .setTitle("Mark Internship Completed")
                .setMessage("Mark " + currentIntern.getFullName() + "'s internship as COMPLETED? After completion, you can delete their profile from Team Directory to permanently deny app access.")
                .setPositiveButton("Mark Completed", (dialog, which) -> {
                    String adminUid = preferenceManager.getUid();
                    pendingStatusTarget = InternStatus.COMPLETED;
                    viewModel.updateInternStatus(currentIntern.getInternId(), InternStatus.COMPLETED,
                            adminUid != null ? adminUid : "ADMIN", "Internship period completed");
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void confirmDeleteIntern() {
        if (currentIntern == null) return;

        new AlertDialog.Builder(this)
                .setTitle("Delete Student & Deny Access")
                .setMessage("Remove " + currentIntern.getFullName() + " (" + currentIntern.getInternId() + ") from Team Directory?\n\n"
                        + "• They will be removed from the active Team Directory.\n"
                        + "• Their WorkSync app access will be permanently denied immediately.\n"
                        + "• Past attendance and payroll audit records remain safely preserved.")
                .setPositiveButton("Delete & Deny Access", (dialog, which) -> {
                    binding.btnDeleteIntern.setEnabled(false);
                    String adminUid = preferenceManager.getUid();
                    viewModel.deleteIntern(currentIntern.getInternId(), adminUid != null ? adminUid : "ADMIN");
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void observeViewModel() {
        viewModel.getStatusChangeState().observe(this, resource -> {
            if (resource == null) return;
            if (resource.isSuccess()) {
                Toast.makeText(this, "Intern status updated successfully.", Toast.LENGTH_SHORT).show();
                if (currentIntern != null) {
                    InternStatus newStatus = pendingStatusTarget != null
                            ? pendingStatusTarget
                            : ((currentIntern.getInternStatus() == InternStatus.ACTIVE) ? InternStatus.INACTIVE : InternStatus.ACTIVE);
                    pendingStatusTarget = null;
                    currentIntern.setStatus(newStatus.name());
                    updateStatusBadge(newStatus);
                }
            } else if (resource.isError()) {
                pendingStatusTarget = null;
                Toast.makeText(this, "Failed to update status: " + resource.getMessage(), Toast.LENGTH_LONG).show();
            }
        });

        viewModel.getDeleteInternState().observe(this, resource -> {
            if (resource == null) return;
            if (resource.isLoading()) {
                binding.btnDeleteIntern.setEnabled(false);
                binding.btnDeleteIntern.setText("Deleting...");
            } else if (resource.isSuccess()) {
                Toast.makeText(this, "Student removed from Team Directory and app access denied.", Toast.LENGTH_LONG).show();
                finish();
            } else if (resource.isError()) {
                binding.btnDeleteIntern.setEnabled(true);
                binding.btnDeleteIntern.setText("Delete Student from Team Directory");
                Toast.makeText(this, "Failed to delete student: " + resource.getMessage(), Toast.LENGTH_LONG).show();
            }
        });

        viewModel.getRateChangeState().observe(this, resource -> {
            if (resource == null) return;
            if (resource.isSuccess()) {
                Toast.makeText(this, "Hourly rate updated successfully.", Toast.LENGTH_SHORT).show();
                if (currentIntern != null) {
                    loadInternDetails(currentIntern.getInternId());
                }
            } else if (resource.isError()) {
                Toast.makeText(this, "Failed to update hourly rate: " + resource.getMessage(), Toast.LENGTH_LONG).show();
            }
        });
    }
}
