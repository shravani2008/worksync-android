package com.example.worksync.ui.payroll;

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
import com.example.worksync.databinding.ItemPayrollRecordBinding;
import com.example.worksync.utils.DateTimeUtils;
import java.util.Locale;
import java.util.Objects;

public class PayrollRecordAdapter extends ListAdapter<PayrollRecord, PayrollRecordAdapter.PayrollViewHolder> {

    public interface OnPayrollClickListener {
        void onDownloadPayslip(@NonNull PayrollRecord record);
    }

    private final OnPayrollClickListener listener;

    public PayrollRecordAdapter(OnPayrollClickListener listener) {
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
                            && Double.compare(oldItem.getTotalWorkingHours(), newItem.getTotalWorkingHours()) == 0
                            && Objects.equals(oldItem.getRateBreakdown(), newItem.getRateBreakdown());
                }
            };

    @NonNull
    @Override
    public PayrollViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        ItemPayrollRecordBinding binding = ItemPayrollRecordBinding.inflate(
                LayoutInflater.from(parent.getContext()), parent, false);
        return new PayrollViewHolder(binding);
    }

    @Override
    public void onBindViewHolder(@NonNull PayrollViewHolder holder, int position) {
        holder.bind(getItem(position));
    }

    class PayrollViewHolder extends RecyclerView.ViewHolder {
        private final ItemPayrollRecordBinding binding;

        PayrollViewHolder(@NonNull ItemPayrollRecordBinding binding) {
            super(binding.getRoot());
            this.binding = binding;
        }

        void bind(@NonNull PayrollRecord record) {
            String monthName = DateTimeUtils.getMonthName(record.getMonth());
            binding.tvPayrollMonthYear.setText(String.format("%s %d", monthName, record.getYear()));

            binding.tvPayrollHoursAndDays.setText(String.format(Locale.ENGLISH,
                    "%.2f hrs • %d days worked",
                    record.getTotalWorkingHours(),
                    record.getTotalAttendanceDays()));

            String rateText = String.format(Locale.ENGLISH, "Rate: ₹%.2f/hr", record.getHourlyRate());
            if (record.getRateBreakdown() != null && !record.getRateBreakdown().trim().isEmpty()) {
                rateText += " (" + record.getRateBreakdown().trim() + ")";
            }
            binding.tvPayrollRate.setText(rateText);

            binding.tvPayrollAmount.setText(String.format(Locale.ENGLISH,
                    "₹ %.2f", record.getFinalPayableAmount()));

            PayrollStatus status = record.getStatus();
            binding.chipPayrollStatus.setText(status.name().replace("_", " "));

            if (status == PayrollStatus.PAID) {
                binding.chipPayrollStatus.setChipBackgroundColor(ColorStateList.valueOf(Color.parseColor("#DCFCE7")));
                binding.chipPayrollStatus.setTextColor(Color.parseColor("#15803D"));
            } else if (status == PayrollStatus.APPROVED) {
                binding.chipPayrollStatus.setChipBackgroundColor(ColorStateList.valueOf(Color.parseColor("#DBEAFE")));
                binding.chipPayrollStatus.setTextColor(Color.parseColor("#1D4ED8"));
            } else {
                binding.chipPayrollStatus.setChipBackgroundColor(ColorStateList.valueOf(Color.parseColor("#FEF08A")));
                binding.chipPayrollStatus.setTextColor(Color.parseColor("#A16207"));
            }

            if (record.getPaymentReference() != null && !record.getPaymentReference().isEmpty()) {
                binding.tvPayrollPaymentRef.setVisibility(View.VISIBLE);
                String payDate = record.getPaymentDate() != null
                        ? DateTimeUtils.formatDate(record.getPaymentDate())
                        : "N/A";
                binding.tvPayrollPaymentRef.setText(String.format("Ref: %s • Paid on %s", record.getPaymentReference(), payDate));
            } else {
                binding.tvPayrollPaymentRef.setVisibility(View.GONE);
            }

            binding.btnDownloadPayslip.setOnClickListener(v -> {
                if (listener != null) {
                    listener.onDownloadPayslip(record);
                }
            });
        }
    }
}
