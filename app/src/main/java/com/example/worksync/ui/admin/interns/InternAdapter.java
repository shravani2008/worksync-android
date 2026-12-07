package com.example.worksync.ui.admin.interns;

import android.content.res.ColorStateList;
import android.graphics.Color;
import android.view.LayoutInflater;
import android.view.ViewGroup;
import androidx.annotation.NonNull;
import androidx.recyclerview.widget.DiffUtil;
import androidx.recyclerview.widget.ListAdapter;
import androidx.recyclerview.widget.RecyclerView;
import com.example.worksync.data.model.Intern;
import com.example.worksync.data.model.InternStatus;
import com.example.worksync.databinding.ItemInternBinding;

public class InternAdapter extends ListAdapter<Intern, InternAdapter.InternViewHolder> {

    public interface OnInternClickListener {
        void onInternClick(Intern intern);
    }

    private final OnInternClickListener listener;

    public InternAdapter(OnInternClickListener listener) {
        super(DIFF_CALLBACK);
        this.listener = listener;
    }

    private static final DiffUtil.ItemCallback<Intern> DIFF_CALLBACK = new DiffUtil.ItemCallback<Intern>() {
        @Override
        public boolean areItemsTheSame(@NonNull Intern oldItem, @NonNull Intern newItem) {
            return java.util.Objects.equals(oldItem.getInternId(), newItem.getInternId());
        }

        @Override
        public boolean areContentsTheSame(@NonNull Intern oldItem, @NonNull Intern newItem) {
            return java.util.Objects.equals(oldItem.getFullName(), newItem.getFullName()) &&
                   java.util.Objects.equals(oldItem.getStatus(), newItem.getStatus()) &&
                   Double.compare(oldItem.getHourlyRate(), newItem.getHourlyRate()) == 0 &&
                   java.util.Objects.equals(oldItem.getDepartmentName(), newItem.getDepartmentName());
        }
    };

    @NonNull
    @Override
    public InternViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        ItemInternBinding binding = ItemInternBinding.inflate(
                LayoutInflater.from(parent.getContext()), parent, false);
        return new InternViewHolder(binding);
    }

    @Override
    public void onBindViewHolder(@NonNull InternViewHolder holder, int position) {
        holder.bind(getItem(position));
    }

    class InternViewHolder extends RecyclerView.ViewHolder {
        private final ItemInternBinding binding;

        InternViewHolder(ItemInternBinding binding) {
            super(binding.getRoot());
            this.binding = binding;
        }

        void bind(Intern intern) {
            binding.tvItemInternName.setText(intern.getFullName());
            binding.tvItemEnrollmentId.setText(intern.getInternId());
            binding.tvItemDepartment.setText(intern.getDepartmentName());
            binding.tvItemHourlyRate.setText("₹" + intern.getHourlyRate() + " / hr");

            InternStatus status = intern.getInternStatus();
            binding.chipItemStatus.setText(status.name());

            if (status == InternStatus.ACTIVE) {
                binding.chipItemStatus.setChipBackgroundColor(ColorStateList.valueOf(Color.parseColor("#DCFCE7"))); // light green
                binding.chipItemStatus.setTextColor(Color.parseColor("#15803D")); // dark green
            } else if (status == InternStatus.COMPLETED) {
                binding.chipItemStatus.setChipBackgroundColor(ColorStateList.valueOf(Color.parseColor("#DBEAFE"))); // light blue
                binding.chipItemStatus.setTextColor(Color.parseColor("#1D4ED8"));
            } else if (status == InternStatus.SUSPENDED) {
                binding.chipItemStatus.setChipBackgroundColor(ColorStateList.valueOf(Color.parseColor("#FEF08A"))); // light yellow
                binding.chipItemStatus.setTextColor(Color.parseColor("#A16207"));
            } else {
                binding.chipItemStatus.setChipBackgroundColor(ColorStateList.valueOf(Color.parseColor("#FEE2E2"))); // light red
                binding.chipItemStatus.setTextColor(Color.parseColor("#B91C1C"));
            }

            binding.cardInternItem.setOnClickListener(v -> {
                if (listener != null) {
                    listener.onInternClick(intern);
                }
            });
        }
    }
}
