package com.example.worksync.ui.admin;

import android.content.Intent;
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
import com.example.worksync.databinding.FragmentInternManagementBinding;
import com.example.worksync.ui.admin.interns.AddInternActivity;
import com.example.worksync.ui.admin.interns.InternAdapter;
import com.example.worksync.ui.admin.interns.InternDetailActivity;
import com.example.worksync.ui.admin.interns.InternManagementViewModel;
import com.example.worksync.utils.Constants;

public class InternManagementFragment extends Fragment {

    private FragmentInternManagementBinding binding;
    private InternManagementViewModel viewModel;
    private InternAdapter adapter;
    private final java.util.List<com.example.worksync.data.model.Intern> allInterns = new java.util.ArrayList<>();
    private String searchQuery = "";

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        binding = FragmentInternManagementBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        viewModel = new ViewModelProvider(this).get(InternManagementViewModel.class);

        adapter = new InternAdapter(intern -> {
            Intent intent = new Intent(requireContext(), InternDetailActivity.class);
            intent.putExtra(Constants.EXTRA_INTERN_ID, intern.getInternId());
            startActivity(intent);
        });

        binding.rvInternDirectory.setLayoutManager(new LinearLayoutManager(requireContext()));
        binding.rvInternDirectory.setAdapter(adapter);

        binding.fabAddIntern.setOnClickListener(v -> {
            Intent intent = new Intent(requireContext(), AddInternActivity.class);
            startActivity(intent);
        });

        binding.etSearchInterns.addTextChangedListener(new android.text.TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                searchQuery = s != null ? s.toString().trim().toLowerCase(java.util.Locale.ENGLISH) : "";
                filterAndRenderInterns();
            }
            @Override
            public void afterTextChanged(android.text.Editable s) {}
        });

        observeViewModel();
    }

    @Override
    public void onResume() {
        super.onResume();
        viewModel.loadInterns();
    }

    private void observeViewModel() {
        viewModel.getInternListState().observe(getViewLifecycleOwner(), resource -> {
            if (resource == null) return;
            if (resource.isSuccess() && resource.getData() != null) {
                allInterns.clear();
                allInterns.addAll(resource.getData());
                filterAndRenderInterns();
            } else if (resource.isEmpty()) {
                allInterns.clear();
                filterAndRenderInterns();
            } else if (resource.isError()) {
                Toast.makeText(requireContext(), resource.getMessage(), Toast.LENGTH_SHORT).show();
            }
        });
    }

    private void filterAndRenderInterns() {
        if (binding == null) return;
        java.util.List<com.example.worksync.data.model.Intern> filtered = new java.util.ArrayList<>();
        for (com.example.worksync.data.model.Intern i : allInterns) {
            if (searchQuery.isEmpty()) {
                filtered.add(i);
            } else {
                String n = i.getFullName() != null ? i.getFullName().toLowerCase(java.util.Locale.ENGLISH) : "";
                String id = i.getInternId() != null ? i.getInternId().toLowerCase(java.util.Locale.ENGLISH) : "";
                String dept = i.getDepartmentName() != null ? i.getDepartmentName().toLowerCase(java.util.Locale.ENGLISH) : "";
                String email = i.getEmail() != null ? i.getEmail().toLowerCase(java.util.Locale.ENGLISH) : "";
                String secEmail = i.getSecondaryEmail() != null ? i.getSecondaryEmail().toLowerCase(java.util.Locale.ENGLISH) : "";
                if (n.contains(searchQuery) || id.contains(searchQuery) || dept.contains(searchQuery)
                        || email.contains(searchQuery) || secEmail.contains(searchQuery)) {
                    filtered.add(i);
                }
            }
        }
        if (filtered.isEmpty()) {
            binding.tvInternDirectoryEmpty.setVisibility(View.VISIBLE);
            binding.rvInternDirectory.setVisibility(View.GONE);
            adapter.submitList(null);
        } else {
            binding.tvInternDirectoryEmpty.setVisibility(View.GONE);
            binding.rvInternDirectory.setVisibility(View.VISIBLE);
            adapter.submitList(filtered);
        }
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        binding = null;
    }
}
