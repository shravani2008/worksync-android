package com.example.worksync.ui.admin.payroll;

import android.content.res.ColorStateList;
import android.graphics.Color;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import androidx.annotation.NonNull;
import androidx.recyclerview.widget.DiffUtil;
import androidx.recyclerview.widget.ListAdapter;
import androidx.recyclerview.widget.RecyclerView;
import com.example.worksync.data.model.PayrollRecord;
import com.example.worksync.data.model.PayrollStatus;
import com.example.worksync.databinding.ItemAdminPayrollBinding;
import java.util.Locale;
import java.util.Objects;

public class AdminPayrollAdapter extends ListAdapter<PayrollRecord, AdminPayrollAdapter.AdminPayrollViewHolder> {

    public interface OnPayrollActionListener {
        void onApprove(@NonNull PayrollRecord record);
        void onRecordPayment(@NonNull PayrollRecord record);
        void onAdjust(@NonNull PayrollRecord record);
        void onDownloadSlip(@NonNull PayrollRecord record);
    }

    private final OnPayrollActionListener listener;

    public AdminPayrollAdapter(OnPayrollActionListener listener) {
        super(DIFF_CALLBACK);
        this.listener = listener;
    }

    private static final DiffUtil.ItemCallback<PayrollRecord> DIFF_CALLBACK =
            new DiffUtil.ItemCallback<PayrollRecord>() {
                @Override
                public boolean areItemsTheSame(@NonNull PayrollRecord oldItem, @NonNull PayrollRecord newItem) {
                    return Objects.equals(oldItem.getPayrollId(), newItem.getPayrollId());
                }

                @Override
                public boolean areContentsTheSame(@NonNull PayrollRecord oldItem, @NonNull PayrollRecord newItem) {
                    return Objects.equals(oldItem.getPayrollStatus(), newItem.getPayrollStatus())
                            && Objects.equals(oldItem.getPaymentStatus(), newItem.getPaymentStatus())
                            && Double.compare(oldItem.getFinalPayableAmount(), newItem.getFinalPayableAmount()) == 0
                            && Double.compare(oldItem.getHourlyRate(), newItem.getHourlyRate()) == 0
                            && Objects.equals(oldItem.getRateBreakdown(), newItem.getRateBreakdown())
                            && Double.compare(oldItem.getAdjustments(), newItem.getAdjustments()) == 0;
                }
            };

    @NonNull
    @Override
    public AdminPayrollViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        ItemAdminPayrollBinding binding = ItemAdminPayrollBinding.inflate(
                LayoutInflater.from(parent.getContext()), parent, false);
        return new AdminPayrollViewHolder(binding);
    }

    @Override
    public void onBindViewHolder(@NonNull AdminPayrollViewHolder holder, int position) {
        holder.bind(getItem(position));
    }

    class AdminPayrollViewHolder extends RecyclerView.ViewHolder {
        private final ItemAdminPayrollBinding binding;

        AdminPayrollViewHolder(@NonNull ItemAdminPayrollBinding binding) {
            super(binding.getRoot());
            this.binding = binding;
        }

        void bind(@NonNull PayrollRecord record) {
            binding.tvAdminPayrollInternName.setText(String.format("%s (%s)",
                    record.getInternName() != null ? record.getInternName() : "Intern",
                    record.getInternId()));

            binding.tvAdminPayrollDepartment.setText(record.getDepartmentName() != null ? record.getDepartmentName() : "General");

            String rateSummary = String.format(Locale.ENGLISH,
                    "%.2f hrs • %d days • ₹%.2f/hr",
                    record.getTotalWorkingHours(),
                    record.getTotalAttendanceDays(),
                    record.getHourlyRate());
            if (record.getRateBreakdown() != null && !record.getRateBreakdown().trim().isEmpty()) {
                rateSummary += "\n" + record.getRateBreakdown().trim();
            }
            binding.tvAdminPayrollHours.setText(rateSummary);

            binding.tvAdminPayrollAmount.setText(String.format(Locale.ENGLISH, "₹ %.2f", record.getFinalPayableAmount()));

            PayrollStatus status = record.getStatus();
            binding.chipAdminPayrollStatus.setText(status.name().replace("_", " "));

            if (status == PayrollStatus.PAID) {
                binding.chipAdminPayrollStatus.setChipBackgroundColor(ColorStateList.valueOf(Color.parseColor("#DCFCE7")));
                binding.chipAdminPayrollStatus.setTextColor(Color.parseColor("#15803D"));

                binding.btnAdminPayrollApprove.setVisibility(View.GONE);
                binding.btnAdminPayrollPay.setVisibility(View.GONE);
                binding.btnAdminPayrollAdjust.setVisibility(View.GONE);
            } else if (status == PayrollStatus.APPROVED) {
                binding.chipAdminPayrollStatus.setChipBackgroundColor(ColorStateList.valueOf(Color.parseColor("#DBEAFE")));
                binding.chipAdminPayrollStatus.setTextColor(Color.parseColor("#1D4ED8"));

                binding.btnAdminPayrollApprove.setVisibility(View.GONE);
                binding.btnAdminPayrollPay.setVisibility(View.VISIBLE);
                binding.btnAdminPayrollAdjust.setVisibility(View.GONE);
            } else {
                binding.chipAdminPayrollStatus.setChipBackgroundColor(ColorStateList.valueOf(Color.parseColor("#FEF08A")));
                binding.chipAdminPayrollStatus.setTextColor(Color.parseColor("#A16207"));

                binding.btnAdminPayrollApprove.setVisibility(record.isHasRateAnomalies() ? View.GONE : View.VISIBLE);
                binding.btnAdminPayrollPay.setVisibility(View.GONE);
                binding.btnAdminPayrollAdjust.setVisibility(View.VISIBLE);
            }

            if (record.isHasRateAnomalies()) {
                binding.tvAdminPayrollAdjustments.setVisibility(View.VISIBLE);
                binding.tvAdminPayrollAdjustments.setText(String.format(Locale.ENGLISH,
                        "⚠ %d attendance record(s) missing hourly rate — resolve before approval.",
                        Math.max(1, record.getRateAnomalyCount())));
            } else if (record.getAdjustments() != 0.0) {
                binding.tvAdminPayrollAdjustments.setVisibility(View.VISIBLE);
                String prefix = record.getAdjustments() > 0 ? "+₹" : "-₹";
                binding.tvAdminPayrollAdjustments.setText(String.format(Locale.ENGLISH,
                        "Adjustment: %s%.2f (%s)",
                        prefix, Math.abs(record.getAdjustments()),
                        record.getAdjustmentReason() != null ? record.getAdjustmentReason() : "Custom adjustment"));
            } else {
                binding.tvAdminPayrollAdjustments.setVisibility(View.GONE);
            }

            if (record.getPaymentReference() != null && !record.getPaymentReference().isEmpty()) {
                binding.tvAdminPayrollPaymentRef.setVisibility(View.VISIBLE);
                binding.tvAdminPayrollPaymentRef.setText("Payment Ref: " + record.getPaymentReference());
            } else {
                binding.tvAdminPayrollPaymentRef.setVisibility(View.GONE);
            }

            binding.btnAdminPayrollApprove.setOnClickListener(v -> listener.onApprove(record));
            binding.btnAdminPayrollPay.setOnClickListener(v -> listener.onRecordPayment(record));
            binding.btnAdminPayrollAdjust.setOnClickListener(v -> listener.onAdjust(record));
            binding.btnAdminPayrollSlip.setOnClickListener(v -> listener.onDownloadSlip(record));
        }
    }
}
