package com.example.worksync.ui.admin.payroll;

import android.os.Bundle;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.Toast;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.lifecycle.ViewModelProvider;
import androidx.recyclerview.widget.LinearLayoutManager;
import com.example.worksync.R;
import com.example.worksync.data.model.PayrollRecord;
import com.example.worksync.data.model.PayrollStatus;
import com.example.worksync.databinding.ActivityPayrollManagementBinding;
import com.example.worksync.ui.payroll.PayrollViewModel;
import com.example.worksync.utils.DateTimeUtils;
import com.example.worksync.utils.PdfGenerator;
import com.example.worksync.utils.PreferenceManager;
import com.example.worksync.utils.WindowInsetsHelper;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class PayrollManagementActivity extends AppCompatActivity implements AdminPayrollAdapter.OnPayrollActionListener {

    private ActivityPayrollManagementBinding binding;
    private PayrollViewModel viewModel;
    private AdminPayrollAdapter adapter;
    private PreferenceManager preferenceManager;
    private YearMonth currentYm;
    private List<PayrollRecord> allPayrollRecords = new ArrayList<>();
    private String currentSearchQuery = "";
    private String currentStatusFilter = "ALL";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityPayrollManagementBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());
        WindowInsetsHelper.applySystemBarInsets(binding.getRoot(), binding.toolbarPayroll);

        viewModel = new ViewModelProvider(this).get(PayrollViewModel.class);
        preferenceManager = new PreferenceManager(this);
        currentYm = YearMonth.now(DateTimeUtils.DEFAULT_ZONE);

        setupToolbar();
        setupRecyclerView();
        setupSearchBar();
        setupMonthNavigation();
        observeViewModel();

        loadDataForCurrentMonth();
    }

    private void setupToolbar() {
        binding.toolbarPayroll.setNavigationOnClickListener(v -> finish());
    }

    private void setupRecyclerView() {
        adapter = new AdminPayrollAdapter(this);
        binding.rvAdminPayroll.setLayoutManager(new LinearLayoutManager(this));
        binding.rvAdminPayroll.setAdapter(adapter);
    }

    private void setupSearchBar() {
        binding.etSearchPayroll.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {}

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                currentSearchQuery = s != null ? s.toString().trim() : "";
                applyPayrollFilter();
            }

            @Override
            public void afterTextChanged(Editable s) {}
        });

        binding.chipGroupPayrollStatus.setOnCheckedStateChangeListener((group, checkedIds) -> {
            if (checkedIds.contains(R.id.chipPayrollPending)) {
                currentStatusFilter = "PENDING";
            } else if (checkedIds.contains(R.id.chipPayrollApproved)) {
                currentStatusFilter = "APPROVED";
            } else if (checkedIds.contains(R.id.chipPayrollPaid)) {
                currentStatusFilter = "PAID";
            } else {
                currentStatusFilter = "ALL";
            }
            applyPayrollFilter();
        });

        binding.btnResetPayrollFilters.setOnClickListener(v -> {
            currentSearchQuery = "";
            currentStatusFilter = "ALL";
            binding.etSearchPayroll.setText("");
            binding.chipPayrollAll.setChecked(true);
            YearMonth istNow = YearMonth.now(DateTimeUtils.DEFAULT_ZONE);
            if (!istNow.equals(currentYm)) {
                currentYm = istNow;
                updateMonthDisplay();
                loadDataForCurrentMonth();
            } else {
                applyPayrollFilter();
            }
        });
    }

    private void setupMonthNavigation() {
        updateMonthDisplay();

        binding.btnPrevMonth.setOnClickListener(v -> {
            currentYm = currentYm.minusMonths(1);
            updateMonthDisplay();
            loadDataForCurrentMonth();
        });

        binding.btnNextMonth.setOnClickListener(v -> {
            currentYm = currentYm.plusMonths(1);
            updateMonthDisplay();
            loadDataForCurrentMonth();
        });

        binding.btnGeneratePayrollBatch.setOnClickListener(v -> {
            if (!binding.btnGeneratePayrollBatch.isEnabled()) return;
            binding.btnGeneratePayrollBatch.setEnabled(false);
            String adminUid = preferenceManager.getUid();
            if (adminUid == null) adminUid = "ADMIN";
            viewModel.generateMonthlyPayrollBatch(currentYm.getYear(), currentYm.getMonthValue(), adminUid);
        });
    }

    private void updateMonthDisplay() {
        String monthName = DateTimeUtils.getMonthName(currentYm.getMonthValue());
        binding.tvSelectedMonthYear.setText(String.format(Locale.ENGLISH, "%s %d", monthName, currentYm.getYear()));
    }

    private void loadDataForCurrentMonth() {
        viewModel.loadMonthlyPayrollForAdmin(currentYm.getYear(), currentYm.getMonthValue());
    }

    private void observeViewModel() {
        viewModel.getAdminMonthlyPayrollState().observe(this, resource -> {
            if (resource == null) return;
            switch (resource.getStatus()) {
                case LOADING:
                    binding.progressBarPayroll.setVisibility(View.VISIBLE);
                    binding.tvAdminPayrollEmpty.setVisibility(View.GONE);
                    break;
                case SUCCESS:
                    binding.progressBarPayroll.setVisibility(View.GONE);
                    allPayrollRecords = resource.getData() != null
                            ? new ArrayList<>(resource.getData())
                            : new ArrayList<>();
                    updateSummaryBanner(allPayrollRecords);
                    applyPayrollFilter();
                    break;
                case EMPTY:
                    binding.progressBarPayroll.setVisibility(View.GONE);
                    allPayrollRecords = new ArrayList<>();
                    updateSummaryBanner(null);
                    applyPayrollFilter();
                    break;
                case ERROR:
                    binding.progressBarPayroll.setVisibility(View.GONE);
                    binding.tvAdminPayrollEmpty.setVisibility(View.VISIBLE);
                    binding.tvAdminPayrollEmpty.setText("Error loading payroll: " + resource.getMessage());
                    break;
            }
        });

        viewModel.getGenerateBatchState().observe(this, resource -> {
            if (resource == null) return;
            switch (resource.getStatus()) {
                case LOADING:
                    binding.progressBarPayroll.setVisibility(View.VISIBLE);
                    binding.btnGeneratePayrollBatch.setEnabled(false);
                    break;
                case SUCCESS:
                    binding.progressBarPayroll.setVisibility(View.GONE);
                    binding.btnGeneratePayrollBatch.setEnabled(true);
                    int count = resource.getData() != null ? resource.getData() : 0;
                    String msg = count > 0
                            ? "Calculated monthly stipend for " + count + " student(s)."
                            : "All active slips are already Approved/Paid, or no active students found.";
                    Toast.makeText(this, msg, Toast.LENGTH_SHORT).show();
                    break;
                case ERROR:
                    binding.progressBarPayroll.setVisibility(View.GONE);
                    binding.btnGeneratePayrollBatch.setEnabled(true);
                    Toast.makeText(this, "Calculation error: " + resource.getMessage(), Toast.LENGTH_LONG).show();
                    break;
            }
        });

        viewModel.getPayrollActionState().observe(this, resource -> {
            if (resource == null) return;
            switch (resource.getStatus()) {
                case LOADING:
                    binding.progressBarPayroll.setVisibility(View.VISIBLE);
                    break;
                case SUCCESS:
                    binding.progressBarPayroll.setVisibility(View.GONE);
                    Toast.makeText(this, "Payroll updated successfully.", Toast.LENGTH_SHORT).show();
                    viewModel.resetActionState();
                    break;
                case ERROR:
                    binding.progressBarPayroll.setVisibility(View.GONE);
                    Toast.makeText(this, "Action error: " + resource.getMessage(), Toast.LENGTH_LONG).show();
                    viewModel.resetActionState();
                    break;
            }
        });
    }

    private void applyPayrollFilter() {
        if (allPayrollRecords == null || allPayrollRecords.isEmpty()) {
            adapter.submitList(null);
            updateSummaryBanner(null);
            binding.rvAdminPayroll.setVisibility(View.GONE);
            binding.tvAdminPayrollEmpty.setText(
                    "No stipend slips calculated for this month yet.\nTap 'Calculate Monthly Stipend' above.");
            binding.tvAdminPayrollEmpty.setVisibility(View.VISIBLE);
            return;
        }
        String q = currentSearchQuery != null ? currentSearchQuery.toLowerCase(Locale.ENGLISH) : "";
        List<PayrollRecord> filtered = new ArrayList<>();
        for (PayrollRecord r : allPayrollRecords) {
            PayrollStatus st = r.getStatus();
            if ("PENDING".equals(currentStatusFilter)
                    && st != PayrollStatus.PENDING_APPROVAL
                    && st != PayrollStatus.PENDING_ADMIN_REVIEW
                    && st != PayrollStatus.DRAFT
                    && st != PayrollStatus.ADJUSTED) {
                continue;
            } else if ("APPROVED".equals(currentStatusFilter) && st != PayrollStatus.APPROVED) {
                continue;
            } else if ("PAID".equals(currentStatusFilter) && st != PayrollStatus.PAID) {
                continue;
            }
            if (q.isEmpty()
                    || (r.getInternName() != null && r.getInternName().toLowerCase(Locale.ENGLISH).contains(q))
                    || (r.getInternId() != null && r.getInternId().toLowerCase(Locale.ENGLISH).contains(q))
                    || (r.getDepartmentName() != null && r.getDepartmentName().toLowerCase(Locale.ENGLISH).contains(q))
                    || (r.getPayrollStatus() != null && r.getPayrollStatus().toLowerCase(Locale.ENGLISH).contains(q))) {
                filtered.add(r);
            }
        }
        updateSummaryBanner(filtered);
        if (filtered.isEmpty()) {
            adapter.submitList(null);
            binding.rvAdminPayroll.setVisibility(View.GONE);
            binding.tvAdminPayrollEmpty.setText("No matching interns found for the selected filters.");
            binding.tvAdminPayrollEmpty.setVisibility(View.VISIBLE);
        } else {
            binding.tvAdminPayrollEmpty.setVisibility(View.GONE);
            binding.rvAdminPayroll.setVisibility(View.VISIBLE);
            adapter.submitList(filtered);
        }
    }

    private void updateSummaryBanner(List<PayrollRecord> records) {
        if (records == null || records.isEmpty()) {
            binding.tvSummaryInternCount.setText("0");
            binding.tvSummaryTotalHours.setText("0.0h");
            binding.tvSummaryTotalPayable.setText("₹ 0.00");
            return;
        }

        double totalHours = 0.0;
        double totalPayable = 0.0;
        for (PayrollRecord r : records) {
            totalHours += r.getTotalWorkingHours();
            totalPayable += r.getFinalPayableAmount();
        }

        binding.tvSummaryInternCount.setText(String.valueOf(records.size()));
        binding.tvSummaryTotalHours.setText(String.format(Locale.ENGLISH, "%.1fh", totalHours));
        binding.tvSummaryTotalPayable.setText(String.format(Locale.ENGLISH, "₹ %.2f", totalPayable));
    }

    private boolean isActionInProgress() {
        com.example.worksync.data.model.Resource<Void> state = viewModel.getPayrollActionState().getValue();
        return state != null && state.isLoading();
    }

    @Override
    public void onApprove(@NonNull PayrollRecord record) {
        if (isActionInProgress()) return;
        new MaterialAlertDialogBuilder(this)
                .setTitle("Approve Payroll Statement")
                .setMessage(String.format(Locale.ENGLISH,
                        "Approve statement for %s (%s) with net payable ₹ %.2f?",
                        record.getInternName(), record.getInternId(), record.getFinalPayableAmount()))
                .setPositiveButton("Approve", (dialog, which) -> {
                    String adminUid = preferenceManager.getUid();
                    if (adminUid == null) adminUid = "ADMIN";
                    viewModel.approvePayroll(record.getPayrollId(), adminUid, currentYm.getYear(), currentYm.getMonthValue());
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    @Override
    public void onRecordPayment(@NonNull PayrollRecord record) {
        if (isActionInProgress()) return;
        final EditText inputRef = new EditText(this);
        inputRef.setHint("Bank UTR / Transaction / Cheque Ref");
        inputRef.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS);

        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setPadding(60, 20, 60, 10);
        layout.addView(inputRef);

        androidx.appcompat.app.AlertDialog dialog = new MaterialAlertDialogBuilder(this)
                .setTitle("Record Payment Disbursement")
                .setMessage(String.format(Locale.ENGLISH,
                        "Mark ₹ %.2f as PAID to %s?",
                        record.getFinalPayableAmount(), record.getInternName()))
                .setView(layout)
                .setPositiveButton("Confirm Payment", null)
                .setNegativeButton("Cancel", null)
                .create();
        dialog.setOnShowListener(d -> dialog.getButton(androidx.appcompat.app.AlertDialog.BUTTON_POSITIVE)
                .setOnClickListener(v -> {
                    String ref = inputRef.getText() != null ? inputRef.getText().toString().trim() : "";
                    if (ref.isEmpty()) {
                        inputRef.setError("Payment reference is mandatory.");
                        inputRef.requestFocus();
                        return;
                    }
                    String adminUid = preferenceManager.getUid();
                    if (adminUid == null) adminUid = "ADMIN";
                    viewModel.recordPayment(record.getPayrollId(), ref, adminUid, currentYm.getYear(), currentYm.getMonthValue());
                    dialog.dismiss();
                }));
        dialog.show();
    }

    @Override
    public void onAdjust(@NonNull PayrollRecord record) {
        if (isActionInProgress()) return;
        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setPadding(60, 20, 60, 10);

        final EditText etAmount = new EditText(this);
        etAmount.setHint("Adjustment Amount (+500 or -200)");
        etAmount.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_SIGNED | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        layout.addView(etAmount);

        final EditText etReason = new EditText(this);
        etReason.setHint("Reason for adjustment (mandatory)");
        etReason.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        layout.addView(etReason);

        androidx.appcompat.app.AlertDialog dialog = new MaterialAlertDialogBuilder(this)
                .setTitle("Apply Stipend Bonus / Cut")
                .setMessage("Add positive bonus or negative deduction for " + record.getInternName())
                .setView(layout)
                .setPositiveButton("Apply", null)
                .setNegativeButton("Cancel", null)
                .create();
        dialog.setOnShowListener(d -> dialog.getButton(androidx.appcompat.app.AlertDialog.BUTTON_POSITIVE)
                .setOnClickListener(v -> {
                    String amountStr = etAmount.getText() != null ? etAmount.getText().toString().trim() : "";
                    String reason = etReason.getText() != null ? etReason.getText().toString().trim() : "";

                    if (amountStr.isEmpty()) {
                        etAmount.setError("Enter amount (+bonus or -cut)");
                        etAmount.requestFocus();
                        return;
                    }
                    if (reason.isEmpty()) {
                        etReason.setError("Reason is mandatory");
                        etReason.requestFocus();
                        return;
                    }

                    try {
                        double adjustment = Double.parseDouble(amountStr);
                        if (adjustment == 0.0) {
                            etAmount.setError("Amount cannot be zero");
                            etAmount.requestFocus();
                            return;
                        }
                        String adminUid = preferenceManager.getUid();
                        if (adminUid == null) adminUid = "ADMIN";
                        viewModel.applyAdjustment(record.getPayrollId(), adjustment, reason, adminUid, currentYm.getYear(), currentYm.getMonthValue());
                        dialog.dismiss();
                    } catch (NumberFormatException e) {
                        etAmount.setError("Invalid number format");
                        etAmount.requestFocus();
                    }
                }));
        dialog.show();
    }

    @Override
    public void onDownloadSlip(@NonNull PayrollRecord record) {
        if (record.getInternId() == null || record.getYear() <= 0 || record.getMonth() <= 0) {
            PdfGenerator.generateAndOpenPayslip(this, record);
            return;
        }
        new com.example.worksync.data.repository.AttendanceRepository()
                .getInternAttendanceForMonth(record.getInternId(), record.getYear(), record.getMonth(),
                        new com.example.worksync.data.repository.AttendanceRepository.AttendanceCallback<List<com.example.worksync.data.model.AttendanceRecord>>() {
                            @Override
                            public void onSuccess(List<com.example.worksync.data.model.AttendanceRecord> records) {
                                PdfGenerator.generateAndOpenPayslip(PayrollManagementActivity.this, record, records);
                            }

                            @Override
                            public void onError(String errorMessage) {
                                PdfGenerator.generateAndOpenPayslip(PayrollManagementActivity.this, record);
                            }
                        });
    }
}
