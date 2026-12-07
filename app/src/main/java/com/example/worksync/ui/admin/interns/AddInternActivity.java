package com.example.worksync.ui.admin.interns;

import android.app.DatePickerDialog;
import android.os.Bundle;
import android.util.Patterns;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.Toast;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.lifecycle.ViewModelProvider;
import com.example.worksync.data.model.Department;
import com.example.worksync.data.model.Intern;
import com.example.worksync.data.model.InternStatus;
import com.example.worksync.databinding.ActivityAddInternBinding;
import com.example.worksync.utils.Constants;
import com.example.worksync.utils.DateTimeUtils;
import com.example.worksync.utils.PreferenceManager;
import com.example.worksync.utils.WindowInsetsHelper;
import com.google.firebase.Timestamp;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;
import java.util.Locale;

public class AddInternActivity extends AppCompatActivity {

    private ActivityAddInternBinding binding;
    private InternManagementViewModel viewModel;
    private PreferenceManager preferenceManager;

    private Timestamp selectedJoiningDate;
    private Timestamp selectedStartDate;
    private Timestamp selectedEndDate;
    private Department selectedDepartment;
    private boolean isOtherDepartmentSelected = false;
    private final List<Department> departmentList = new ArrayList<>();
    private boolean isEditMode = false;
    private String editInternId;
    private Intern editingIntern;
    private InternStatus selectedStatus = InternStatus.ACTIVE;

