package com.example.worksync.ui.admin.holidays;

import android.view.LayoutInflater;
import android.view.ViewGroup;
import androidx.annotation.NonNull;
import androidx.recyclerview.widget.DiffUtil;
import androidx.recyclerview.widget.ListAdapter;
import androidx.recyclerview.widget.RecyclerView;
import com.example.worksync.data.model.Holiday;
import com.example.worksync.databinding.ItemHolidayBinding;
import java.util.Objects;

public class HolidayAdapter extends ListAdapter<Holiday, HolidayAdapter.HolidayViewHolder> {

    public interface OnHolidayClickListener {
        void onDeleteClick(@NonNull Holiday holiday);
    }

    private final OnHolidayClickListener listener;

    public HolidayAdapter(OnHolidayClickListener listener) {
        super(DIFF_CALLBACK);
        this.listener = listener;
    }

    private static final DiffUtil.ItemCallback<Holiday> DIFF_CALLBACK =
            new DiffUtil.ItemCallback<Holiday>() {
                @Override
                public boolean areItemsTheSame(@NonNull Holiday oldItem, @NonNull Holiday newItem) {
                    return Objects.equals(oldItem.getHolidayId(), newItem.getHolidayId());
                }

                @Override
                public boolean areContentsTheSame(@NonNull Holiday oldItem, @NonNull Holiday newItem) {
                    return Objects.equals(oldItem.getName(), newItem.getName())
                            && Objects.equals(oldItem.getDate(), newItem.getDate())
                            && oldItem.isOptional() == newItem.isOptional();
                }
            };

    @NonNull
    @Override
    public HolidayViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        ItemHolidayBinding binding = ItemHolidayBinding.inflate(
                LayoutInflater.from(parent.getContext()), parent, false);
        return new HolidayViewHolder(binding);
    }

    @Override
    public void onBindViewHolder(@NonNull HolidayViewHolder holder, int position) {
        holder.bind(getItem(position));
    }

    class HolidayViewHolder extends RecyclerView.ViewHolder {
        private final ItemHolidayBinding binding;

        HolidayViewHolder(@NonNull ItemHolidayBinding binding) {
            super(binding.getRoot());
            this.binding = binding;
        }

        void bind(@NonNull Holiday holiday) {
            binding.tvHolidayName.setText(holiday.getName());
            binding.tvHolidayDate.setText(holiday.getDate());
            binding.chipHolidayType.setText(holiday.isOptional() ? "OPTIONAL" : "OFFICIAL");
            binding.btnDeleteHoliday.setOnClickListener(v -> listener.onDeleteClick(holiday));
        }
    }
}
