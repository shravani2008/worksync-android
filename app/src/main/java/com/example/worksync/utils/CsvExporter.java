package com.example.worksync.utils;

import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Environment;
import android.widget.Toast;
import androidx.annotation.NonNull;
import androidx.core.content.FileProvider;
import com.example.worksync.data.model.AttendanceRecord;
import com.example.worksync.data.model.PayrollRecord;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStreamWriter;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Locale;

public final class CsvExporter {

    private CsvExporter() {}

    /**
     * Exports attendance records into an RFC-4180 compliant CSV file.
     */
    public static void exportAttendanceToCsv(@NonNull Context context,
                                             @NonNull List<AttendanceRecord> records,
                                             @NonNull String fileName) {
        File dir = context.getExternalFilesDir(Environment.DIRECTORY_DOCUMENTS);
        if (dir == null) dir = context.getCacheDir();
        File file = new File(dir, fileName + ".csv");

        try (Writer writer = new OutputStreamWriter(new FileOutputStream(file), StandardCharsets.UTF_8)) {
            writer.write('\uFEFF');
            // Header row
            writer.append("AttendanceID,InternID,InternName,Department,Date,CheckInTime,CheckOutTime,WorkingMinutes,WorkingHours,WorkType,HourlyRate,DailyPay,Status,ManualCorrection,CorrectionReason\n");

            for (AttendanceRecord r : records) {
                double hrs = r.getTotalHours();
                double rate = r.getApplicableHourlyRate() > 0 ? r.getApplicableHourlyRate() : Constants.DEFAULT_HOURLY_RATE;
                double dailyPay = hrs * rate;
                writer.append(escape(r.getAttendanceId())).append(",")
                        .append(escape(r.getInternId())).append(",")
                        .append(escape(r.getInternName())).append(",")
                        .append(escape(r.getDepartmentId())).append(",")
                        .append(escape(r.getDate())).append(",")
                        .append(escape(DateTimeUtils.formatTime(r.getCheckInTime()))).append(",")
                        .append(escape(DateTimeUtils.formatTime(r.getCheckOutTime()))).append(",")
                        .append(String.valueOf(r.getTotalMinutes())).append(",")
                        .append(String.format(Locale.ENGLISH, "%.2f", hrs)).append(",")
                        .append(escape(r.getFormattedWorkSummary())).append(",")
                        .append(String.format(Locale.ENGLISH, "%.2f", rate)).append(",")
                        .append(String.format(Locale.ENGLISH, "%.2f", dailyPay)).append(",")
                        .append(escape(r.getStatus())).append(",")
                        .append(String.valueOf(r.isCorrected())).append(",")
                        .append(escape(r.getCorrectionReason()))
                        .append("\n");
            }

            shareCsvFile(context, file, "Share Attendance CSV Report");

        } catch (IOException e) {
            Toast.makeText(context, "Failed to export CSV: " + e.getMessage(), Toast.LENGTH_LONG).show();
        }
    }

    /**
     * Exports payroll records into an RFC-4180 compliant CSV file.
     */
    public static void exportPayrollToCsv(@NonNull Context context,
                                          @NonNull List<PayrollRecord> records,
                                          @NonNull String fileName) {
        File dir = context.getExternalFilesDir(Environment.DIRECTORY_DOCUMENTS);
        if (dir == null) dir = context.getCacheDir();
        File file = new File(dir, fileName + ".csv");

        try (Writer writer = new OutputStreamWriter(new FileOutputStream(file), StandardCharsets.UTF_8)) {
            writer.write('\uFEFF');
            // Header row
            writer.append("PayrollID,InternID,InternName,Department,Year,Month,TotalDaysWorked,TotalWorkingMinutes,TotalWorkingHours,AverageHoursPerDay,ApprovedLeaves,UnpaidLeaves,HourlyRate,GrossEarnings,Adjustments,AdjustmentReason,FinalPayableAmount,PayrollStatus,PaymentStatus,PaymentReference,PaymentDate\n");

            for (PayrollRecord r : records) {
                writer.append(escape(r.getPayrollId())).append(",")
                        .append(escape(r.getInternId())).append(",")
                        .append(escape(r.getInternName())).append(",")
                        .append(escape(r.getDepartmentName())).append(",")
                        .append(String.valueOf(r.getYear())).append(",")
                        .append(String.valueOf(r.getMonth())).append(",")
                        .append(String.valueOf(r.getTotalAttendanceDays())).append(",")
                        .append(String.valueOf(r.getTotalWorkingMinutes())).append(",")
                        .append(String.format(Locale.ENGLISH, "%.2f", r.getTotalWorkingHours())).append(",")
                        .append(String.format(Locale.ENGLISH, "%.2f", r.getAverageWorkingHoursPerDay())).append(",")
                        .append(String.valueOf(r.getApprovedLeaveDays())).append(",")
                        .append(String.valueOf(r.getUnpaidLeaveDays())).append(",")
                        .append(String.format(Locale.ENGLISH, "%.2f", r.getHourlyRate())).append(",")
                        .append(String.format(Locale.ENGLISH, "%.2f", r.getGrossEarnings())).append(",")
                        .append(String.format(Locale.ENGLISH, "%.2f", r.getAdjustments())).append(",")
                        .append(escape(r.getAdjustmentReason())).append(",")
                        .append(String.format(Locale.ENGLISH, "%.2f", r.getFinalPayableAmount())).append(",")
                        .append(escape(r.getPayrollStatus())).append(",")
                        .append(escape(r.getPaymentStatus())).append(",")
                        .append(escape(r.getPaymentReference())).append(",")
                        .append(escape(r.getPaymentDate() != null ? DateTimeUtils.formatDate(r.getPaymentDate()) : ""))
                        .append("\n");
            }

            shareCsvFile(context, file, "Share Payroll CSV Report");

        } catch (IOException e) {
            Toast.makeText(context, "Failed to export CSV: " + e.getMessage(), Toast.LENGTH_LONG).show();
        }
    }

    private static void shareCsvFile(Context context, File file, String title) {
        try {
            Uri uri = FileProvider.getUriForFile(context, context.getPackageName() + ".fileprovider", file);
            Intent shareIntent = new Intent(Intent.ACTION_SEND);
            shareIntent.setType("text/csv");
            shareIntent.putExtra(Intent.EXTRA_STREAM, uri);
            shareIntent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);

            Intent chooser = Intent.createChooser(shareIntent, title);
            chooser.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            context.startActivity(chooser);
        } catch (ActivityNotFoundException e) {
            Toast.makeText(context, "Report exported to " + file.getName() + " (No app available to open)", Toast.LENGTH_LONG).show();
        }
    }

    private static String escape(String field) {
        if (field == null) return "\"\"";
        if (field.contains(",") || field.contains("\"") || field.contains("\n")) {
            return "\"" + field.replace("\"", "\"\"") + "\"";
        }
        return "\"" + field + "\"";
    }
}
