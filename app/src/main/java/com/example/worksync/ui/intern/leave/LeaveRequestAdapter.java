package com.example.worksync.ui.intern.leave;

import android.content.res.ColorStateList;
import android.graphics.Color;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import androidx.annotation.NonNull;
import androidx.recyclerview.widget.DiffUtil;
import androidx.recyclerview.widget.ListAdapter;
import androidx.recyclerview.widget.RecyclerView;
import com.example.worksync.data.model.LeaveRequest;
import com.example.worksync.data.model.LeaveStatus;
import com.example.worksync.data.model.LeaveType;
import com.example.worksync.databinding.ItemLeaveRequestBinding;
import com.example.worksync.utils.DateTimeUtils;

public class LeaveRequestAdapter extends ListAdapter<LeaveRequest, LeaveRequestAdapter.LeaveViewHolder> {

    public interface OnCancelClickListener {
        void onCancelClick(LeaveRequest request);
    }

    private final OnCancelClickListener cancelListener;

    public LeaveRequestAdapter(OnCancelClickListener cancelListener) {
        super(DIFF_CALLBACK);
        this.cancelListener = cancelListener;
    }

    private static final DiffUtil.ItemCallback<LeaveRequest> DIFF_CALLBACK = new DiffUtil.ItemCallback<LeaveRequest>() {
        @Override
        public boolean areItemsTheSame(@NonNull LeaveRequest oldItem, @NonNull LeaveRequest newItem) {
            return java.util.Objects.equals(oldItem.getRequestId(), newItem.getRequestId());
        }

        @Override
        public boolean areContentsTheSame(@NonNull LeaveRequest oldItem, @NonNull LeaveRequest newItem) {
            return java.util.Objects.equals(oldItem.getStatus(), newItem.getStatus()) &&
                   oldItem.getTotalDays() == newItem.getTotalDays() &&
                   java.util.Objects.equals(oldItem.getLeaveType(), newItem.getLeaveType()) &&
                   java.util.Objects.equals(oldItem.getAdminRemarks(), newItem.getAdminRemarks());
        }
    };

    @NonNull
    @Override
    public LeaveViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        ItemLeaveRequestBinding binding = ItemLeaveRequestBinding.inflate(
                LayoutInflater.from(parent.getContext()), parent, false);
        return new LeaveViewHolder(binding);
    }

    @Override
    public void onBindViewHolder(@NonNull LeaveViewHolder holder, int position) {
        holder.bind(getItem(position));
    }

    class LeaveViewHolder extends RecyclerView.ViewHolder {
        private final ItemLeaveRequestBinding binding;

        LeaveViewHolder(ItemLeaveRequestBinding binding) {
            super(binding.getRoot());
            this.binding = binding;
        }

        void bind(LeaveRequest request) {
            binding.chipItemLeaveType.setText(request.getLeaveType() + " LEAVE");

            String startStr = DateTimeUtils.formatDate(request.getStartDate());
            String endStr = DateTimeUtils.formatDate(request.getEndDate());
            int days = request.getTotalDays();
            binding.tvItemLeaveDates.setText(startStr + " - " + endStr + " (" + days + (days == 1 ? " Day" : " Days") + ")");
            binding.tvItemLeaveReason.setText(request.getReason());

            LeaveStatus status = request.getLeaveStatus();
            binding.chipItemLeaveStatus.setText(status.name());

            if (status == LeaveStatus.APPROVED) {
                binding.chipItemLeaveStatus.setChipBackgroundColor(ColorStateList.valueOf(Color.parseColor("#DCFCE7")));
                binding.chipItemLeaveStatus.setTextColor(Color.parseColor("#15803D"));
                binding.btnCancelLeave.setVisibility(View.GONE);
            } else if (status == LeaveStatus.PENDING) {
                binding.chipItemLeaveStatus.setChipBackgroundColor(ColorStateList.valueOf(Color.parseColor("#FEF08A")));
                binding.chipItemLeaveStatus.setTextColor(Color.parseColor("#B45309"));
                binding.btnCancelLeave.setVisibility(View.VISIBLE);
            } else if (status == LeaveStatus.REJECTED) {
                binding.chipItemLeaveStatus.setChipBackgroundColor(ColorStateList.valueOf(Color.parseColor("#FEE2E2")));
                binding.chipItemLeaveStatus.setTextColor(Color.parseColor("#B91C1C"));
                binding.btnCancelLeave.setVisibility(View.GONE);
            } else {
                binding.chipItemLeaveStatus.setChipBackgroundColor(ColorStateList.valueOf(Color.parseColor("#F3F4F6")));
                binding.chipItemLeaveStatus.setTextColor(Color.parseColor("#4B5563"));
                binding.btnCancelLeave.setVisibility(View.GONE);
            }

            String remarks = request.getAdminRemarks() != null ? request.getAdminRemarks().trim() : "";
            if (status == LeaveStatus.APPROVED) {
                binding.tvItemAdminRemarks.setVisibility(View.VISIBLE);
                binding.tvItemAdminRemarks.setBackgroundColor(Color.parseColor("#DCFCE7"));
                binding.tvItemAdminRemarks.setTextColor(Color.parseColor("#15803D"));
                binding.tvItemAdminRemarks.setText(remarks.isEmpty()
                        ? "✓ Accepted by Admin"
                        : "✓ Accepted by Admin: " + remarks);
            } else if (status == LeaveStatus.REJECTED) {
                binding.tvItemAdminRemarks.setVisibility(View.VISIBLE);
                binding.tvItemAdminRemarks.setBackgroundColor(Color.parseColor("#FEE2E2"));
                binding.tvItemAdminRemarks.setTextColor(Color.parseColor("#B91C1C"));
                binding.tvItemAdminRemarks.setText(remarks.isEmpty()
                        ? "✕ Declined by Admin"
                        : "✕ Declined by Admin: " + remarks);
            } else if (!remarks.isEmpty()) {
                binding.tvItemAdminRemarks.setVisibility(View.VISIBLE);
                binding.tvItemAdminRemarks.setBackgroundColor(Color.parseColor("#FEF3C7"));
                binding.tvItemAdminRemarks.setTextColor(Color.parseColor("#B45309"));
                binding.tvItemAdminRemarks.setText("Admin Note: " + remarks);
            } else {
                binding.tvItemAdminRemarks.setVisibility(View.GONE);
            }

            binding.btnCancelLeave.setOnClickListener(v -> {
                if (cancelListener != null) {
                    cancelListener.onCancelClick(request);
                }
            });
        }
    }
}
