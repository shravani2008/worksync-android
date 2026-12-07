package com.example.worksync.ui.intern;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Toast;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;
import androidx.recyclerview.widget.LinearLayoutManager;
import com.example.worksync.data.model.Intern;
import com.example.worksync.data.repository.InternRepository;
import com.example.worksync.databinding.FragmentLeaveManagementBinding;
import com.example.worksync.ui.intern.leave.ApplyLeaveBottomSheetFragment;
import com.example.worksync.ui.intern.leave.LeaveRequestAdapter;
import com.example.worksync.ui.intern.leave.LeaveViewModel;
import com.example.worksync.utils.PreferenceManager;

public class LeaveManagementFragment extends Fragment {

    private FragmentLeaveManagementBinding binding;
    private LeaveViewModel viewModel;
    private LeaveRequestAdapter adapter;
    private PreferenceManager preferenceManager;
    private com.google.firebase.firestore.ListenerRegistration internBalanceListener;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        binding = FragmentLeaveManagementBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        viewModel = new ViewModelProvider(requireActivity()).get(LeaveViewModel.class);
        preferenceManager = new PreferenceManager(requireContext());

        adapter = new LeaveRequestAdapter(request -> confirmCancellation(request.getRequestId()));

        binding.rvLeaveRequests.setLayoutManager(new LinearLayoutManager(requireContext()));
        binding.rvLeaveRequests.setAdapter(adapter);

        View.OnClickListener openApplySheet = v -> {
            ApplyLeaveBottomSheetFragment bottomSheet = new ApplyLeaveBottomSheetFragment();
            bottomSheet.show(getChildFragmentManager(), "ApplyLeaveBottomSheet");
        };

        binding.fabApplyLeave.setOnClickListener(openApplySheet);
        binding.btnApplyLeaveHeader.setOnClickListener(openApplySheet);
        binding.btnApplyLeaveEmpty.setOnClickListener(openApplySheet);

        observeViewModel();
        startLiveLeaveSync();
    }

    private void startLiveLeaveSync() {
        String internId = preferenceManager.getInternId();
        if (internId != null && !internId.isEmpty()) {
            viewModel.startListeningToInternLeaves(internId);

            if (internBalanceListener != null) {
                internBalanceListener.remove();
            }
            internBalanceListener = com.google.firebase.firestore.FirebaseFirestore.getInstance()
                    .collection(com.example.worksync.utils.Constants.COLLECTION_INTERNS)
                    .document(internId)
                    .addSnapshotListener((doc, error) -> {
                        if (binding == null || doc == null || !doc.exists()) return;
                        Intern intern = doc.toObject(Intern.class);
                        if (intern != null) {
                            binding.tvEmergencyLeaveBalance.setText(intern.getEmergencyLeaveBalance() + " Days");
                        }
                    });
        }
    }

    private void confirmCancellation(String requestId) {
        new AlertDialog.Builder(requireContext())
                .setTitle("Cancel Leave Request")
                .setMessage("Are you sure you want to cancel this pending leave application?")
                .setPositiveButton("Yes, Cancel", (dialog, which) -> {
                    String internId = preferenceManager.getInternId();
                    if (internId != null) {
                        viewModel.cancelLeaveRequest(requestId, internId);
                    }
                })
                .setNegativeButton("No", null)
                .show();
    }

    private void observeViewModel() {
        viewModel.getInternLeavesState().observe(getViewLifecycleOwner(), resource -> {
            if (resource == null) return;
            if (resource.isSuccess() && resource.getData() != null && !resource.getData().isEmpty()) {
                binding.layoutLeaveEmpty.setVisibility(View.GONE);
                binding.rvLeaveRequests.setVisibility(View.VISIBLE);
                adapter.submitList(resource.getData());
            } else if (resource.isEmpty()) {
                binding.layoutLeaveEmpty.setVisibility(View.VISIBLE);
                binding.rvLeaveRequests.setVisibility(View.GONE);
                adapter.submitList(null);
            } else if (resource.isError()) {
                binding.layoutLeaveEmpty.setVisibility(View.VISIBLE);
                Toast.makeText(requireContext(), resource.getMessage(), Toast.LENGTH_SHORT).show();
            }
        });

        viewModel.getCancelLeaveState().observe(getViewLifecycleOwner(), resource -> {
            if (resource == null) return;
            if (resource.isSuccess()) {
                Toast.makeText(requireContext(), "Leave application cancelled.", Toast.LENGTH_SHORT).show();
            } else if (resource.isError()) {
                Toast.makeText(requireContext(), resource.getMessage(), Toast.LENGTH_SHORT).show();
            }
        });
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        if (internBalanceListener != null) {
            internBalanceListener.remove();
            internBalanceListener = null;
        }
        binding = null;
    }
}
