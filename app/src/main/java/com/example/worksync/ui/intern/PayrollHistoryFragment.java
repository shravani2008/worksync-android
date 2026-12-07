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
import com.example.worksync.data.model.PayrollRecord;
import com.example.worksync.databinding.FragmentPayrollHistoryBinding;
import com.example.worksync.ui.payroll.PayrollRecordAdapter;
import com.example.worksync.ui.payroll.PayrollViewModel;
import com.example.worksync.utils.PdfGenerator;
import com.example.worksync.utils.PreferenceManager;

public class PayrollHistoryFragment extends Fragment implements PayrollRecordAdapter.OnPayrollClickListener {

    private FragmentPayrollHistoryBinding binding;
    private PayrollViewModel viewModel;
    private PayrollRecordAdapter adapter;
    private PreferenceManager preferenceManager;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        binding = FragmentPayrollHistoryBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        viewModel = new ViewModelProvider(this).get(PayrollViewModel.class);
        preferenceManager = new PreferenceManager(requireContext());

        setupRecyclerView();
        observeViewModel();
    }

    @Override
    public void onResume() {
        super.onResume();
        String internId = preferenceManager.getInternId();
        if (internId != null && !internId.isEmpty()) {
            viewModel.loadInternPayrollHistory(internId);
        } else {
            binding.tvPayrollEmpty.setVisibility(View.VISIBLE);
            binding.tvPayrollEmpty.setText("Intern enrollment profile not identified.");
        }
    }

    private void setupRecyclerView() {
        adapter = new PayrollRecordAdapter(this);
        binding.rvPayrollHistory.setLayoutManager(new LinearLayoutManager(requireContext()));
        binding.rvPayrollHistory.setAdapter(adapter);
    }

    private void observeViewModel() {
        viewModel.getInternPayrollState().observe(getViewLifecycleOwner(), resource -> {
            if (resource == null) return;
            switch (resource.getStatus()) {
                case LOADING:
                    break;
                case SUCCESS:
                    if (resource.getData() != null && !resource.getData().isEmpty()) {
                        binding.tvPayrollEmpty.setVisibility(View.GONE);
                        binding.rvPayrollHistory.setVisibility(View.VISIBLE);
                        adapter.submitList(resource.getData());
                    } else {
                        binding.tvPayrollEmpty.setVisibility(View.VISIBLE);
                        binding.rvPayrollHistory.setVisibility(View.GONE);
                        adapter.submitList(null);
                    }
                    break;
                case EMPTY:
                    binding.tvPayrollEmpty.setVisibility(View.VISIBLE);
                    binding.rvPayrollHistory.setVisibility(View.GONE);
                    adapter.submitList(null);
                    break;
                case ERROR:
                    binding.tvPayrollEmpty.setVisibility(View.VISIBLE);
                    binding.tvPayrollEmpty.setText("Error loading payroll: " + resource.getMessage());
                    break;
            }
        });
    }

    @Override
    public void onDownloadPayslip(@NonNull PayrollRecord record) {
        if (record.getInternId() == null || record.getYear() <= 0 || record.getMonth() <= 0) {
            PdfGenerator.generateAndOpenPayslip(requireContext(), record);
            return;
        }
        new com.example.worksync.data.repository.AttendanceRepository()
                .getInternAttendanceForMonth(record.getInternId(), record.getYear(), record.getMonth(),
                        new com.example.worksync.data.repository.AttendanceRepository.AttendanceCallback<java.util.List<com.example.worksync.data.model.AttendanceRecord>>() {
                            @Override
                            public void onSuccess(java.util.List<com.example.worksync.data.model.AttendanceRecord> records) {
                                if (getContext() != null) {
                                    PdfGenerator.generateAndOpenPayslip(requireContext(), record, records);
                                }
                            }

                            @Override
                            public void onError(String errorMessage) {
                                if (getContext() != null) {
                                    PdfGenerator.generateAndOpenPayslip(requireContext(), record);
                                }
                            }
                        });
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        binding = null;
    }
}
