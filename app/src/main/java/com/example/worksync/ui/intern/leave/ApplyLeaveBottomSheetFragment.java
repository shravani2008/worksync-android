package com.example.worksync.ui.intern.leave;

import android.app.DatePickerDialog;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.Toast;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.lifecycle.ViewModelProvider;
import com.example.worksync.data.model.LeaveRequest;
import com.example.worksync.data.model.LeaveType;
import com.example.worksync.databinding.FragmentApplyLeaveBottomSheetBinding;
import com.example.worksync.domain.validator.LeavePolicyValidator;
import com.example.worksync.utils.Constants;
import com.example.worksync.utils.DateTimeUtils;
import com.example.worksync.utils.PreferenceManager;
import com.google.android.material.bottomsheet.BottomSheetDialogFragment;
import com.google.firebase.Timestamp;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;
import java.util.Locale;

public class ApplyLeaveBottomSheetFragment extends BottomSheetDialogFragment {

    private FragmentApplyLeaveBottomSheetBinding binding;
    private LeaveViewModel viewModel;
    private PreferenceManager preferenceManager;

    private Timestamp selectedStartDate;
    private Timestamp selectedEndDate;
    private LeaveType selectedLeaveType = LeaveType.UNPAID;
    private final List<String> holidayDates = new ArrayList<>();

    private final DateTimeFormatter displayFormatter = DateTimeFormatter.ofPattern("dd MMM yyyy", Locale.ENGLISH);

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        binding = FragmentApplyLeaveBottomSheetBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        viewModel = new ViewModelProvider(requireActivity()).get(LeaveViewModel.class);
        preferenceManager = new PreferenceManager(requireContext());