    private final DateTimeFormatter displayFormatter = DateTimeFormatter.ofPattern("dd MMM yyyy", Locale.ENGLISH);

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityAddInternBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());
        WindowInsetsHelper.applySystemBarInsets(binding.getRoot(), binding.toolbarAddIntern);

        viewModel = new ViewModelProvider(this).get(InternManagementViewModel.class);
        preferenceManager = new PreferenceManager(this);

        editInternId = getIntent().getStringExtra(Constants.EXTRA_INTERN_ID);
        isEditMode = editInternId != null && !editInternId.trim().isEmpty();

        initToolbar();
        initDatePickers();
        initStatusDropdown();
        initListeners();
        observeViewModel();

        if (isEditMode) {
            binding.toolbarAddIntern.setTitle("Edit Student Details");
            binding.btnSaveIntern.setText("Save Changes");
            binding.btnGenerateId.setVisibility(View.GONE);
            binding.tilInternStatus.setVisibility(View.VISIBLE);
            binding.layoutAddInternLoading.setVisibility(View.VISIBLE);
            viewModel.loadDepartments();
            loadExistingIntern(editInternId.trim());
        } else {
            // Automatically generate ID, fetch departments, and default Today's Joining & Start Date
            LocalDate today = LocalDate.now(DateTimeUtils.DEFAULT_ZONE);
            Timestamp todayTs = DateTimeUtils.fromLocalDate(today);
            selectedJoiningDate = todayTs;
            selectedStartDate = todayTs;
            binding.etJoiningDate.setText(today.format(displayFormatter));
            binding.etStartDate.setText(today.format(displayFormatter));
            if (binding.etHourlyRate.getText() == null || binding.etHourlyRate.getText().toString().trim().isEmpty()) {
                binding.etHourlyRate.setText("70");
            }

            viewModel.generateEnrollmentId();
            viewModel.loadDepartments();
        }
    }

    private void loadExistingIntern(String internId) {
        new com.example.worksync.data.repository.InternRepository().getInternById(internId,
                new com.example.worksync.data.repository.InternRepository.RepositoryCallback<Intern>() {
                    @Override
                    public void onSuccess(Intern intern) {
                        binding.layoutAddInternLoading.setVisibility(View.GONE);
                        editingIntern = intern;
                        populateEditForm(intern);
                    }

                    @Override
                    public void onError(String errorMessage) {
                        binding.layoutAddInternLoading.setVisibility(View.GONE);
                        Toast.makeText(AddInternActivity.this, errorMessage, Toast.LENGTH_SHORT).show();
                        finish();
                    }
                });
    }

    private void populateEditForm(Intern intern) {
        binding.etFullName.setText(intern.getFullName());
        binding.etEmail.setText(intern.getEmail());
        String secEmail = intern.getSecondaryEmail() != null ? intern.getSecondaryEmail().trim() : "";
        if (!secEmail.isEmpty()) {
            binding.tilSecondaryEmail.setVisibility(View.VISIBLE);
            binding.etSecondaryEmail.setText(secEmail);
            binding.btnToggleSecondaryEmail.setText("Remove Alternate Email");
        }
        binding.etMobile.setText(intern.getMobileNumber());
        binding.etEnrollmentId.setText(intern.getInternId());
        binding.etHourlyRate.setText(String.valueOf(intern.getHourlyRate()));

        if (intern.getJoiningDate() != null) {
            selectedJoiningDate = intern.getJoiningDate();
            binding.etJoiningDate.setText(DateTimeUtils.toLocalDate(selectedJoiningDate).format(displayFormatter));
        }
        if (intern.getStartDate() != null) {
            selectedStartDate = intern.getStartDate();
            binding.etStartDate.setText(DateTimeUtils.toLocalDate(selectedStartDate).format(displayFormatter));
        }
        if (intern.getEndDate() != null) {
            selectedEndDate = intern.getEndDate();
            binding.etEndDate.setText(DateTimeUtils.toLocalDate(selectedEndDate).format(displayFormatter));
        }
        calculateAndDisplayDuration();

        selectedStatus = intern.getInternStatus();
        binding.actvInternStatus.setText(selectedStatus.name(), false);

        selectMatchingDepartment(intern);
    }

    private void selectMatchingDepartment(Intern intern) {
        if (intern == null || departmentList.isEmpty()) return;
        for (Department dept : departmentList) {
            if ((intern.getDepartmentId() != null && intern.getDepartmentId().equals(dept.getDepartmentId()))
                    || (intern.getDepartmentName() != null && intern.getDepartmentName().equalsIgnoreCase(dept.getName()))) {
                selectedDepartment = dept;
                isOtherDepartmentSelected = false;
                binding.tilCustomDepartment.setVisibility(View.GONE);
                binding.actvDepartment.setText(dept.getName(), false);
                return;
            }
        }
        if (intern.getDepartmentName() != null && !intern.getDepartmentName().trim().isEmpty()) {
            isOtherDepartmentSelected = true;
            selectedDepartment = null;
            binding.actvDepartment.setText("Other", false);
            binding.tilCustomDepartment.setVisibility(View.VISIBLE);
            binding.etCustomDepartment.setText(intern.getDepartmentName().trim());
        }
    }

    private void initStatusDropdown() {
        String[] statuses = {
                InternStatus.ACTIVE.name(),
                InternStatus.INACTIVE.name(),
                InternStatus.COMPLETED.name(),
                InternStatus.SUSPENDED.name()
        };
        ArrayAdapter<String> statusAdapter = new ArrayAdapter<>(this, android.R.layout.simple_dropdown_item_1line, statuses);
        binding.actvInternStatus.setAdapter(statusAdapter);
        binding.actvInternStatus.setText(selectedStatus.name(), false);
        binding.actvInternStatus.setOnItemClickListener((parent, view, position, id) ->
                selectedStatus = InternStatus.fromString(statuses[position]));
    }

    private void initToolbar() {
        binding.toolbarAddIntern.setNavigationOnClickListener(v -> finish());
    }

    private void initDatePickers() {
        binding.etJoiningDate.setOnClickListener(v -> showDatePicker((date, timestamp) -> {
            selectedJoiningDate = timestamp;
            binding.etJoiningDate.setText(date.format(displayFormatter));
        }));

        binding.etStartDate.setOnClickListener(v -> showDatePicker((date, timestamp) -> {
            selectedStartDate = timestamp;
            binding.etStartDate.setText(date.format(displayFormatter));
            calculateAndDisplayDuration();
        }));

        binding.etEndDate.setOnClickListener(v -> showDatePicker((date, timestamp) -> {
            selectedEndDate = timestamp;
            binding.etEndDate.setText(date.format(displayFormatter));
            calculateAndDisplayDuration();
        }));
    }

    private interface DateSelectedListener {
        void onDateSelected(LocalDate localDate, Timestamp timestamp);
    }

    private void showDatePicker(DateSelectedListener listener) {
        Calendar calendar = Calendar.getInstance();
        DatePickerDialog dialog = new DatePickerDialog(
                this,
                (view, year, month, dayOfMonth) -> {
                    LocalDate localDate = LocalDate.of(year, month + 1, dayOfMonth);
                    Timestamp timestamp = DateTimeUtils.fromLocalDate(localDate);
                    listener.onDateSelected(localDate, timestamp);
                },
                calendar.get(Calendar.YEAR),
                calendar.get(Calendar.MONTH),
                calendar.get(Calendar.DAY_OF_MONTH)
        );
        dialog.show();
    }

    private void calculateAndDisplayDuration() {
        if (selectedStartDate != null && selectedEndDate != null) {
            int months = DateTimeUtils.calculateMonthsBetween(selectedStartDate, selectedEndDate);
            if (months <= 0) {
                binding.tvCalculatedDuration.setText("Internship Duration: Less than 1 month");
            } else {
                binding.tvCalculatedDuration.setText("Internship Duration: " + months + " Months");
            }
        }
    }

    private void initListeners() {
        binding.btnGenerateId.setOnClickListener(v -> viewModel.generateEnrollmentId());
        binding.btnToggleSecondaryEmail.setOnClickListener(v -> {
            if (binding.tilSecondaryEmail.getVisibility() == View.VISIBLE) {
                binding.etSecondaryEmail.setText("");
                binding.tilSecondaryEmail.setError(null);
                binding.tilSecondaryEmail.setVisibility(View.GONE);
                binding.btnToggleSecondaryEmail.setText("+1 Add Alternate Email (Optional)");
            } else {
                binding.tilSecondaryEmail.setVisibility(View.VISIBLE);
                binding.etSecondaryEmail.requestFocus();
                binding.btnToggleSecondaryEmail.setText("Remove Alternate Email");
            }
        });
        binding.btnSaveIntern.setOnClickListener(v -> submitForm());
    }

    private void observeViewModel() {
        viewModel.getGeneratedIdState().observe(this, resource -> {
            if (resource == null) return;
            if (resource.isSuccess() && resource.getData() != null) {
                binding.etEnrollmentId.setText(resource.getData());
            } else if (resource.isError()) {
                Toast.makeText(this, "Could not generate ID: " + resource.getMessage(), Toast.LENGTH_SHORT).show();
            }
        });

        viewModel.getDepartmentListState().observe(this, resource -> {
            if (resource == null) return;
            if (resource.isSuccess() && resource.getData() != null) {
                departmentList.clear();
                departmentList.addAll(resource.getData());

                List<String> names = new ArrayList<>();
                for (Department d : departmentList) {
                    names.add(d.getName());
                }
                names.add("Other");

                ArrayAdapter<String> adapter = new ArrayAdapter<>(this, android.R.layout.simple_dropdown_item_1line, names);
                binding.actvDepartment.setAdapter(adapter);
                if (isEditMode && editingIntern != null) {
                    selectMatchingDepartment(editingIntern);
                } else if (selectedDepartment == null && !isOtherDepartmentSelected && !departmentList.isEmpty()) {
                    selectedDepartment = departmentList.get(0);
                    binding.actvDepartment.setText(selectedDepartment.getName(), false);
                }
                binding.actvDepartment.setOnItemClickListener((parent, view, position, id) -> {
                    if (position >= departmentList.size()) {
                        isOtherDepartmentSelected = true;
                        selectedDepartment = null;
                        binding.tilCustomDepartment.setVisibility(View.VISIBLE);
                        binding.etCustomDepartment.requestFocus();
                    } else {
                        isOtherDepartmentSelected = false;
                        selectedDepartment = departmentList.get(position);
                        binding.tilCustomDepartment.setError(null);
                        binding.tilCustomDepartment.setVisibility(View.GONE);
                    }
                });
            }
        });

        viewModel.getSaveInternState().observe(this, resource -> {
            if (resource == null) return;
            if (resource.isLoading()) {
                binding.layoutAddInternLoading.setVisibility(View.VISIBLE);
            } else if (resource.isSuccess()) {
                binding.layoutAddInternLoading.setVisibility(View.GONE);
                Toast.makeText(this, isEditMode ? "Student details updated successfully!" : "Intern enrolled successfully!", Toast.LENGTH_LONG).show();
                finish();
            } else if (resource.isError()) {
                binding.layoutAddInternLoading.setVisibility(View.GONE);
                new AlertDialog.Builder(this)
                        .setTitle(isEditMode ? "Update Error" : "Enrollment Error")
                        .setMessage(resource.getMessage())
                        .setPositiveButton("OK", null)
                        .show();
            }
        });
    }

    private void submitForm() {
        String fullName = binding.etFullName.getText() != null ? binding.etFullName.getText().toString().trim() : "";
        String email = binding.etEmail.getText() != null ? binding.etEmail.getText().toString().trim() : "";
        String secondaryEmail = (binding.tilSecondaryEmail.getVisibility() == View.VISIBLE && binding.etSecondaryEmail.getText() != null)
                ? binding.etSecondaryEmail.getText().toString().trim()
                : "";
        String mobile = binding.etMobile.getText() != null ? binding.etMobile.getText().toString().trim() : "";
        String enrollmentId = binding.etEnrollmentId.getText() != null ? binding.etEnrollmentId.getText().toString().trim() : "";
        String rateStr = binding.etHourlyRate.getText() != null ? binding.etHourlyRate.getText().toString().trim() : "70.0";

        // Validations
        if (fullName.isEmpty()) {
            binding.tilFullName.setError("Full name is required");
            binding.etFullName.requestFocus();
            return;
        } else {
            binding.tilFullName.setError(null);
        }

        if (email.isEmpty() || !Patterns.EMAIL_ADDRESS.matcher(email).matches()) {
            binding.tilEmail.setError("Valid primary email address is required");
            binding.etEmail.requestFocus();
            return;
        } else {
            binding.tilEmail.setError(null);
        }

        if (!secondaryEmail.isEmpty()) {
            if (!Patterns.EMAIL_ADDRESS.matcher(secondaryEmail).matches()) {
                binding.tilSecondaryEmail.setError("Enter a valid alternate email address");
                binding.etSecondaryEmail.requestFocus();
                return;
            }
            if (secondaryEmail.equalsIgnoreCase(email)) {
                binding.tilSecondaryEmail.setError("Alternate email must be different from primary email");
                binding.etSecondaryEmail.requestFocus();
                return;
            }
        }
        binding.tilSecondaryEmail.setError(null);

        String mobileDigits = mobile.replaceAll("[^0-9]", "");
        if (mobileDigits.length() < 10) {
            binding.tilMobile.setError("Valid 10-digit mobile number is required");
            binding.etMobile.requestFocus();
            return;
        } else {
            binding.tilMobile.setError(null);
        }

        if (enrollmentId.isEmpty()) {
            binding.tilEnrollmentId.setError("Enrollment ID is required");
            binding.etEnrollmentId.requestFocus();
            return;
        } else {
            binding.tilEnrollmentId.setError(null);
        }

        if (!isOtherDepartmentSelected && selectedDepartment == null) {
            binding.tilDepartment.setError("Please select a team/department");
            binding.actvDepartment.requestFocus();
            return;
        } else {
            binding.tilDepartment.setError(null);
        }

        String finalDepartmentId;
        String finalDepartmentName;
        if (isOtherDepartmentSelected) {
            String customDept = binding.etCustomDepartment.getText() != null
                    ? binding.etCustomDepartment.getText().toString().trim()
                    : "";
            if (customDept.isEmpty()) {
                binding.tilCustomDepartment.setError("Please enter department / field name");
                binding.etCustomDepartment.requestFocus();
                return;
            }
            binding.tilCustomDepartment.setError(null);
            finalDepartmentId = "dept_other";
            finalDepartmentName = customDept;
        } else {
            finalDepartmentId = selectedDepartment.getDepartmentId();
            finalDepartmentName = selectedDepartment.getName();
        }

        if (selectedJoiningDate == null) {
            binding.tilJoiningDate.setError("Please select joining date");
            binding.etJoiningDate.requestFocus();
            return;
        } else {
            binding.tilJoiningDate.setError(null);
        }

        if (selectedStartDate == null) {
            binding.tilStartDate.setError("Please select start date");
            binding.etStartDate.requestFocus();
            return;
        } else {
            binding.tilStartDate.setError(null);
        }

        if (selectedEndDate == null) {
            binding.tilEndDate.setError("Please select end date");
            Toast.makeText(this, "Please select an Internship End Date.", Toast.LENGTH_SHORT).show();
            binding.etEndDate.requestFocus();
            return;
        } else {
            binding.tilEndDate.setError(null);
        }

        if (selectedStartDate.compareTo(selectedEndDate) >= 0) {
            binding.tilEndDate.setError("End date must be after start date");
            binding.etEndDate.requestFocus();
            return;
        } else {
            binding.tilEndDate.setError(null);
        }

        double hourlyRate = (isEditMode && editingIntern != null && editingIntern.getHourlyRate() > 0)
                ? editingIntern.getHourlyRate()
                : Constants.DEFAULT_HOURLY_RATE;

        Intern intern = (isEditMode && editingIntern != null) ? editingIntern : new Intern();
        intern.setInternId(enrollmentId);
        intern.setFullName(fullName);
        intern.setEmail(email.toLowerCase(Locale.ENGLISH));
        intern.setSecondaryEmail(secondaryEmail.isEmpty() ? "" : secondaryEmail.toLowerCase(Locale.ENGLISH));
        intern.setMobileNumber(mobile);
        intern.setDepartmentId(finalDepartmentId);
        intern.setDepartmentName(finalDepartmentName);
        intern.setJoiningDate(selectedJoiningDate);
        intern.setStartDate(selectedStartDate);
        intern.setEndDate(selectedEndDate);
        intern.setDurationMonths(Math.max(1, DateTimeUtils.calculateMonthsBetween(selectedStartDate, selectedEndDate)));
        intern.setHourlyRate(hourlyRate);
        intern.setStatus(isEditMode ? selectedStatus.name() : InternStatus.ACTIVE.name());

        String adminUid = preferenceManager.getUid();
        viewModel.saveIntern(intern, !isEditMode, adminUid != null ? adminUid : "ADMIN");
    }
}
