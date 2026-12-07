package com.example.worksync.ui.admin.holidays;

import android.app.DatePickerDialog;
import android.os.Bundle;
import android.view.View;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.Toast;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import com.example.worksync.data.model.Holiday;
import com.example.worksync.databinding.ActivityHolidayManagementBinding;
import com.example.worksync.utils.Constants;
import com.example.worksync.utils.WindowInsetsHelper;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.firebase.firestore.FirebaseFirestore;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;
import java.util.Locale;

public class HolidayManagementActivity extends AppCompatActivity implements HolidayAdapter.OnHolidayClickListener {

    private ActivityHolidayManagementBinding binding;
    private HolidayAdapter adapter;
    private FirebaseFirestore db;
    private com.google.firebase.firestore.ListenerRegistration holidayListener;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityHolidayManagementBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());
        WindowInsetsHelper.applySystemBarInsets(binding.getRoot(), binding.toolbarHolidays);

        db = FirebaseFirestore.getInstance();

        setupToolbar();
        setupRecyclerView();
        setupFab();

        loadHolidays();
    }

    private void setupToolbar() {
        binding.toolbarHolidays.setNavigationOnClickListener(v -> finish());
    }

    private void setupRecyclerView() {
        adapter = new HolidayAdapter(this);
        binding.rvHolidays.setLayoutManager(new LinearLayoutManager(this));
        binding.rvHolidays.setAdapter(adapter);
    }

    private void setupFab() {
        binding.fabAddHoliday.setOnClickListener(v -> showAddHolidayDialog());
    }

    private void loadHolidays() {
        binding.progressBarHolidays.setVisibility(View.VISIBLE);
        if (holidayListener != null) holidayListener.remove();
        holidayListener = db.collection(Constants.COLLECTION_HOLIDAYS)
                .addSnapshotListener((snapshots, e) -> {
                    binding.progressBarHolidays.setVisibility(View.GONE);
                    if (e != null) {
                        Toast.makeText(this, "Error: " + e.getMessage(), Toast.LENGTH_SHORT).show();
                        return;
                    }
                    List<Holiday> list = new ArrayList<>();
                    if (snapshots != null) {
                        for (com.google.firebase.firestore.DocumentSnapshot doc : snapshots.getDocuments()) {
                            Holiday h = doc.toObject(Holiday.class);
                            if (h != null) {
                                if (h.getHolidayId() == null || h.getHolidayId().isEmpty()) {
                                    h.setHolidayId(doc.getId());
                                }
                                list.add(h);
                            }
                        }
                    }
                    list.sort((h1, h2) -> {
                        String d1 = h1.getDate() != null ? h1.getDate() : "";
                        String d2 = h2.getDate() != null ? h2.getDate() : "";
                        return d1.compareTo(d2);
                    });

                    if (list.isEmpty()) {
                        binding.tvHolidaysEmpty.setVisibility(View.VISIBLE);
                        binding.rvHolidays.setVisibility(View.GONE);
                        adapter.submitList(null);
                    } else {
                        binding.tvHolidaysEmpty.setVisibility(View.GONE);
                        binding.rvHolidays.setVisibility(View.VISIBLE);
                        adapter.submitList(list);
                    }
                });
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (holidayListener != null) {
            holidayListener.remove();
        }
    }

    private void showAddHolidayDialog() {
        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setPadding(60, 20, 60, 10);

        final EditText etName = new EditText(this);
        etName.setHint("Holiday Name (e.g. Independence Day)");
        layout.addView(etName);

        final EditText etDate = new EditText(this);
        etDate.setHint("Tap to Select Date (YYYY-MM-DD)");
        etDate.setFocusable(false);
        etDate.setClickable(true);
        layout.addView(etDate);

        final CheckBox cbOptional = new CheckBox(this);
        cbOptional.setText("Optional / Restricted Holiday");
        layout.addView(cbOptional);

        final Calendar cal = Calendar.getInstance();
        etDate.setOnClickListener(v -> {
            new DatePickerDialog(this, (view, year, month, dayOfMonth) -> {
                String selectedDate = String.format(Locale.ENGLISH, "%04d-%02d-%02d", year, month + 1, dayOfMonth);
                etDate.setText(selectedDate);
                etDate.setError(null);
            }, cal.get(Calendar.YEAR), cal.get(Calendar.MONTH), cal.get(Calendar.DAY_OF_MONTH)).show();
        });

        androidx.appcompat.app.AlertDialog dialog = new MaterialAlertDialogBuilder(this)
                .setTitle("Add Official Company Holiday")
                .setView(layout)
                .setPositiveButton("Add", null)
                .setNegativeButton("Cancel", null)
                .create();
        dialog.setOnShowListener(d -> dialog.getButton(androidx.appcompat.app.AlertDialog.BUTTON_POSITIVE)
                .setOnClickListener(v -> {
                    String name = etName.getText() != null ? etName.getText().toString().trim() : "";
                    String date = etDate.getText() != null ? etDate.getText().toString().trim() : "";
                    boolean isOptional = cbOptional.isChecked();

                    if (name.isEmpty()) {
                        etName.setError("Holiday name is required");
                        etName.requestFocus();
                        return;
                    }
                    if (date.isEmpty()) {
                        etDate.setError("Tap here to pick a date");
                        Toast.makeText(this, "Please select a holiday date.", Toast.LENGTH_SHORT).show();
                        return;
                    }

                    Holiday holiday = new Holiday(date, name, date, isOptional);
                    db.collection(Constants.COLLECTION_HOLIDAYS).document(date)
                            .set(holiday)
                            .addOnSuccessListener(aVoid -> {
                                com.example.worksync.utils.AuditLogger.logAdminAction(
                                        "ADMIN", "HOLIDAY_ADDED", "HOLIDAY", date,
                                        "Added holiday '" + name + "' on " + date);
                                Toast.makeText(this, "Holiday added successfully.", Toast.LENGTH_SHORT).show();
                                dialog.dismiss();
                            })
                            .addOnFailureListener(err -> Toast.makeText(this, "Failed: " + err.getMessage(), Toast.LENGTH_SHORT).show());
                }));
        dialog.show();
    }

    @Override
    public void onDeleteClick(@NonNull Holiday holiday) {
        new MaterialAlertDialogBuilder(this)
                .setTitle("Delete Holiday")
                .setMessage("Remove " + holiday.getName() + " (" + holiday.getDate() + ") from company calendar?")
                .setPositiveButton("Delete", (dialog, which) -> {
                    db.collection(Constants.COLLECTION_HOLIDAYS).document(holiday.getHolidayId())
                            .delete()
                            .addOnSuccessListener(aVoid -> {
                                com.example.worksync.utils.AuditLogger.logAdminAction(
                                        "ADMIN", "HOLIDAY_DELETED", "HOLIDAY", holiday.getHolidayId(),
                                        "Deleted holiday '" + holiday.getName() + "' (" + holiday.getDate() + ")");
                                Toast.makeText(this, "Holiday deleted.", Toast.LENGTH_SHORT).show();
                                loadHolidays();
                            })
                            .addOnFailureListener(e -> Toast.makeText(this, "Failed: " + e.getMessage(), Toast.LENGTH_SHORT).show());
                })
                .setNegativeButton("Cancel", null)
                .show();
    }
}
