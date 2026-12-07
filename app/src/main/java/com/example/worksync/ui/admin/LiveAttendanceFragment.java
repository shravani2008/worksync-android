package com.example.worksync.ui.admin;

import android.app.TimePickerDialog;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.Toast;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.LinearLayoutManager;
import com.example.worksync.data.model.AttendanceRecord;
import com.example.worksync.data.model.WorkType;
import com.example.worksync.data.repository.AttendanceRepository;
import com.example.worksync.databinding.DialogManualCorrectionBinding;
import com.example.worksync.databinding.FragmentLiveAttendanceBinding;
import com.example.worksync.ui.intern.attendance.AttendanceRecordAdapter;
import com.example.worksync.utils.DateTimeUtils;
import com.example.worksync.utils.PreferenceManager;
import com.google.firebase.Timestamp;
import com.google.firebase.firestore.ListenerRegistration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.Calendar;
import java.util.List;

public class LiveAttendanceFragment extends Fragment {

    private static final String ARG_HISTORY_MODE = "arg_history_mode";

    public static LiveAttendanceFragment newInstance(boolean historyMode) {
        LiveAttendanceFragment fragment = new LiveAttendanceFragment();
        Bundle args = new Bundle();
        args.putBoolean(ARG_HISTORY_MODE, historyMode);
        fragment.setArguments(args);
        return fragment;
    }

    private FragmentLiveAttendanceBinding binding;
    private AttendanceRepository repository;
    private AttendanceRecordAdapter adapter;
    private PreferenceManager preferenceManager;
    private ListenerRegistration liveListener;

    private boolean isHistoryMode = false;
    private String selectedDateFilter = null; // null = All Dates in history mode
    private String searchQuery = "";
    private final java.util.List<AttendanceRecord> cachedRecords = new java.util.ArrayList<>();

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        binding = FragmentLiveAttendanceBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        repository = new AttendanceRepository();
        preferenceManager = new PreferenceManager(requireContext());

        if (getArguments() != null) {
            isHistoryMode = getArguments().getBoolean(ARG_HISTORY_MODE, false);
        }

        adapter = new AttendanceRecordAdapter(this::showCorrectionDialog, true);

        binding.rvLiveAttendance.setLayoutManager(new LinearLayoutManager(requireContext()));
        binding.rvLiveAttendance.setAdapter(adapter);

