package com.example.worksync.ui.intern;

import android.content.res.ColorStateList;
import android.graphics.Color;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;
import com.example.worksync.data.model.AttendanceRecord;
import com.example.worksync.data.model.AttendanceStatus;
import com.example.worksync.databinding.FragmentInternHomeBinding;
import com.example.worksync.ui.intern.attendance.AttendanceViewModel;
import com.example.worksync.utils.Constants;
import com.example.worksync.utils.DateTimeUtils;
import com.example.worksync.utils.PreferenceManager;
import com.google.firebase.firestore.FirebaseFirestore;
import java.time.YearMonth;
import java.util.Locale;

public class InternHomeFragment extends Fragment {

    private FragmentInternHomeBinding binding;
    private AttendanceViewModel attendanceViewModel;
    private PreferenceManager preferenceManager;
    private FirebaseFirestore db;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        binding = FragmentInternHomeBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    private double activeHourlyRate = Constants.DEFAULT_HOURLY_RATE;
    private final java.util.List<com.google.firebase.firestore.ListenerRegistration> homeListeners = new java.util.ArrayList<>();

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        preferenceManager = new PreferenceManager(requireContext());
        attendanceViewModel = new ViewModelProvider(this).get(AttendanceViewModel.class);
        db = FirebaseFirestore.getInstance();

        String displayName = preferenceManager.getDisplayName();
        binding.tvInternGreeting.setText("Welcome, " + (displayName != null ? displayName : "Student"));

        String internId = preferenceManager.getInternId();
        if (internId != null && !internId.isEmpty()) {
            binding.tvEnrollmentIdBadge.setText("Enrollment ID: " + internId);
            attendanceViewModel.startListeningToTodayAttendance(internId);
            attachRealtimeHomeListeners(internId);
        }

        binding.btnScanQR.setOnClickListener(v -> {
            if (getActivity() instanceof InternMainActivity) {
                ((InternMainActivity) getActivity()).openQRScanner();
            }
        });

        binding.btnQuickApplyLeave.setOnClickListener(v -> {
            if (getActivity() instanceof InternMainActivity) {
                ((InternMainActivity) getActivity()).navigateToTab(InternMainActivity.TAB_LEAVE);
            }
        });

        observeAttendance();
    }

    private void attachRealtimeHomeListeners(String internId) {
        detachHomeListeners();

        // 1. Live student profile (team & hourly rate)
        homeListeners.add(db.collection(Constants.COLLECTION_INTERNS).document(internId)
                .addSnapshotListener((doc, e) -> {
                    if (binding == null || doc == null || !doc.exists()) return;
                    String dept = doc.getString("departmentName");
                    binding.tvDepartmentBadge.setText("Team: " + (dept != null && !dept.isEmpty() ? dept : "Digital Team"));
                    Double rate = doc.getDouble("hourlyRate");
                    if (rate != null && rate > 0) {
                        activeHourlyRate = rate;
                    }
                }));

        // 2. Live Monthly Hours & Earnings Overview
        YearMonth currentYm = YearMonth.now(DateTimeUtils.DEFAULT_ZONE);
        String startMonth = currentYm.atDay(1).toString();
        String endMonth = currentYm.atEndOfMonth().toString();

        homeListeners.add(db.collection(Constants.COLLECTION_ATTENDANCE)
                .whereEqualTo("internId", internId)
                .addSnapshotListener((snapshots, e) -> {
                    if (binding == null || snapshots == null) return;
                    double totalHours = 0.0;
                    double estimatedEarnings = 0.0;
                    for (AttendanceRecord r : snapshots.toObjects(AttendanceRecord.class)) {
                        if (r.getDate() != null
                                && r.getDate().compareTo(startMonth) >= 0
                                && r.getDate().compareTo(endMonth) <= 0) {
                            double hrs = r.getTotalHours();
                            totalHours += hrs;
                            double rate = r.getApplicableHourlyRate() > 0
                                    ? r.getApplicableHourlyRate()
                                    : activeHourlyRate;
                            estimatedEarnings += hrs * rate;
                        }
                    }
                    binding.tvMonthlyHours.setText(String.format(Locale.ENGLISH, "%.1f hrs", totalHours));
                    binding.tvEstimatedEarnings.setText(String.format(Locale.ENGLISH, "₹ %.2f", estimatedEarnings));
                }));
    }

    private void detachHomeListeners() {
        for (com.google.firebase.firestore.ListenerRegistration reg : homeListeners) {
            if (reg != null) reg.remove();
        }
        homeListeners.clear();
    }

    @Override
    public void onResume() {
        super.onResume();
    }

    private void observeAttendance() {
        attendanceViewModel.getTodayAttendanceState().observe(getViewLifecycleOwner(), resource -> {
            if (resource == null) return;
            if (resource.isSuccess() && resource.getData() != null) {
                AttendanceRecord record = resource.getData();
                updateAttendanceCard(record);
            } else {
                resetAttendanceCard();
            }
        });
    }

    private void updateAttendanceCard(AttendanceRecord record) {
        binding.tvCheckInTime.setText(DateTimeUtils.formatTime(record.getCheckInTime()));
        binding.tvCheckOutTime.setText(DateTimeUtils.formatTime(record.getCheckOutTime()));
        binding.tvTodayHours.setText(DateTimeUtils.formatDuration(record.getTotalMinutes()));
        binding.tvTodayWorkType.setVisibility(View.VISIBLE);
        binding.tvTodayWorkType.setText("Work Type: " + record.getFormattedWorkSummary());

        AttendanceStatus status = record.getAttendanceStatus();
        binding.chipAttendanceStatus.setText(status.name());

        if (status == AttendanceStatus.CHECKED_IN) {
            binding.chipAttendanceStatus.setChipBackgroundColor(ColorStateList.valueOf(Color.parseColor("#DBEAFE")));
            binding.chipAttendanceStatus.setTextColor(Color.parseColor("#1D4ED8"));
            binding.btnScanQR.setText("Scan Exit Attendance QR");
            binding.btnScanQR.setEnabled(true);
        } else if (status == AttendanceStatus.COMPLETED) {
            binding.chipAttendanceStatus.setChipBackgroundColor(ColorStateList.valueOf(Color.parseColor("#DCFCE7")));
            binding.chipAttendanceStatus.setTextColor(Color.parseColor("#15803D"));
            binding.btnScanQR.setText("Attendance Completed Today");
            binding.btnScanQR.setEnabled(false);
        } else {
            binding.chipAttendanceStatus.setChipBackgroundColor(ColorStateList.valueOf(Color.parseColor("#FEE2E2")));
            binding.chipAttendanceStatus.setTextColor(Color.parseColor("#B91C1C"));
            binding.btnScanQR.setText("Scan Attendance QR");
            binding.btnScanQR.setEnabled(true);
        }
    }

    private void resetAttendanceCard() {
        binding.tvCheckInTime.setText("--:--");
        binding.tvCheckOutTime.setText("--:--");
        binding.tvTodayHours.setText("0h 0m");
        binding.tvTodayWorkType.setVisibility(View.GONE);
        binding.chipAttendanceStatus.setText("NOT CHECKED IN");
        binding.chipAttendanceStatus.setChipBackgroundColor(ColorStateList.valueOf(Color.parseColor("#F3F4F6")));
        binding.chipAttendanceStatus.setTextColor(Color.parseColor("#4B5563"));
        binding.btnScanQR.setText("Scan Entry Attendance QR");
        binding.btnScanQR.setEnabled(true);
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        detachHomeListeners();
        binding = null;
    }
}
