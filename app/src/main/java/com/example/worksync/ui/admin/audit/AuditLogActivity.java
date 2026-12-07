package com.example.worksync.ui.admin.audit;

import android.os.Bundle;
import android.view.View;
import android.widget.Toast;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import com.example.worksync.data.model.AuditLog;
import com.example.worksync.databinding.ActivityAuditLogsBinding;
import com.example.worksync.utils.Constants;
import com.example.worksync.utils.WindowInsetsHelper;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.Query;
import java.util.ArrayList;
import java.util.List;

public class AuditLogActivity extends AppCompatActivity {

    private ActivityAuditLogsBinding binding;
    private AuditLogAdapter adapter;
    private FirebaseFirestore db;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityAuditLogsBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());
        WindowInsetsHelper.applySystemBarInsets(binding.getRoot(), binding.toolbarAudit);

        db = FirebaseFirestore.getInstance();

        setupToolbar();
        setupRecyclerView();

        loadAuditLogs();
    }

    private void setupToolbar() {
        binding.toolbarAudit.setNavigationOnClickListener(v -> finish());
    }

    private void setupRecyclerView() {
        adapter = new AuditLogAdapter();
        binding.rvAuditLogs.setLayoutManager(new LinearLayoutManager(this));
        binding.rvAuditLogs.setAdapter(adapter);
    }

    private void loadAuditLogs() {
        binding.progressBarAudit.setVisibility(View.VISIBLE);
        db.collection(Constants.COLLECTION_AUDIT_LOGS)
                .orderBy("timestamp", Query.Direction.DESCENDING)
                .limit(100)
                .get()
                .addOnSuccessListener(snapshots -> {
                    binding.progressBarAudit.setVisibility(View.GONE);
                    List<AuditLog> list = new ArrayList<>();
                    if (snapshots != null) {
                        list = snapshots.toObjects(AuditLog.class);
                    }

                    if (list.isEmpty()) {
                        binding.tvAuditEmpty.setText("No admin activity recorded yet.\nEnrolling students, editing attendance, approving leaves, calculating stipends, and reviewing work appear here automatically.");
                        binding.tvAuditEmpty.setVisibility(View.VISIBLE);
                        binding.rvAuditLogs.setVisibility(View.GONE);
                        adapter.submitList(null);
                    } else {
                        binding.tvAuditEmpty.setVisibility(View.GONE);
                        binding.rvAuditLogs.setVisibility(View.VISIBLE);
                        adapter.submitList(list);
                    }
                })
                .addOnFailureListener(e -> {
                    binding.progressBarAudit.setVisibility(View.GONE);
                    binding.rvAuditLogs.setVisibility(View.GONE);
                    binding.tvAuditEmpty.setText("Unable to load activity history: " + e.getMessage());
                    binding.tvAuditEmpty.setVisibility(View.VISIBLE);
                    Toast.makeText(this, "Error: " + e.getMessage(), Toast.LENGTH_SHORT).show();
                });
    }
}