        if (isHistoryMode) {
            setupHistoryModeUI();
            loadHistoryRecords();
        } else {
            attachLivePunches();
        }
    }

    private void setupHistoryModeUI() {
        binding.tvLiveAttendanceTitle.setText("Attendance History Log");
        binding.tvLiveAttendanceSubtitle.setText("Filter past & today's attendance across all Digital Team students. Tap any record to edit.");
        binding.layoutHistoryFilters.setVisibility(View.VISIBLE);
        binding.tilSearchAttendance.setVisibility(View.VISIBLE);

        binding.btnFilterDate.setOnClickListener(v -> {
            Calendar cal = Calendar.getInstance();
            new android.app.DatePickerDialog(requireContext(), (view, year, month, dayOfMonth) -> {
                selectedDateFilter = String.format(java.util.Locale.ENGLISH, "%04d-%02d-%02d", year, month + 1, dayOfMonth);
                binding.btnFilterDate.setText(selectedDateFilter);
                applyHistoryFilters();
            }, cal.get(Calendar.YEAR), cal.get(Calendar.MONTH), cal.get(Calendar.DAY_OF_MONTH)).show();
        });

        binding.btnShowAllDates.setOnClickListener(v -> {
            selectedDateFilter = null;
            binding.btnFilterDate.setText("Pick Date");
            applyHistoryFilters();
        });

        binding.etSearchAttendance.addTextChangedListener(new android.text.TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                searchQuery = s != null ? s.toString().trim().toLowerCase(java.util.Locale.ENGLISH) : "";
                applyHistoryFilters();
            }
            @Override
            public void afterTextChanged(android.text.Editable s) {}
        });
    }

    private void loadHistoryRecords() {
        repository.getAllAttendanceRecords(new AttendanceRepository.AttendanceCallback<List<AttendanceRecord>>() {
            @Override
            public void onSuccess(List<AttendanceRecord> records) {
                if (binding == null) return;
                cachedRecords.clear();
                if (records != null) cachedRecords.addAll(records);
                applyHistoryFilters();
            }

            @Override
            public void onError(String errorMessage) {
                if (getContext() != null) {
                    Toast.makeText(requireContext(), "History load error: " + errorMessage, Toast.LENGTH_SHORT).show();
                }
            }
        });
    }

    private void applyHistoryFilters() {
        if (binding == null) return;
        java.util.List<AttendanceRecord> filtered = new java.util.ArrayList<>();
        for (AttendanceRecord r : cachedRecords) {
            if (selectedDateFilter != null && !selectedDateFilter.equals(r.getDate())) {
                continue;
            }
            if (!searchQuery.isEmpty()) {
                String name = r.getInternName() != null ? r.getInternName().toLowerCase(java.util.Locale.ENGLISH) : "";
                String id = r.getInternId() != null ? r.getInternId().toLowerCase(java.util.Locale.ENGLISH) : "";
                if (!name.contains(searchQuery) && !id.contains(searchQuery)) {
                    continue;
                }
            }
            filtered.add(r);
        }

        binding.tvHistoryCount.setText(filtered.size() + (filtered.size() == 1 ? " record" : " records"));
        if (filtered.isEmpty()) {
            binding.tvLiveAttendanceEmpty.setText("No attendance records match the selected filter.");
            binding.tvLiveAttendanceEmpty.setVisibility(View.VISIBLE);
            binding.rvLiveAttendance.setVisibility(View.GONE);
            adapter.submitList(null);
        } else {
            binding.tvLiveAttendanceEmpty.setVisibility(View.GONE);
            binding.rvLiveAttendance.setVisibility(View.VISIBLE);
            adapter.submitList(filtered);
        }
    }

    private void attachLivePunches() {
        String today = DateTimeUtils.getTodayDateString();
        liveListener = repository.listenToLiveAttendance(today, new AttendanceRepository.AttendanceCallback<List<AttendanceRecord>>() {
            @Override
            public void onSuccess(List<AttendanceRecord> records) {
                if (binding == null) return;
                if (records == null || records.isEmpty()) {
                    binding.tvLiveAttendanceEmpty.setText("No students have checked in today (" + today + ") yet.");
                    binding.tvLiveAttendanceEmpty.setVisibility(View.VISIBLE);
                    binding.rvLiveAttendance.setVisibility(View.GONE);
                    adapter.submitList(null);
                } else {
                    binding.tvLiveAttendanceEmpty.setVisibility(View.GONE);
                    binding.rvLiveAttendance.setVisibility(View.VISIBLE);
                    adapter.submitList(records);
                }
            }

            @Override
            public void onError(String errorMessage) {
                if (getContext() != null) {
                    Toast.makeText(requireContext(), "Live log error: " + errorMessage, Toast.LENGTH_SHORT).show();
                }
            }
        });
    }

    private void showCorrectionDialog(AttendanceRecord record) {
        DialogManualCorrectionBinding dialogBinding = DialogManualCorrectionBinding.inflate(getLayoutInflater());

        String displayName = record.getInternName() != null ? record.getInternName() : "Student";
        dialogBinding.tvCorrectionInternInfo.setText("Student: " + displayName + " (" + record.getInternId() + ") | Date: " + record.getDate());

        final Calendar calIn = Calendar.getInstance();
        final Calendar calOut = Calendar.getInstance();

        // Anchor both calendars to the record's actual date so check-out defaults never jump to another day
        if (record.getDate() != null && !record.getDate().isEmpty()) {
            try {
                LocalDate recordDate = LocalDate.parse(record.getDate());
                calIn.set(recordDate.getYear(), recordDate.getMonthValue() - 1, recordDate.getDayOfMonth());
                calOut.set(recordDate.getYear(), recordDate.getMonthValue() - 1, recordDate.getDayOfMonth());
            } catch (Exception ignored) {}
        }

        if (record.getCheckInTime() != null) {
            calIn.setTime(record.getCheckInTime().toDate());
            dialogBinding.etCorrectionCheckIn.setText(DateTimeUtils.formatTime(record.getCheckInTime()));
        }

        if (record.getCheckOutTime() != null) {
            calOut.setTime(record.getCheckOutTime().toDate());
            dialogBinding.etCorrectionCheckOut.setText(DateTimeUtils.formatTime(record.getCheckOutTime()));
        }

        WorkType[] workTypes = WorkType.values();
        String[] labels = new String[workTypes.length];
        for (int i = 0; i < workTypes.length; i++) {
            labels[i] = workTypes[i].getDisplayLabel();
        }
        ArrayAdapter<String> wtAdapter = new ArrayAdapter<>(requireContext(),
                android.R.layout.simple_spinner_item, labels);
        wtAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        dialogBinding.spinnerCorrectionWorkType.setAdapter(wtAdapter);

        WorkType initialWt = WorkType.fromKeyOrRate(record.getWorkType(), record.getApplicableHourlyRate());
        dialogBinding.spinnerCorrectionWorkType.setSelection(initialWt.ordinal());
        dialogBinding.tilCorrectionCustomRate.setVisibility(initialWt.isCustomRate() ? View.VISIBLE : View.GONE);
        if (initialWt.isCustomRate() && record.getApplicableHourlyRate() > 0) {
            dialogBinding.etCorrectionCustomRate.setText(String.valueOf(record.getApplicableHourlyRate()));
        }
        dialogBinding.tilCorrectionProjectName.setVisibility(initialWt.isExternalProject() ? View.VISIBLE : View.GONE);
        if (record.getProjectName() != null) {
            dialogBinding.etCorrectionProjectName.setText(record.getProjectName());
        }
        dialogBinding.spinnerCorrectionWorkType.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                WorkType picked = workTypes[position];
                dialogBinding.tilCorrectionCustomRate.setVisibility(
                        picked.isCustomRate() ? View.VISIBLE : View.GONE);
                dialogBinding.tilCorrectionProjectName.setVisibility(
                        picked.isExternalProject() ? View.VISIBLE : View.GONE);
            }
            @Override
            public void onNothingSelected(AdapterView<?> parent) {}
        });

        dialogBinding.etCorrectionCheckIn.setOnClickListener(v -> {
            new TimePickerDialog(requireContext(), (view, hourOfDay, minute) -> {
                calIn.set(Calendar.HOUR_OF_DAY, hourOfDay);
                calIn.set(Calendar.MINUTE, minute);
                calIn.set(Calendar.SECOND, 0);
                dialogBinding.etCorrectionCheckIn.setText(DateTimeUtils.formatTime(new Timestamp(calIn.getTime())));
            }, calIn.get(Calendar.HOUR_OF_DAY), calIn.get(Calendar.MINUTE), false).show();
        });

        dialogBinding.etCorrectionCheckOut.setOnClickListener(v -> {
            new TimePickerDialog(requireContext(), (view, hourOfDay, minute) -> {
                calOut.set(Calendar.HOUR_OF_DAY, hourOfDay);
                calOut.set(Calendar.MINUTE, minute);
                calOut.set(Calendar.SECOND, 0);
                dialogBinding.etCorrectionCheckOut.setText(DateTimeUtils.formatTime(new Timestamp(calOut.getTime())));
            }, calOut.get(Calendar.HOUR_OF_DAY), calOut.get(Calendar.MINUTE), false).show();
        });

        AlertDialog dialog = new AlertDialog.Builder(requireContext())
                .setView(dialogBinding.getRoot())
                .setPositiveButton("Save Correction", null)
                .setNegativeButton("Cancel", null)
                .create();
        dialog.setOnShowListener(d -> dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            String reason = dialogBinding.etCorrectionReason.getText() != null
                    ? dialogBinding.etCorrectionReason.getText().toString().trim()
                    : "";

            if (reason.isEmpty()) {
                dialogBinding.etCorrectionReason.setError("Mandatory explanation reason required.");
                dialogBinding.etCorrectionReason.requestFocus();
                return;
            }

            Timestamp newCheckIn = new Timestamp(calIn.getTime());
            Timestamp newCheckOut = new Timestamp(calOut.getTime());
            if (newCheckIn.compareTo(newCheckOut) >= 0) {
                Toast.makeText(requireContext(), "Check-out time must be after check-in time.", Toast.LENGTH_LONG).show();
                return;
            }

            String adminUid = preferenceManager.getUid();
            int wtIdx = dialogBinding.spinnerCorrectionWorkType.getSelectedItemPosition();
            WorkType selectedWt = (wtIdx >= 0 && wtIdx < workTypes.length) ? workTypes[wtIdx] : WorkType.SAMITI_WORK;
            double overrideRate = selectedWt.getHourlyRate();
            if (selectedWt.isCustomRate()) {
                String customRateStr = dialogBinding.etCorrectionCustomRate.getText() != null
                        ? dialogBinding.etCorrectionCustomRate.getText().toString().trim()
                        : "";
                if (customRateStr.isEmpty()) {
                    dialogBinding.etCorrectionCustomRate.setError("Enter custom hourly rate in ₹");
                    dialogBinding.etCorrectionCustomRate.requestFocus();
                    return;
                }
                try {
                    overrideRate = Double.parseDouble(customRateStr);
                    if (overrideRate <= 0 || overrideRate > 5000) {
                        dialogBinding.etCorrectionCustomRate.setError("Rate must be between ₹1 and ₹5000/hr");
                        dialogBinding.etCorrectionCustomRate.requestFocus();
                        return;
                    }
                } catch (NumberFormatException ex) {
                    dialogBinding.etCorrectionCustomRate.setError("Invalid numeric rate");
                    dialogBinding.etCorrectionCustomRate.requestFocus();
                    return;
                }
            }
            String projectNote = dialogBinding.etCorrectionProjectName.getText() != null
                    ? dialogBinding.etCorrectionProjectName.getText().toString().trim()
                    : "";
            repository.correctAttendance(record.getAttendanceId(), newCheckIn, newCheckOut, reason,
                    adminUid != null ? adminUid : "ADMIN", selectedWt, overrideRate, projectNote,
                    new AttendanceRepository.AttendanceCallback<AttendanceRecord>() {
                        @Override
                        public void onSuccess(AttendanceRecord data) {
                            Toast.makeText(requireContext(), "Attendance corrected successfully.", Toast.LENGTH_SHORT).show();
                            if (isHistoryMode) {
                                loadHistoryRecords();
                            }
                            dialog.dismiss();
                        }

                        @Override
                        public void onError(String errorMessage) {
                            Toast.makeText(requireContext(), "Correction failed: " + errorMessage, Toast.LENGTH_LONG).show();
                        }
                    });
        }));
        dialog.show();
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        if (liveListener != null) {
            liveListener.remove();
            liveListener = null;
        }
        binding = null;
    }
}
