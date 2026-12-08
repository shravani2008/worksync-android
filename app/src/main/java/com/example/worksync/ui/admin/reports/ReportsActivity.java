package com.example.worksync.ui.admin.reports;

import android.os.Bundle;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import com.example.worksync.R;
import com.example.worksync.data.model.AttendanceRecord;
import com.example.worksync.data.model.PayrollRecord;
import com.example.worksync.databinding.ActivityReportsBinding;
import com.example.worksync.utils.Constants;
import com.example.worksync.utils.CsvExporter;
import com.example.worksync.utils.DateTimeUtils;
import com.example.worksync.utils.PdfGenerator;
import com.example.worksync.utils.WindowInsetsHelper;
import com.example.worksync.utils.XlsxExporter;
import com.google.firebase.firestore.FirebaseFirestore;
import java.time.YearMonth;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

public class ReportsActivity extends AppCompatActivity {

    private ActivityReportsBinding binding;
    private FirebaseFirestore db;
    private YearMonth currentYm;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityReportsBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());
        WindowInsetsHelper.applySystemBarInsets(binding.getRoot(), binding.toolbarReports);

        db = FirebaseFirestore.getInstance();
        currentYm = YearMonth.now(DateTimeUtils.DEFAULT_ZONE);

        setupToolbar();
        setupPeriodNavigation();
        setupActions();

        updateRecordCount();
    }

    private void setupToolbar() {
        binding.toolbarReports.setNavigationOnClickListener(v -> finish());
    }

    private void setupPeriodNavigation() {
        updateMonthDisplay();

        binding.btnReportsPrevMonth.setOnClickListener(v -> {
            currentYm = currentYm.minusMonths(1);
            updateMonthDisplay();
            updateRecordCount();
        });

        binding.btnReportsNextMonth.setOnClickListener(v -> {
            currentYm = currentYm.plusMonths(1);
            updateMonthDisplay();
            updateRecordCount();
        });

        binding.rgReportType.setOnCheckedChangeListener((group, checkedId) -> updateRecordCount());
    }

    private void updateMonthDisplay() {
        String monthName = DateTimeUtils.getMonthName(currentYm.getMonthValue());
        binding.tvReportsSelectedMonth.setText(String.format(Locale.ENGLISH, "%s %d", monthName, currentYm.getYear()));
    }

    private void updateRecordCount() {
        boolean isAttendance = binding.rbReportAttendance.isChecked();
        binding.tvReportSummaryRecords.setText("Checking available records...");

        if (isAttendance) {
            binding.cardDeptHoursChart.setVisibility(View.GONE);
            String startMonth = currentYm.atDay(1).toString();
            String endMonth = currentYm.atEndOfMonth().toString();

            db.collection(Constants.COLLECTION_ATTENDANCE)
                    .whereGreaterThanOrEqualTo("date", startMonth)
                    .whereLessThanOrEqualTo("date", endMonth)
                    .get()
                    .addOnSuccessListener(snapshots -> {
                        int count = snapshots != null ? snapshots.size() : 0;
                        binding.tvReportSummaryRecords.setText(count + " attendance punch record(s) available for export.");
                    })
                    .addOnFailureListener(e -> binding.tvReportSummaryRecords.setText("Error loading count: " + e.getMessage()));
        } else {
            db.collection(Constants.COLLECTION_PAYROLL)
                    .whereEqualTo("year", currentYm.getYear())
                    .whereEqualTo("month", currentYm.getMonthValue())
                    .get()
                    .addOnSuccessListener(snapshots -> {
                        List<PayrollRecord> list = snapshots != null
                                ? snapshots.toObjects(PayrollRecord.class)
                                : Collections.emptyList();
                        binding.tvReportSummaryRecords.setText(list.size() + " monthly payroll statement(s) available for export.");
                        renderDepartmentHoursBreakdown(list);
                    })
                    .addOnFailureListener(e -> {
                        binding.cardDeptHoursChart.setVisibility(View.GONE);
                        binding.tvReportSummaryRecords.setText("Error loading count: " + e.getMessage());
                    });
        }
    }

    private void renderDepartmentHoursBreakdown(List<PayrollRecord> records) {
        binding.containerDeptHoursBars.removeAllViews();
        if (records == null || records.isEmpty()) {
            binding.cardDeptHoursChart.setVisibility(View.GONE);
            return;
        }
        java.util.Map<String, Double> hoursByDept = new java.util.HashMap<>();
        double maxHours = 1.0;
        for (PayrollRecord r : records) {
            String dept = r.getDepartmentName() != null && !r.getDepartmentName().trim().isEmpty()
                    ? r.getDepartmentName().trim() : "Digital Team";
            double next = (hoursByDept.containsKey(dept) ? hoursByDept.get(dept) : 0.0) + r.getTotalWorkingHours();
            hoursByDept.put(dept, next);
            if (next > maxHours) maxHours = next;
        }
        java.util.List<java.util.Map.Entry<String, Double>> entries = new java.util.ArrayList<>(hoursByDept.entrySet());
        entries.sort((a, b) -> Double.compare(b.getValue(), a.getValue()));

        for (java.util.Map.Entry<String, Double> entry : entries) {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.VERTICAL);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            lp.bottomMargin = 14;
            row.setLayoutParams(lp);

            LinearLayout labelRow = new LinearLayout(this);
            labelRow.setOrientation(LinearLayout.HORIZONTAL);
            TextView tvDept = new TextView(this);
            tvDept.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
            tvDept.setText(entry.getKey());
            tvDept.setTextColor(ContextCompat.getColor(this, R.color.text_primary));
            tvDept.setTextSize(13f);

            TextView tvHrs = new TextView(this);
            tvHrs.setText(String.format(Locale.ENGLISH, "%.1fh", entry.getValue()));
            tvHrs.setTextColor(ContextCompat.getColor(this, R.color.brand_navy));
            tvHrs.setTextSize(13f);
            tvHrs.setTypeface(android.graphics.Typeface.MONOSPACE, android.graphics.Typeface.BOLD);

            labelRow.addView(tvDept);
            labelRow.addView(tvHrs);
            row.addView(labelRow);

            ProgressBar bar = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
            LinearLayout.LayoutParams barLp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, 14);
            barLp.topMargin = 4;
            bar.setLayoutParams(barLp);
            bar.setMax(100);
            bar.setProgress((int) Math.round((entry.getValue() / maxHours) * 100.0));
            bar.setProgressTintList(android.content.res.ColorStateList.valueOf(
                    ContextCompat.getColor(this, R.color.brand_navy)));
            bar.setProgressBackgroundTintList(android.content.res.ColorStateList.valueOf(
                    ContextCompat.getColor(this, R.color.surface_subtle)));
            row.addView(bar);

            binding.containerDeptHoursBars.addView(row);
        }
        binding.cardDeptHoursChart.setVisibility(View.VISIBLE);
    }

    private enum ExportFormat { XLSX, PDF, CSV }

    private void setupActions() {
        binding.btnExportCsv.setOnClickListener(v -> exportData(ExportFormat.XLSX));
        binding.btnGeneratePdf.setOnClickListener(v -> exportData(ExportFormat.PDF));
        binding.btnDownloadRawCsv.setOnClickListener(v -> exportData(ExportFormat.CSV));
    }

    private void setExportLoading(boolean isLoading) {
        binding.progressBarReports.setVisibility(isLoading ? View.VISIBLE : View.GONE);
        binding.btnExportCsv.setEnabled(!isLoading);
        binding.btnGeneratePdf.setEnabled(!isLoading);
        binding.btnDownloadRawCsv.setEnabled(!isLoading);
    }

    private void exportData(ExportFormat format) {
        boolean isAttendance = binding.rbReportAttendance.isChecked();
        setExportLoading(true);

        String periodString = DateTimeUtils.getMonthName(currentYm.getMonthValue()) + "_" + currentYm.getYear();
        String periodTitle = periodString.replace("_", " ");

        if (isAttendance) {
            String startMonth = currentYm.atDay(1).toString();
            String endMonth = currentYm.atEndOfMonth().toString();

            db.collection(Constants.COLLECTION_ATTENDANCE)
                    .whereGreaterThanOrEqualTo("date", startMonth)
                    .whereLessThanOrEqualTo("date", endMonth)
                    .get()
                    .addOnSuccessListener(snapshots -> {
                        setExportLoading(false);

                        List<AttendanceRecord> records = snapshots != null
                                ? snapshots.toObjects(AttendanceRecord.class)
                                : Collections.emptyList();

                        if (records.isEmpty()) {
                            Toast.makeText(this, "No attendance records found for " + periodString, Toast.LENGTH_SHORT).show();
                            return;
                        }

                        records.sort((r1, r2) -> {
                            String d1 = r1.getDate() != null ? r1.getDate() : "";
                            String d2 = r2.getDate() != null ? r2.getDate() : "";
                            return d2.compareTo(d1);
                        });

                        if (format == ExportFormat.PDF) {
                            PdfGenerator.generateAndOpenAttendanceReport(this, records, periodTitle);
                        } else if (format == ExportFormat.CSV) {
                            CsvExporter.exportAttendanceToCsv(this, records, "Attendance_" + periodString);
                        } else {
                            XlsxExporter.exportAttendanceToXlsx(this, records, "Attendance_" + periodString, periodTitle);
                        }
                    })
                    .addOnFailureListener(e -> {
                        setExportLoading(false);
                        Toast.makeText(this, "Query error: " + e.getMessage(), Toast.LENGTH_LONG).show();
                    });
        } else {
            db.collection(Constants.COLLECTION_PAYROLL)
                    .whereEqualTo("year", currentYm.getYear())
                    .whereEqualTo("month", currentYm.getMonthValue())
                    .get()
                    .addOnSuccessListener(snapshots -> {
                        setExportLoading(false);

                        List<PayrollRecord> records = snapshots != null
                                ? snapshots.toObjects(PayrollRecord.class)
                                : Collections.emptyList();

                        if (records.isEmpty()) {
                            Toast.makeText(this, "No payroll records found for " + periodString, Toast.LENGTH_SHORT).show();
                            return;
                        }

                        records.sort((r1, r2) -> {
                            String n1 = r1.getInternName() != null ? r1.getInternName() : "";
                            String n2 = r2.getInternName() != null ? r2.getInternName() : "";
                            int cmp = n1.compareToIgnoreCase(n2);
                            if (cmp != 0) return cmp;
                            String id1 = r1.getInternId() != null ? r1.getInternId() : "";
                            String id2 = r2.getInternId() != null ? r2.getInternId() : "";
                            return id1.compareToIgnoreCase(id2);
                        });

                        if (format == ExportFormat.PDF) {
                            PdfGenerator.generateAndOpenPayrollSummaryReport(this, records, periodTitle);
                        } else if (format == ExportFormat.CSV) {
                            CsvExporter.exportPayrollToCsv(this, records, "Payroll_" + periodString);
                        } else {
                            XlsxExporter.exportPayrollToXlsx(this, records, "Payroll_" + periodString, periodTitle);
                        }
                    })
                    .addOnFailureListener(e -> {
                        setExportLoading(false);
                        Toast.makeText(this, "Query error: " + e.getMessage(), Toast.LENGTH_LONG).show();
                    });
        }
    }
}
