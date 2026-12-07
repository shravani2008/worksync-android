package com.example.worksync.ui.intern;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Toast;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;
import androidx.recyclerview.widget.LinearLayoutManager;
import com.example.worksync.databinding.FragmentAttendanceHistoryBinding;
import com.example.worksync.ui.intern.attendance.AttendanceRecordAdapter;
import com.example.worksync.ui.intern.attendance.AttendanceViewModel;
import com.example.worksync.utils.PreferenceManager;

public class AttendanceHistoryFragment extends Fragment {

    private FragmentAttendanceHistoryBinding binding;
    private AttendanceViewModel viewModel;
    private AttendanceRecordAdapter adapter;
    private PreferenceManager preferenceManager;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        binding = FragmentAttendanceHistoryBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        viewModel = new ViewModelProvider(this).get(AttendanceViewModel.class);
        preferenceManager = new PreferenceManager(requireContext());

        adapter = new AttendanceRecordAdapter(record -> {
            // Option to view record details or request correction
        });

        binding.rvAttendanceHistory.setLayoutManager(new LinearLayoutManager(requireContext()));
        binding.rvAttendanceHistory.setAdapter(adapter);

        observeViewModel();
    }

    @Override
    public void onResume() {
        super.onResume();
        String internId = preferenceManager.getInternId();
        if (internId != null) {
            viewModel.loadHistory(internId);
        }
    }

    private void observeViewModel() {
        viewModel.getHistoryState().observe(getViewLifecycleOwner(), resource -> {
            if (resource == null) return;
            if (resource.isSuccess() && resource.getData() != null && !resource.getData().isEmpty()) {
                binding.tvAttendanceEmpty.setVisibility(View.GONE);
                binding.rvAttendanceHistory.setVisibility(View.VISIBLE);
                adapter.submitList(resource.getData());
            } else if (resource.isEmpty()) {
                binding.tvAttendanceEmpty.setVisibility(View.VISIBLE);
                binding.rvAttendanceHistory.setVisibility(View.GONE);
                adapter.submitList(null);
            } else if (resource.isError()) {
                Toast.makeText(requireContext(), resource.getMessage(), Toast.LENGTH_SHORT).show();
            }
        });
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        binding = null;
    }
}
