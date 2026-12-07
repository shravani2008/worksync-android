package com.example.worksync.utils;

import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.graphics.pdf.PdfDocument;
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
import java.util.List;
import java.util.Locale;

public final class PdfGenerator {

    private PdfGenerator() {}

    public static void generateAndOpenPayslip(@NonNull Context context, @NonNull PayrollRecord record) {
        PdfDocument document = new PdfDocument();
        // A4 page dimensions in PostScript points: 595 x 842
        PdfDocument.PageInfo pageInfo = new PdfDocument.PageInfo.Builder(595, 842, 1).create();
        PdfDocument.Page page = document.startPage(pageInfo);
        Canvas canvas = page.getCanvas();

        Paint paint = new Paint();
        paint.setAntiAlias(true);

        // Header Background
        paint.setColor(Color.parseColor("#1E3A8A")); // Deep blue
        canvas.drawRect(0, 0, 595, 100, paint);

        // Header Title
        paint.setColor(Color.WHITE);
        paint.setTextSize(22f);
        paint.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        canvas.drawText("WORKSYNC PAYSLIP", 40, 50, paint);

        // Header Subtitle
        paint.setTextSize(12f);
        paint.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.NORMAL));
        canvas.drawText("Smart Internship Workforce & Attendance Management", 40, 75, paint);

        int y = 140;

        // Statement Period Box
        paint.setColor(Color.parseColor("#F3F4F6"));
        canvas.drawRoundRect(40, y - 20, 555, y + 40, 8, 8, paint);

        paint.setColor(Color.parseColor("#1F2937"));
        paint.setTextSize(14f);
        paint.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        String monthName = DateTimeUtils.getMonthName(record.getMonth());
        canvas.drawText("PAYSLIP FOR PERIOD: " + monthName.toUpperCase(Locale.ENGLISH) + " " + record.getYear(), 55, y + 5, paint);

        paint.setTextSize(11f);
        paint.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.NORMAL));
        canvas.drawText("Payroll ID: " + record.getPayrollId() + " | Status: " + record.getPayrollStatus(), 55, y + 26, paint);

        y += 75;

        // Section: Intern Information
        paint.setColor(Color.parseColor("#1E3A8A"));
        paint.setTextSize(13f);
        paint.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        canvas.drawText("INTERN INFORMATION", 40, y, paint);

        paint.setColor(Color.parseColor("#E5E7EB"));
        paint.setStrokeWidth(1.5f);
        canvas.drawLine(40, y + 6, 555, y + 6, paint);

        y += 26;
        paint.setColor(Color.parseColor("#374151"));
        paint.setTextSize(11f);
        paint.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.NORMAL));

        canvas.drawText("Full Name: " + (record.getInternName() != null ? record.getInternName() : "N/A"), 40, y, paint);
        canvas.drawText("Intern ID: " + record.getInternId(), 320, y, paint);

        y += 20;
        canvas.drawText("Department: " + (record.getDepartmentName() != null ? record.getDepartmentName() : "General"), 40, y, paint);
        canvas.drawText("Hourly Rate: ₹" + String.format(Locale.ENGLISH, "%.2f", record.getHourlyRate()) + " / hour", 320, y, paint);

        y += 40;

        // Section: Attendance & Working Hours
        paint.setColor(Color.parseColor("#1E3A8A"));
        paint.setTextSize(13f);
        paint.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        canvas.drawText("ATTENDANCE & HOURS SUMMARY", 40, y, paint);

        paint.setColor(Color.parseColor("#E5E7EB"));
        canvas.drawLine(40, y + 6, 555, y + 6, paint);

        y += 26;
        paint.setColor(Color.parseColor("#374151"));
        paint.setTextSize(11f);
        paint.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.NORMAL));

        canvas.drawText("Total Days Worked: " + record.getTotalAttendanceDays() + " days", 40, y, paint);
        canvas.drawText("Approved Leaves: " + record.getApprovedLeaveDays() + " days", 320, y, paint);

        y += 20;
        canvas.drawText("Total Working Hours: " + String.format(Locale.ENGLISH, "%.2f hrs", record.getTotalWorkingHours()), 40, y, paint);
        canvas.drawText("Unpaid Leaves: " + record.getUnpaidLeaveDays() + " days", 320, y, paint);

        y += 20;
        canvas.drawText("Avg Hours / Day: " + String.format(Locale.ENGLISH, "%.2f hrs", record.getAverageWorkingHoursPerDay()), 40, y, paint);

        if (record.getRateBreakdown() != null && !record.getRateBreakdown().trim().isEmpty()) {
            y += 18;
            paint.setTextSize(9.5f);
            paint.setColor(Color.parseColor("#1E3A8A"));
            canvas.drawText("Work Breakdown: " + record.getRateBreakdown().trim(), 40, y, paint);
            paint.setTextSize(11f);
            paint.setColor(Color.parseColor("#374151"));
        }

        y += 34;

        // Section: Earnings Breakdown
        paint.setColor(Color.parseColor("#1E3A8A"));
        paint.setTextSize(13f);
        paint.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        canvas.drawText("EARNINGS & REMUNERATION", 40, y, paint);

        paint.setColor(Color.parseColor("#E5E7EB"));
        canvas.drawLine(40, y + 6, 555, y + 6, paint);

        y += 26;
        paint.setColor(Color.parseColor("#374151"));
        paint.setTextSize(11f);
        paint.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.NORMAL));

        canvas.drawText("Gross Earnings (Hours × Rate):", 40, y, paint);
        canvas.drawText(String.format(Locale.ENGLISH, "₹ %.2f", record.getGrossEarnings()), 460, y, paint);

        y += 20;
        String adjLabel = record.getAdjustments() >= 0 ? "Adjustments (Bonus/Incentive):" : "Adjustments (Deduction):";
        canvas.drawText(adjLabel, 40, y, paint);
        canvas.drawText(String.format(Locale.ENGLISH, "₹ %.2f", record.getAdjustments()), 460, y, paint);

        if (record.getAdjustmentReason() != null && !record.getAdjustmentReason().isEmpty()) {
            y += 16;
            paint.setTextSize(9f);
            paint.setColor(Color.parseColor("#6B7280"));
            canvas.drawText("Reason: " + record.getAdjustmentReason(), 55, y, paint);
            paint.setTextSize(11f);
            paint.setColor(Color.parseColor("#374151"));
        }

        y += 26;
        paint.setColor(Color.parseColor("#E5E7EB"));
        canvas.drawLine(40, y, 555, y, paint);

        // Highlight Box: Final Payable Amount
        y += 16;
        paint.setColor(Color.parseColor("#DCFCE7")); // light green box
        canvas.drawRoundRect(40, y, 555, y + 50, 8, 8, paint);

        paint.setColor(Color.parseColor("#15803D"));
        paint.setTextSize(14f);
        paint.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        canvas.drawText("NET PAYABLE REMUNERATION:", 55, y + 32, paint);

        paint.setTextSize(16f);
        canvas.drawText(String.format(Locale.ENGLISH, "₹ %.2f", record.getFinalPayableAmount()), 420, y + 32, paint);

        y += 75;

        // Payment Settlement Details
        if (record.getPaymentReference() != null && !record.getPaymentReference().isEmpty()) {
            paint.setColor(Color.parseColor("#374151"));
            paint.setTextSize(10f);
            paint.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.NORMAL));
            canvas.drawText("Payment Reference / UTR: " + record.getPaymentReference(), 40, y, paint);
            y += 16;
            if (record.getPaymentDate() != null) {
                canvas.drawText("Settlement Date: " + DateTimeUtils.formatDateTime(record.getPaymentDate()), 40, y, paint);
                y += 16;
            }
        }

        // Footer Note
        paint.setColor(Color.parseColor("#9CA3AF"));
        paint.setTextSize(9f);
        paint.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.ITALIC));
        canvas.drawText("This is an electronically generated salary payslip by WorkSync Corporate HR Portal.", 40, 780, paint);
        canvas.drawText("Official company record valid without manual signature.", 40, 794, paint);

        document.finishPage(page);

        // Save PDF to Documents
        File dir = context.getExternalFilesDir(Environment.DIRECTORY_DOCUMENTS);
        if (dir == null) dir = context.getCacheDir();
        File file = new File(dir, "Payslip_" + record.getPayrollId() + ".pdf");

        try (FileOutputStream fos = new FileOutputStream(file)) {
            document.writeTo(fos);
            document.close();

            // Open via FileProvider
            Uri uri = FileProvider.getUriForFile(context, context.getPackageName() + ".fileprovider", file);
            Intent viewIntent = new Intent(Intent.ACTION_VIEW);
            viewIntent.setDataAndType(uri, "application/pdf");
            viewIntent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            viewIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);

            Intent chooser = Intent.createChooser(viewIntent, "Open Payslip");
            chooser.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            context.startActivity(chooser);

        } catch (ActivityNotFoundException e) {
            Toast.makeText(context, "Payslip saved to: " + file.getName() + " (No PDF viewer installed)", Toast.LENGTH_LONG).show();
        } catch (IOException e) {
            Toast.makeText(context, "Failed to save payslip: " + e.getMessage(), Toast.LENGTH_LONG).show();
        }
    }

    public static void generateAndOpenAttendanceReport(@NonNull Context context,
                                                       @NonNull List<AttendanceRecord> records,
                                                       @NonNull String periodTitle) {
        PdfDocument document = new PdfDocument();
        PdfDocument.PageInfo pageInfo = new PdfDocument.PageInfo.Builder(595, 842, 1).create();
        PdfDocument.Page page = document.startPage(pageInfo);
        Canvas canvas = page.getCanvas();

        Paint paint = new Paint();
        paint.setAntiAlias(true);

        // Header Background
        paint.setColor(Color.parseColor("#1E3A8A"));
        canvas.drawRect(0, 0, 595, 80, paint);

        // Header Title
        paint.setColor(Color.WHITE);
        paint.setTextSize(20f);
        paint.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        canvas.drawText("WORKSYNC ATTENDANCE REPORT", 30, 45, paint);

        paint.setTextSize(11f);
        paint.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.NORMAL));
        canvas.drawText("Period: " + periodTitle + " | Generated Records: " + records.size(), 30, 68, paint);

        int y = 110;

        // Table Header
        paint.setColor(Color.parseColor("#E5E7EB"));
        canvas.drawRect(30, y - 16, 565, y + 8, paint);

        paint.setColor(Color.parseColor("#1F2937"));
        paint.setTextSize(10f);
        paint.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));

        canvas.drawText("Date", 35, y, paint);
        canvas.drawText("Intern ID & Name", 110, y, paint);
        canvas.drawText("In", 310, y, paint);
        canvas.drawText("Out", 370, y, paint);
        canvas.drawText("Hours", 430, y, paint);
        canvas.drawText("Status", 490, y, paint);

        y += 20;

        paint.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.NORMAL));
        paint.setTextSize(9f);
        paint.setColor(Color.parseColor("#374151"));

        int pageNumber = 1;
        for (int i = 0; i < records.size(); i++) {
            if (y > 765) {
                paint.setColor(Color.parseColor("#9CA3AF"));
                paint.setTextSize(9f);
                paint.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.ITALIC));
                canvas.drawText("WorkSync Automated Workforce Compliance Log — Page " + pageNumber, 30, 810, paint);
                document.finishPage(page);

                pageNumber++;
                pageInfo = new PdfDocument.PageInfo.Builder(595, 842, pageNumber).create();
                page = document.startPage(pageInfo);
                canvas = page.getCanvas();
                y = 60;

                paint.setColor(Color.parseColor("#E5E7EB"));
                canvas.drawRect(30, y - 16, 565, y + 8, paint);
                paint.setColor(Color.parseColor("#1F2937"));
                paint.setTextSize(10f);
                paint.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
                canvas.drawText("Date", 35, y, paint);
                canvas.drawText("Intern ID & Name", 110, y, paint);
                canvas.drawText("In", 310, y, paint);
                canvas.drawText("Out", 370, y, paint);
                canvas.drawText("Hours", 430, y, paint);
                canvas.drawText("Status", 490, y, paint);
                y += 20;

                paint.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.NORMAL));
                paint.setTextSize(9f);
                paint.setColor(Color.parseColor("#374151"));
            }

            AttendanceRecord r = records.get(i);

            canvas.drawText(r.getDate() != null ? r.getDate() : "-", 35, y, paint);

            String internInfo = (r.getInternName() != null ? r.getInternName() : "") + " (" + (r.getInternId() != null ? r.getInternId() : "") + ")";
            if (internInfo.length() > 28) internInfo = internInfo.substring(0, 25) + "...";
            canvas.drawText(internInfo, 110, y, paint);

            canvas.drawText(DateTimeUtils.formatTime(r.getCheckInTime()), 310, y, paint);
            canvas.drawText(DateTimeUtils.formatTime(r.getCheckOutTime()), 370, y, paint);
            canvas.drawText(String.format(Locale.ENGLISH, "%.2f", r.getTotalHours()), 430, y, paint);
            canvas.drawText(r.getStatus() != null ? r.getStatus() : "-", 490, y, paint);

            paint.setColor(Color.parseColor("#F3F4F6"));
            canvas.drawLine(30, y + 4, 565, y + 4, paint);
            paint.setColor(Color.parseColor("#374151"));

            y += 18;
        }

        paint.setColor(Color.parseColor("#9CA3AF"));
        paint.setTextSize(9f);
        paint.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.ITALIC));
        canvas.drawText("WorkSync Automated Workforce Compliance Log — Page " + pageNumber, 30, 810, paint);

        document.finishPage(page);

        File dir = context.getExternalFilesDir(Environment.DIRECTORY_DOCUMENTS);
        if (dir == null) dir = context.getCacheDir();
        File file = new File(dir, "AttendanceReport_" + periodTitle.replace(" ", "_") + ".pdf");

        try (FileOutputStream fos = new FileOutputStream(file)) {
            document.writeTo(fos);
            document.close();

            Uri uri = FileProvider.getUriForFile(context, context.getPackageName() + ".fileprovider", file);
            Intent viewIntent = new Intent(Intent.ACTION_VIEW);
            viewIntent.setDataAndType(uri, "application/pdf");
            viewIntent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            viewIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);

            Intent chooser = Intent.createChooser(viewIntent, "Open Attendance Report");
            chooser.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            context.startActivity(chooser);

        } catch (ActivityNotFoundException e) {
            Toast.makeText(context, "Report saved to: " + file.getName() + " (No PDF viewer installed)", Toast.LENGTH_LONG).show();
        } catch (IOException e) {
            Toast.makeText(context, "Failed to save attendance report: " + e.getMessage(), Toast.LENGTH_LONG).show();
        }
    }

    public static void generateAndOpenPayrollSummaryReport(@NonNull Context context,
                                                            @NonNull List<PayrollRecord> records,
                                                            @NonNull String periodTitle) {
        // A4 Landscape (842 x 595 pt) so all 9 Monthly Stipend columns render cleanly without overlap
        PdfDocument document = new PdfDocument();
        PdfDocument.PageInfo pageInfo = new PdfDocument.PageInfo.Builder(842, 595, 1).create();
        PdfDocument.Page page = document.startPage(pageInfo);
        Canvas canvas = page.getCanvas();

        Paint paint = new Paint();
        paint.setAntiAlias(true);

        paint.setColor(Color.parseColor("#1E3A8A"));
        canvas.drawRect(0, 0, 842, 78, paint);

        paint.setColor(Color.WHITE);
        paint.setTextSize(19f);
        paint.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        canvas.drawText("MONTHLY STIPEND PAYROLL STATEMENT", 32, 38, paint);

        paint.setTextSize(11f);
        paint.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.NORMAL));
        canvas.drawText("Student Welfare Foundation • Period: " + periodTitle + " | Students: " + records.size(), 32, 60, paint);

        double totalPayout = 0.0;
        for (PayrollRecord r : records) {
            totalPayout += r.getFinalPayableAmount();
        }

        int y = 102;
        paint.setColor(Color.parseColor("#DCFCE7"));
        canvas.drawRoundRect(32, y - 16, 810, y + 16, 6, 6, paint);
        paint.setColor(Color.parseColor("#15803D"));
        paint.setTextSize(12f);
        paint.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        canvas.drawText(String.format(Locale.ENGLISH, "TOTAL TEAM STIPEND PAYABLE: ₹ %.2f", totalPayout), 44, y + 4, paint);

        y += 38;
        drawPayrollSummaryTableHeader(canvas, paint, y);

        y += 20;
        paint.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.NORMAL));
        paint.setTextSize(9f);
        paint.setColor(Color.parseColor("#334155"));

        int pageNumber = 1;
        for (int i = 0; i < records.size(); i++) {
            if (y > 530) {
                paint.setColor(Color.parseColor("#64748B"));
                paint.setTextSize(9f);
                paint.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.ITALIC));
                canvas.drawText("Student Welfare Foundation • WorkSync Digital Team Stipend Statement — Page " + pageNumber, 32, 570, paint);
                document.finishPage(page);

                pageNumber++;
                pageInfo = new PdfDocument.PageInfo.Builder(842, 595, pageNumber).create();
                page = document.startPage(pageInfo);
                canvas = page.getCanvas();
                y = 50;

                drawPayrollSummaryTableHeader(canvas, paint, y);
                y += 20;

                paint.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.NORMAL));
                paint.setTextSize(9f);
                paint.setColor(Color.parseColor("#334155"));
            }

            PayrollRecord r = records.get(i);
            String label = (r.getInternName() != null ? r.getInternName() : "Student") + " (" + r.getInternId() + ")";
            if (label.length() > 30) label = label.substring(0, 27) + "...";

            String statusLabel = r.getStatus().name().replace("_", " ");
            if ("PENDING ADMIN REVIEW".equals(statusLabel)) {
                statusLabel = "ADMIN REVIEW";
            }

            canvas.drawText(label, 36, y, paint);
            canvas.drawText(String.valueOf(r.getTotalAttendanceDays()), 220, y, paint);
            canvas.drawText(String.format(Locale.ENGLISH, "%.2fh", r.getTotalWorkingHours()), 285, y, paint);
            canvas.drawText(String.format(Locale.ENGLISH, "%.2fh", r.getAverageWorkingHoursPerDay()), 355, y, paint);
            canvas.drawText(String.format(Locale.ENGLISH, "₹%.0f", r.getHourlyRate()), 430, y, paint);
            canvas.drawText(String.format(Locale.ENGLISH, "₹%.2f", r.getGrossEarnings()), 490, y, paint);
            canvas.drawText(String.format(Locale.ENGLISH, "%+.2f", r.getAdjustments()), 565, y, paint);
            canvas.drawText(String.format(Locale.ENGLISH, "₹%.2f", r.getFinalPayableAmount()), 630, y, paint);
            canvas.drawText(statusLabel, 715, y, paint);

            paint.setColor(Color.parseColor("#E2E8F0"));
            canvas.drawLine(32, y + 5, 810, y + 5, paint);
            paint.setColor(Color.parseColor("#334155"));
            y += 19;
        }

        paint.setColor(Color.parseColor("#64748B"));
        paint.setTextSize(9f);
        paint.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.ITALIC));
        canvas.drawText("Student Welfare Foundation • WorkSync Digital Team Stipend Statement — Page " + pageNumber, 32, 570, paint);

        document.finishPage(page);

        File dir = context.getExternalFilesDir(Environment.DIRECTORY_DOCUMENTS);
        if (dir == null) dir = context.getCacheDir();
        File file = new File(dir, "PayrollReport_" + periodTitle.replace(" ", "_") + ".pdf");

        try (FileOutputStream fos = new FileOutputStream(file)) {
            document.writeTo(fos);
            document.close();

            Uri uri = FileProvider.getUriForFile(context, context.getPackageName() + ".fileprovider", file);
            Intent viewIntent = new Intent(Intent.ACTION_VIEW);
            viewIntent.setDataAndType(uri, "application/pdf");
            viewIntent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            viewIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);

            Intent chooser = Intent.createChooser(viewIntent, "Open Payroll Report");
            chooser.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            context.startActivity(chooser);
        } catch (ActivityNotFoundException e) {
            Toast.makeText(context, "Report saved to: " + file.getName() + " (No PDF viewer installed)", Toast.LENGTH_LONG).show();
        } catch (IOException e) {
            Toast.makeText(context, "Failed to save payroll report: " + e.getMessage(), Toast.LENGTH_LONG).show();
        }
    }

    private static void drawPayrollSummaryTableHeader(@NonNull Canvas canvas, @NonNull Paint paint, int y) {
        paint.setColor(Color.parseColor("#E5E7EB"));
        canvas.drawRect(32, y - 16, 810, y + 8, paint);
        paint.setColor(Color.parseColor("#0F172A"));
        paint.setTextSize(9f);
        paint.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        canvas.drawText("Student (ID)", 36, y, paint);
        canvas.drawText("Days Worked", 220, y, paint);
        canvas.drawText("Total Hours", 285, y, paint);
        canvas.drawText("Avg Hrs/Day", 355, y, paint);
        canvas.drawText("Rate", 430, y, paint);
        canvas.drawText("Gross", 490, y, paint);
        canvas.drawText("Adj", 565, y, paint);
        canvas.drawText("Net Payable", 630, y, paint);
        canvas.drawText("Status", 715, y, paint);
    }
}
