package com.example.worksync.ui.admin.leaves;

import android.view.LayoutInflater;
import android.view.ViewGroup;
import androidx.annotation.NonNull;
import androidx.recyclerview.widget.DiffUtil;
import androidx.recyclerview.widget.ListAdapter;
import androidx.recyclerview.widget.RecyclerView;
import com.example.worksync.data.model.LeaveRequest;
import com.example.worksync.databinding.ItemAdminLeaveBinding;
import com.example.worksync.utils.DateTimeUtils;
import java.util.Objects;

public class AdminLeaveAdapter extends ListAdapter<LeaveRequest, AdminLeaveAdapter.AdminLeaveViewHolder> {

    public interface OnLeaveActionListener {
        void onApprove(@NonNull LeaveRequest request);
        void onReject(@NonNull LeaveRequest request);
    }

    private final OnLeaveActionListener actionListener;

    public AdminLeaveAdapter(@NonNull OnLeaveActionListener actionListener) {
        super(DIFF_CALLBACK);
        this.actionListener = actionListener;
    }

    private static final DiffUtil.ItemCallback<LeaveRequest> DIFF_CALLBACK =
            new DiffUtil.ItemCallback<LeaveRequest>() {
                @Override
                public boolean areItemsTheSame(@NonNull LeaveRequest oldItem, @NonNull LeaveRequest newItem) {
                    return Objects.equals(oldItem.getRequestId(), newItem.getRequestId());
                }

                @Override
                public boolean areContentsTheSame(@NonNull LeaveRequest oldItem, @NonNull LeaveRequest newItem) {
                    return Objects.equals(oldItem.getStatus(), newItem.getStatus())
                            && Objects.equals(oldItem.getStartDate(), newItem.getStartDate())
                            && Objects.equals(oldItem.getEndDate(), newItem.getEndDate())
                            && Objects.equals(oldItem.getReason(), newItem.getReason())
                            && Objects.equals(oldItem.getAdminRemarks(), newItem.getAdminRemarks());
                }
            };

    @NonNull
    @Override
    public AdminLeaveViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        ItemAdminLeaveBinding binding = ItemAdminLeaveBinding.inflate(
                LayoutInflater.from(parent.getContext()), parent, false);
        return new AdminLeaveViewHolder(binding);
    }

    @Override
    public void onBindViewHolder(@NonNull AdminLeaveViewHolder holder, int position) {
        holder.bind(getItem(position));
    }

    class AdminLeaveViewHolder extends RecyclerView.ViewHolder {
        private final ItemAdminLeaveBinding binding;

        AdminLeaveViewHolder(@NonNull ItemAdminLeaveBinding binding) {
            super(binding.getRoot());
            this.binding = binding;
        }

        void bind(@NonNull LeaveRequest request) {
            binding.tvAdminLeaveInternId.setText(request.getInternName() != null && !request.getInternName().isEmpty()
                    ? request.getInternName() + " (" + request.getInternId() + ")"
                    : request.getInternId());

            if (request.getLeaveType() != null) {
                binding.chipAdminLeaveType.setText(request.getLeaveType().replace("_", " "));
            }

            String startStr = request.getStartDate() != null ? DateTimeUtils.formatDate(request.getStartDate()) : "";
            String endStr = request.getEndDate() != null ? DateTimeUtils.formatDate(request.getEndDate()) : "";
            String dateSummary = String.format("%s - %s (%d %s)",
                    startStr,
                    endStr,
                    request.getTotalDays(),
                    request.getTotalDays() == 1 ? "Day" : "Days");
            binding.tvAdminLeaveDates.setText(dateSummary);

            binding.tvAdminLeaveReason.setText(request.getReason());

            com.example.worksync.data.model.LeaveStatus status = request.getLeaveStatus();
            if (status == com.example.worksync.data.model.LeaveStatus.PENDING) {
                binding.tvAdminLeaveDecision.setVisibility(android.view.View.GONE);
                binding.layoutAdminLeaveActions.setVisibility(android.view.View.VISIBLE);
            } else {
                binding.layoutAdminLeaveActions.setVisibility(android.view.View.GONE);
                binding.tvAdminLeaveDecision.setVisibility(android.view.View.VISIBLE);
                String remarks = request.getAdminRemarks() != null ? request.getAdminRemarks().trim() : "";
                if (status == com.example.worksync.data.model.LeaveStatus.APPROVED) {
                    binding.tvAdminLeaveDecision.setBackgroundColor(android.graphics.Color.parseColor("#DCFCE7"));
                    binding.tvAdminLeaveDecision.setTextColor(android.graphics.Color.parseColor("#15803D"));
                    binding.tvAdminLeaveDecision.setText(remarks.isEmpty() ? "✓ APPROVED" : "✓ APPROVED — " + remarks);
                } else if (status == com.example.worksync.data.model.LeaveStatus.REJECTED) {
                    binding.tvAdminLeaveDecision.setBackgroundColor(android.graphics.Color.parseColor("#FEE2E2"));
                    binding.tvAdminLeaveDecision.setTextColor(android.graphics.Color.parseColor("#B91C1C"));
                    binding.tvAdminLeaveDecision.setText(remarks.isEmpty() ? "✕ DECLINED" : "✕ DECLINED — " + remarks);
                } else {
                    binding.tvAdminLeaveDecision.setBackgroundColor(android.graphics.Color.parseColor("#F1F5F9"));
                    binding.tvAdminLeaveDecision.setTextColor(android.graphics.Color.parseColor("#475569"));
                    binding.tvAdminLeaveDecision.setText(status.name());
                }
            }

            binding.btnApproveLeave.setOnClickListener(v -> actionListener.onApprove(request));
            binding.btnRejectLeave.setOnClickListener(v -> actionListener.onReject(request));
        }
    }
}
