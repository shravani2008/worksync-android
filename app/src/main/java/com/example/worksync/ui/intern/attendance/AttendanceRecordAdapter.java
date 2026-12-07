package com.example.worksync.ui.intern.attendance;

import android.content.res.ColorStateList;
import android.graphics.Color;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import androidx.annotation.NonNull;
import androidx.recyclerview.widget.DiffUtil;
import androidx.recyclerview.widget.ListAdapter;
import androidx.recyclerview.widget.RecyclerView;
import com.example.worksync.data.model.AttendanceRecord;
import com.example.worksync.data.model.AttendanceStatus;
import com.example.worksync.databinding.ItemAttendanceRecordBinding;
import com.example.worksync.utils.DateTimeUtils;

public class AttendanceRecordAdapter extends ListAdapter<AttendanceRecord, AttendanceRecordAdapter.AttendanceViewHolder> {

    public interface OnRecordClickListener {
        void onRecordClick(AttendanceRecord record);
    }

    private final OnRecordClickListener listener;
    private final boolean showInternIdentity;

    public AttendanceRecordAdapter(OnRecordClickListener listener) {
        this(listener, false);
    }

    public AttendanceRecordAdapter(OnRecordClickListener listener, boolean showInternIdentity) {
        super(DIFF_CALLBACK);
        this.listener = listener;
        this.showInternIdentity = showInternIdentity;
    }

    private static final DiffUtil.ItemCallback<AttendanceRecord> DIFF_CALLBACK = new DiffUtil.ItemCallback<AttendanceRecord>() {
        @Override
        public boolean areItemsTheSame(@NonNull AttendanceRecord oldItem, @NonNull AttendanceRecord newItem) {
            return oldItem.getAttendanceId() != null && oldItem.getAttendanceId().equals(newItem.getAttendanceId());
        }

        @Override
        public boolean areContentsTheSame(@NonNull AttendanceRecord oldItem, @NonNull AttendanceRecord newItem) {
            return java.util.Objects.equals(oldItem.getStatus(), newItem.getStatus()) &&
                   oldItem.getTotalMinutes() == newItem.getTotalMinutes() &&
                   Double.compare(oldItem.getApplicableHourlyRate(), newItem.getApplicableHourlyRate()) == 0 &&
                   java.util.Objects.equals(oldItem.getWorkType(), newItem.getWorkType()) &&
                   java.util.Objects.equals(oldItem.getProjectName(), newItem.getProjectName()) &&
                   oldItem.isCorrected() == newItem.isCorrected();
        }
    };

    @NonNull
    @Override
    public AttendanceViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        ItemAttendanceRecordBinding binding = ItemAttendanceRecordBinding.inflate(
                LayoutInflater.from(parent.getContext()), parent, false);
        return new AttendanceViewHolder(binding);
    }

    @Override
    public void onBindViewHolder(@NonNull AttendanceViewHolder holder, int position) {
        holder.bind(getItem(position));
    }

    class AttendanceViewHolder extends RecyclerView.ViewHolder {
        private final ItemAttendanceRecordBinding binding;

        AttendanceViewHolder(ItemAttendanceRecordBinding binding) {
            super(binding.getRoot());
            this.binding = binding;
        }

        void bind(AttendanceRecord record) {
            if (showInternIdentity) {
                binding.tvAttendanceItemIntern.setVisibility(View.VISIBLE);
                String name = record.getInternName() != null && !record.getInternName().isEmpty()
                        ? record.getInternName() : "Student";
                String id = record.getInternId() != null ? record.getInternId() : "";
                binding.tvAttendanceItemIntern.setText(id.isEmpty() ? name : name + " (" + id + ")");
            } else {
                binding.tvAttendanceItemIntern.setVisibility(View.GONE);
            }
            binding.tvAttendanceItemDate.setText(record.getDate() != null ? record.getDate() : "N/A");
            binding.tvItemCheckIn.setText(DateTimeUtils.formatTime(record.getCheckInTime()));
            binding.tvItemCheckOut.setText(DateTimeUtils.formatTime(record.getCheckOutTime()));
            binding.tvItemDuration.setText(DateTimeUtils.formatDuration(record.getTotalMinutes()));
            binding.tvItemWorkType.setText(record.getFormattedWorkSummary());

            AttendanceStatus status = record.getAttendanceStatus();
            binding.chipAttendanceItemStatus.setText(status.name());

            if (status == AttendanceStatus.COMPLETED) {
                binding.chipAttendanceItemStatus.setChipBackgroundColor(ColorStateList.valueOf(Color.parseColor("#DCFCE7")));
                binding.chipAttendanceItemStatus.setTextColor(Color.parseColor("#15803D"));
            } else if (status == AttendanceStatus.CHECKED_IN) {
                binding.chipAttendanceItemStatus.setChipBackgroundColor(ColorStateList.valueOf(Color.parseColor("#DBEAFE")));
                binding.chipAttendanceItemStatus.setTextColor(Color.parseColor("#1D4ED8"));
            } else if (status == AttendanceStatus.INCOMPLETE) {
                binding.chipAttendanceItemStatus.setChipBackgroundColor(ColorStateList.valueOf(Color.parseColor("#FEE2E2")));
                binding.chipAttendanceItemStatus.setTextColor(Color.parseColor("#B91C1C"));
            } else {
                binding.chipAttendanceItemStatus.setChipBackgroundColor(ColorStateList.valueOf(Color.parseColor("#FEF08A")));
                binding.chipAttendanceItemStatus.setTextColor(Color.parseColor("#A16207"));
            }

            if (record.isCorrected() && record.getCorrectionReason() != null) {
                binding.tvItemCorrectionNotice.setVisibility(View.VISIBLE);
                binding.tvItemCorrectionNotice.setText("Admin Corrected: " + record.getCorrectionReason());
            } else {
                binding.tvItemCorrectionNotice.setVisibility(View.GONE);
            }

            binding.cardAttendanceItem.setOnClickListener(v -> {
                if (listener != null) {
                    listener.onRecordClick(record);
                }
            });
        }
    }
}
