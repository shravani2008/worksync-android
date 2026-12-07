package com.example.worksync.ui.admin.audit;

import android.view.LayoutInflater;
import android.view.ViewGroup;
import androidx.annotation.NonNull;
import androidx.recyclerview.widget.DiffUtil;
import androidx.recyclerview.widget.ListAdapter;
import androidx.recyclerview.widget.RecyclerView;
import com.example.worksync.data.model.AuditLog;
import com.example.worksync.databinding.ItemAuditLogBinding;
import com.example.worksync.utils.DateTimeUtils;
import java.util.Objects;

public class AuditLogAdapter extends ListAdapter<AuditLog, AuditLogAdapter.AuditLogViewHolder> {

    public AuditLogAdapter() {
        super(DIFF_CALLBACK);
    }

    private static final DiffUtil.ItemCallback<AuditLog> DIFF_CALLBACK =
            new DiffUtil.ItemCallback<AuditLog>() {
                @Override
                public boolean areItemsTheSame(@NonNull AuditLog oldItem, @NonNull AuditLog newItem) {
                    return Objects.equals(oldItem.getLogId(), newItem.getLogId());
                }

                @Override
                public boolean areContentsTheSame(@NonNull AuditLog oldItem, @NonNull AuditLog newItem) {
                    return Objects.equals(oldItem.getAction(), newItem.getAction())
                            && Objects.equals(oldItem.getTargetId(), newItem.getTargetId())
                            && Objects.equals(oldItem.getDescription(), newItem.getDescription());
                }
            };

    @NonNull
    @Override
    public AuditLogViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        ItemAuditLogBinding binding = ItemAuditLogBinding.inflate(
                LayoutInflater.from(parent.getContext()), parent, false);
        return new AuditLogViewHolder(binding);
    }

    @Override
    public void onBindViewHolder(@NonNull AuditLogViewHolder holder, int position) {
        holder.bind(getItem(position));
    }

    static class AuditLogViewHolder extends RecyclerView.ViewHolder {
        private final ItemAuditLogBinding binding;

        AuditLogViewHolder(@NonNull ItemAuditLogBinding binding) {
            super(binding.getRoot());
            this.binding = binding;
        }

        void bind(@NonNull AuditLog log) {
            binding.chipAuditAction.setText(log.getAction() != null ? log.getAction().replace("_", " ") : "ACTION");
            binding.tvAuditTimestamp.setText(log.getTimestamp() != null ? DateTimeUtils.formatDateTime(log.getTimestamp()) : "N/A");
            binding.tvAuditActor.setText(String.format("Actor: %s (%s)",
                    log.getActorEmail() != null ? log.getActorEmail() : log.getActorUid(),
                    log.getActorRole() != null ? log.getActorRole() : "ADMIN"));
            binding.tvAuditDescription.setText(log.getDescription());
            binding.tvAuditTarget.setText(String.format("Target: %s / %s",
                    log.getTargetEntity() != null ? log.getTargetEntity() : "-",
                    log.getTargetId() != null ? log.getTargetId() : "-"));
        }
    }
}
