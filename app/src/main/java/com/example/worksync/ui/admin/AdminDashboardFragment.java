package com.example.worksync.ui.admin;

import android.content.Intent;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import com.example.worksync.data.model.AttendanceRecord;
import com.example.worksync.data.model.LeaveStatus;
import com.example.worksync.data.model.QRSessionAction;
import com.example.worksync.databinding.FragmentAdminDashboardBinding;
import com.example.worksync.ui.admin.payroll.PayrollManagementActivity;
import com.example.worksync.ui.admin.reports.ReportsActivity;
import com.example.worksync.utils.Constants;
import com.example.worksync.utils.DateTimeUtils;
import com.google.firebase.firestore.FirebaseFirestore;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.Locale;

public class AdminDashboardFragment extends Fragment {

    private FragmentAdminDashboardBinding binding;
    private FirebaseFirestore db;
    private final java.util.List<com.google.firebase.firestore.ListenerRegistration> dashboardListeners = new java.util.ArrayList<>();

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        binding = FragmentAdminDashboardBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        db = FirebaseFirestore.getInstance();

        setupActionButtons();
        attachRealtimeDashboardListeners();
    }

    @Override
    public void onResume() {
        super.onResume();
    }

    private void setupActionButtons() {
        binding.btnGenerateEntryQR.setOnClickListener(v -> {
            if (getActivity() instanceof AdminMainActivity) {
                ((AdminMainActivity) getActivity()).launchDynamicQR(QRSessionAction.ENTRY);
            }
        });

        binding.btnGenerateExitQR.setOnClickListener(v -> {
            if (getActivity() instanceof AdminMainActivity) {
                ((AdminMainActivity) getActivity()).launchDynamicQR(QRSessionAction.EXIT);
            }
        });

        binding.btnOpenPayrollManagement.setOnClickListener(v -> {
            startActivity(new Intent(requireContext(), PayrollManagementActivity.class));
        });

        binding.btnOpenReports.setOnClickListener(v -> {
            startActivity(new Intent(requireContext(), ReportsActivity.class));
        });

        binding.cardTotalInterns.setOnClickListener(v -> {
            if (getActivity() instanceof AdminMainActivity) {
                ((AdminMainActivity) getActivity()).loadFragment(new InternManagementFragment(), "Team Directory");
            }
        });

        binding.cardCheckedIn.setOnClickListener(v -> {
            if (getActivity() instanceof AdminMainActivity) {
                ((AdminMainActivity) getActivity()).loadFragment(LiveAttendanceFragment.newInstance(false), "Live Attendance");
            }
        });

        binding.cardPendingLeaves.setOnClickListener(v -> {
            if (getActivity() instanceof AdminMainActivity) {
                ((AdminMainActivity) getActivity()).loadFragment(new LeaveApprovalFragment(), "Leave Approvals");
            }
        });

        binding.cardTotalHours.setOnClickListener(v -> {
            if (getActivity() instanceof AdminMainActivity) {
                ((AdminMainActivity) getActivity()).loadFragment(LiveAttendanceFragment.newInstance(true), "Attendance History");
            }
        });
    }

    private void attachRealtimeDashboardListeners() {
        detachDashboardListeners();

        // 1. Live Total Enrolled Students
        dashboardListeners.add(db.collection(Constants.COLLECTION_INTERNS)
                .addSnapshotListener((snapshots, e) -> {
                    if (binding == null || snapshots == null) return;
                    binding.tvStatTotalInterns.setText(String.valueOf(snapshots.size()));
                }));

        // 2. Live Currently Checked In Today
        String today = DateTimeUtils.getTodayDateString();
        dashboardListeners.add(db.collection(Constants.COLLECTION_ATTENDANCE)
                .whereEqualTo("date", today)
                .addSnapshotListener((snapshots, e) -> {
                    if (binding == null || snapshots == null) return;
                    int active = 0;
                    for (AttendanceRecord r : snapshots.toObjects(AttendanceRecord.class)) {
                        if (com.example.worksync.data.model.AttendanceStatus.CHECKED_IN.name().equalsIgnoreCase(r.getStatus())) {
                            active++;
                        }
                    }
                    binding.tvStatCheckedIn.setText(String.valueOf(active));
                }));

        // 3. Live Pending Leave Requests
        dashboardListeners.add(db.collection(Constants.COLLECTION_LEAVE_REQUESTS)
                .whereEqualTo("status", LeaveStatus.PENDING.name())
                .addSnapshotListener((snapshots, e) -> {
                    if (binding == null || snapshots == null) return;
                    binding.tvStatPendingLeaves.setText(String.valueOf(snapshots.size()));
                }));

        // 4. Live Total Hours Logged this Month
        YearMonth currentYm = YearMonth.now(DateTimeUtils.DEFAULT_ZONE);
        String startMonth = currentYm.atDay(1).toString();
        String endMonth = currentYm.atEndOfMonth().toString();

        dashboardListeners.add(db.collection(Constants.COLLECTION_ATTENDANCE)
                .whereGreaterThanOrEqualTo("date", startMonth)
                .whereLessThanOrEqualTo("date", endMonth)
                .addSnapshotListener((snapshots, e) -> {
                    if (binding == null || snapshots == null) return;
                    double totalHours = 0.0;
                    for (AttendanceRecord record : snapshots.toObjects(AttendanceRecord.class)) {
                        totalHours += record.getTotalHours();
                    }
                    binding.tvStatTotalHours.setText(String.format(Locale.ENGLISH, "%.1fh", totalHours));
                }));
    }

    private void detachDashboardListeners() {
        for (com.google.firebase.firestore.ListenerRegistration reg : dashboardListeners) {
            if (reg != null) reg.remove();
        }
        dashboardListeners.clear();
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        detachDashboardListeners();
        binding = null;
    }
}
