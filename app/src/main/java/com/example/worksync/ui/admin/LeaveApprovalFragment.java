package com.example.worksync.ui.admin;

import android.os.Bundle;
import android.text.InputType;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.Toast;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;
import androidx.recyclerview.widget.LinearLayoutManager;
import com.example.worksync.data.model.LeaveRequest;
import com.example.worksync.data.model.LeaveStatus;
import com.example.worksync.databinding.FragmentLeaveApprovalBinding;
import com.example.worksync.ui.admin.leaves.AdminLeaveAdapter;
import com.example.worksync.ui.intern.leave.LeaveViewModel;
import com.example.worksync.utils.PreferenceManager;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

public class LeaveApprovalFragment extends Fragment implements AdminLeaveAdapter.OnLeaveActionListener {

    private FragmentLeaveApprovalBinding binding;
    private LeaveViewModel viewModel;
    private AdminLeaveAdapter adapter;
    private PreferenceManager preferenceManager;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        binding = FragmentLeaveApprovalBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    private boolean showingHistory = false;
    private final java.util.List<LeaveRequest> cachedAllLeaves = new java.util.ArrayList<>();

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        viewModel = new ViewModelProvider(this).get(LeaveViewModel.class);
        preferenceManager = new PreferenceManager(requireContext());

        setupRecyclerView();
        binding.chipLeavesPending.setOnClickListener(v -> {
            showingHistory = false;
            renderFilteredLeaves();
        });
        binding.chipLeavesHistory.setOnClickListener(v -> {
            showingHistory = true;
            renderFilteredLeaves();
        });

        observeViewModel();
        viewModel.startListeningToAdminLeaves();
    }

    @Override
    public void onResume() {
        super.onResume();
    }

    private void setupRecyclerView() {
        adapter = new AdminLeaveAdapter(this);
        binding.rvPendingLeaves.setLayoutManager(new LinearLayoutManager(requireContext()));
        binding.rvPendingLeaves.setAdapter(adapter);
    }

    private void observeViewModel() {
        viewModel.getAllAdminLeavesState().observe(getViewLifecycleOwner(), resource -> {
            if (resource == null) return;
            switch (resource.getStatus()) {
                case LOADING:
                    break;
                case SUCCESS:
                    cachedAllLeaves.clear();
                    if (resource.getData() != null) cachedAllLeaves.addAll(resource.getData());
                    renderFilteredLeaves();
                    break;
                case EMPTY:
                    cachedAllLeaves.clear();
                    renderFilteredLeaves();
                    break;
                case ERROR:
                    binding.tvLeavesEmpty.setVisibility(View.VISIBLE);
                    binding.rvPendingLeaves.setVisibility(View.GONE);
                    binding.tvLeavesEmpty.setText("Error loading leaves: " + resource.getMessage());
                    break;
            }
        });

        viewModel.getReviewLeaveState().observe(getViewLifecycleOwner(), resource -> {
            if (resource == null) return;
            switch (resource.getStatus()) {
                case LOADING:
                    break;
                case SUCCESS:
                    Toast.makeText(requireContext(), "Leave decision saved & synced to student.", Toast.LENGTH_SHORT).show();
                    viewModel.resetReviewState();
                    break;
                case ERROR:
                    Toast.makeText(requireContext(), "Error updating leave: " + resource.getMessage(), Toast.LENGTH_LONG).show();
                    viewModel.resetReviewState();
                    break;
            }
        });
    }

    private void renderFilteredLeaves() {
        if (binding == null) return;
        java.util.List<LeaveRequest> filtered = new java.util.ArrayList<>();
        for (LeaveRequest lr : cachedAllLeaves) {
            boolean isPending = lr.getLeaveStatus() == LeaveStatus.PENDING;
            if (!showingHistory && isPending) {
                filtered.add(lr);
            } else if (showingHistory && !isPending) {
                filtered.add(lr);
            }
        }
        if (filtered.isEmpty()) {
            binding.tvLeavesEmpty.setText(showingHistory
                    ? "No reviewed leave history yet."
                    : "No pending leave applications to review.");
            binding.tvLeavesEmpty.setVisibility(View.VISIBLE);
            binding.rvPendingLeaves.setVisibility(View.GONE);
            adapter.submitList(null);
        } else {
            binding.tvLeavesEmpty.setVisibility(View.GONE);
            binding.rvPendingLeaves.setVisibility(View.VISIBLE);
            adapter.submitList(filtered);
        }
    }

    @Override
    public void onApprove(@NonNull LeaveRequest request) {
        final EditText input = new EditText(requireContext());
        input.setHint("Approval remarks (optional)");
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);

        FrameLayout container = new FrameLayout(requireContext());
        FrameLayout.LayoutParams params = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        params.leftMargin = 48;
        params.rightMargin = 48;
        params.topMargin = 16;
        params.bottomMargin = 16;
        input.setLayoutParams(params);
        container.addView(input);

        new MaterialAlertDialogBuilder(requireContext())
                .setTitle("Approve Leave Request")
                .setMessage("Approve " + request.getTotalDays() + " day(s) leave for " + request.getInternId() + "?")
                .setView(container)
                .setPositiveButton("Approve", (dialog, which) -> {
                    String remarks = input.getText() != null ? input.getText().toString().trim() : "";
                    String adminUid = preferenceManager.getUid();
                    if (adminUid == null) adminUid = "ADMIN";
                    viewModel.reviewLeave(request.getRequestId(), LeaveStatus.APPROVED, remarks, adminUid);
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    @Override
    public void onReject(@NonNull LeaveRequest request) {
        final EditText input = new EditText(requireContext());
        input.setHint("Reason for rejection (mandatory)");
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);

        FrameLayout container = new FrameLayout(requireContext());
        FrameLayout.LayoutParams params = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        params.leftMargin = 48;
        params.rightMargin = 48;
        params.topMargin = 16;
        params.bottomMargin = 16;
        input.setLayoutParams(params);
        container.addView(input);

        androidx.appcompat.app.AlertDialog dialog = new MaterialAlertDialogBuilder(requireContext())
                .setTitle("Reject Leave Request")
                .setMessage("Reject leave application for " + request.getInternId() + "?")
                .setView(container)
                .setPositiveButton("Reject", null)
                .setNegativeButton("Cancel", null)
                .create();
        dialog.setOnShowListener(d -> dialog.getButton(androidx.appcompat.app.AlertDialog.BUTTON_POSITIVE)
                .setOnClickListener(v -> {
                    String remarks = input.getText() != null ? input.getText().toString().trim() : "";
                    if (remarks.isEmpty()) {
                        input.setError("Rejection reason is mandatory.");
                        input.requestFocus();
                        return;
                    }
                    String adminUid = preferenceManager.getUid();
                    if (adminUid == null) adminUid = "ADMIN";
                    viewModel.reviewLeave(request.getRequestId(), LeaveStatus.REJECTED, remarks, adminUid);
                    dialog.dismiss();
                }));
        dialog.show();
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        binding = null;
    }
}