        initLeaveTypeDropdown();
        initDatePickers();
        initSubmitListener();
        observeViewModel();
        loadCompanyHolidays();
    }

    private void loadCompanyHolidays() {
        com.google.firebase.firestore.FirebaseFirestore.getInstance()
                .collection(Constants.COLLECTION_HOLIDAYS)
                .get()
                .addOnSuccessListener(snapshot -> {
                    holidayDates.clear();
                    for (com.google.firebase.firestore.DocumentSnapshot doc : snapshot.getDocuments()) {
                        String d = doc.getString("date");
                        if (d != null) holidayDates.add(d);
                    }
                    updateTotalDaysDisplay();
                });
    }

    private void initLeaveTypeDropdown() {
        String[] types = {"Unpaid Leave", "Emergency Leave"};
        ArrayAdapter<String> adapter = new ArrayAdapter<>(requireContext(), android.R.layout.simple_dropdown_item_1line, types);
        binding.actvLeaveType.setAdapter(adapter);
        binding.actvLeaveType.setText(types[0], false);

        binding.actvLeaveType.setOnItemClickListener((parent, view, position, id) -> {
            if (position == 0) selectedLeaveType = LeaveType.UNPAID;
            else selectedLeaveType = LeaveType.EMERGENCY;
        });
    }

    private void initDatePickers() {
        binding.etLeaveStartDate.setOnClickListener(v -> showDatePicker((date, timestamp) -> {
            selectedStartDate = timestamp;
            binding.etLeaveStartDate.setText(date.format(displayFormatter));
            if (selectedEndDate == null) {
                selectedEndDate = timestamp;
                binding.etLeaveEndDate.setText(date.format(displayFormatter));
            }
            updateTotalDaysDisplay();
        }));

        binding.etLeaveEndDate.setOnClickListener(v -> showDatePicker((date, timestamp) -> {
            selectedEndDate = timestamp;
            binding.etLeaveEndDate.setText(date.format(displayFormatter));
            updateTotalDaysDisplay();
        }));
    }

    private interface DateListener {
        void onDatePicked(LocalDate date, Timestamp timestamp);
    }

    private void showDatePicker(DateListener listener) {
        Calendar cal = Calendar.getInstance();
        new DatePickerDialog(requireContext(), (view, year, month, dayOfMonth) -> {
            LocalDate localDate = LocalDate.of(year, month + 1, dayOfMonth);
            listener.onDatePicked(localDate, DateTimeUtils.fromLocalDate(localDate));
        }, cal.get(Calendar.YEAR), cal.get(Calendar.MONTH), cal.get(Calendar.DAY_OF_MONTH)).show();
    }

    private void updateTotalDaysDisplay() {
        if (selectedStartDate != null && selectedEndDate != null) {
            if (selectedEndDate.compareTo(selectedStartDate) < 0) {
                binding.tvLeaveCalculatedDays.setText("End date cannot be before start date.");
                return;
            }
            int days = LeavePolicyValidator.calculateTotalDays(selectedStartDate, selectedEndDate, holidayDates);
            if (days <= 0) {
                binding.tvLeaveCalculatedDays.setText("Selected range contains 0 working days (Sundays/holidays)");
            } else {
                binding.tvLeaveCalculatedDays.setText("Total Absence: " + days + (days == 1 ? " Working Day" : " Working Days"));
            }
        }
    }

    private void initSubmitListener() {
        binding.btnSubmitLeave.setOnClickListener(v -> {
            if (!binding.btnSubmitLeave.isEnabled()) return;
            if (selectedStartDate == null) {
                binding.tilLeaveStartDate.setError("Select start date");
                return;
            } else {
                binding.tilLeaveStartDate.setError(null);
            }

            if (selectedEndDate == null) {
                binding.tilLeaveEndDate.setError("Select end date");
                return;
            } else if (selectedEndDate.compareTo(selectedStartDate) < 0) {
                binding.tilLeaveEndDate.setError("End date cannot be before start date");
                return;
            } else {
                binding.tilLeaveEndDate.setError(null);
            }

            int days = LeavePolicyValidator.calculateTotalDays(selectedStartDate, selectedEndDate, holidayDates);
            if (days <= 0) {
                binding.tilLeaveEndDate.setError("Selected range contains 0 working days (Sundays/holidays)");
                return;
            } else {
                binding.tilLeaveEndDate.setError(null);
            }

            String reason = binding.etLeaveReason.getText() != null
                    ? binding.etLeaveReason.getText().toString().trim()
                    : "";

            if (reason.isEmpty()) {
                binding.tilLeaveReason.setError("Reason is required");
                return;
            } else {
                binding.tilLeaveReason.setError(null);
            }

            String internId = preferenceManager.getInternId();
            String internName = preferenceManager.getDisplayName();

            if (internId == null) {
                Toast.makeText(requireContext(), "Intern record not loaded.", Toast.LENGTH_SHORT).show();
                return;
            }

            LeaveRequest request = new LeaveRequest();
            request.setInternId(internId);
            request.setInternName(internName != null ? internName : "Intern");
            request.setDepartmentName("General");
            request.setLeaveType(selectedLeaveType.name());
            request.setStartDate(selectedStartDate);
            request.setEndDate(selectedEndDate);
            request.setTotalDays(days);
            request.setReason(reason);

            viewModel.applyForLeave(request);
        });
    }

    private void observeViewModel() {
        viewModel.getApplyLeaveState().observe(getViewLifecycleOwner(), resource -> {
            if (resource == null) return;
            if (resource.isLoading()) {
                binding.btnSubmitLeave.setEnabled(false);
                binding.btnSubmitLeave.setText("Submitting...");
            } else if (resource.isSuccess()) {
                binding.btnSubmitLeave.setEnabled(true);
                binding.btnSubmitLeave.setText("Submit Leave Request");
                Toast.makeText(requireContext(), "Leave application submitted successfully!", Toast.LENGTH_SHORT).show();
                String internId = preferenceManager.getInternId();
                if (internId != null) {
                    viewModel.loadInternLeaves(internId);
                }
                viewModel.resetApplyState();
                dismiss();
            } else if (resource.isError()) {
                binding.btnSubmitLeave.setEnabled(true);
                binding.btnSubmitLeave.setText("Submit Leave Request");
                Toast.makeText(requireContext(), resource.getMessage(), Toast.LENGTH_LONG).show();
                viewModel.resetApplyState();
            }
        });
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        binding = null;
    }
}
