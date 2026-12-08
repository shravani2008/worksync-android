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
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public final class PdfGenerator {

    private PdfGenerator() {}

    public static void generateAndOpenPayslip(@NonNull Context context, @NonNull PayrollRecord record) {
        generateAndOpenPayslip(context, record, Collections.emptyList());
    }

    public static void generateAndOpenPayslip(@NonNull Context context,
                                              @NonNull PayrollRecord record,
                                              @NonNull List<AttendanceRecord> monthAttendance) {
        PdfDocument document = new PdfDocument();
        // A4 page dimensions in PostScript points: 595 x 842
        int pageNumber = 1;
        PdfDocument.PageInfo pageInfo = new PdfDocument.PageInfo.Builder(595, 842, pageNumber).create();
        PdfDocument.Page page = document.startPage(pageInfo);
        Canvas canvas = page.getCanvas();

        Paint paint = new Paint();
        paint.setAntiAlias(true);

        // Header Background (Executive Graphite)
        paint.setColor(Color.parseColor("#1A2132"));
        canvas.drawRect(0, 0, 595, 92, paint);

        // Header Title
        paint.setColor(Color.WHITE);
        paint.setTextSize(20f);
        paint.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        canvas.drawText("WORKPLACE 360 PAYSLIP", 40, 44, paint);

        // Header Subtitle
        paint.setTextSize(11f);
        paint.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.NORMAL));
        canvas.drawText("Student Welfare Association • Digital Team Payroll Statement", 40, 68, paint);

        int y = 114;

        // Statement Period Box
        paint.setColor(Color.parseColor("#F3F4F6"));
        canvas.drawRoundRect(40, y - 10, 555, y + 40, 8, 8, paint);

        paint.setColor(Color.parseColor("#1F2937"));
        paint.setTextSize(13f);
        paint.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        String monthName = DateTimeUtils.getMonthName(record.getMonth());
        canvas.drawText("PAYSLIP FOR PERIOD: " + monthName.toUpperCase(Locale.ENGLISH) + " " + record.getYear(), 55, y + 10, paint);

        paint.setTextSize(10f);
        paint.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.NORMAL));
        canvas.drawText("Payroll ID: " + record.getPayrollId() + " | Status: " + record.getPayrollStatus(), 55, y + 28, paint);

        y += 62;

        // Section: Intern Information (NO fixed Hourly Rate row)
        paint.setColor(Color.parseColor("#1E3A8A"));
        paint.setTextSize(12f);
        paint.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        canvas.drawText("INTERN INFORMATION", 40, y, paint);

        paint.setColor(Color.parseColor("#E5E7EB"));
        paint.setStrokeWidth(1.2f);
        canvas.drawLine(40, y + 5, 555, y + 5, paint);

        y += 22;
        paint.setColor(Color.parseColor("#374151"));
        paint.setTextSize(10.5f);
        paint.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.NORMAL));

        canvas.drawText("Full Name: " + (record.getInternName() != null ? record.getInternName() : "N/A"), 40, y, paint);
        canvas.drawText("Intern ID: " + record.getInternId(), 320, y, paint);

        y += 18;
        canvas.drawText("Department: " + (record.getDepartmentName() != null ? record.getDepartmentName() : "General"), 40, y, paint);
        canvas.drawText("Period: " + monthName + " " + record.getYear(), 320, y, paint);

        y += 26;

        // Section: Attendance & Working Hours
        paint.setColor(Color.parseColor("#1E3A8A"));
        paint.setTextSize(12f);
        paint.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        canvas.drawText("ATTENDANCE & HOURS SUMMARY", 40, y, paint);

        paint.setColor(Color.parseColor("#E5E7EB"));
        canvas.drawLine(40, y + 5, 555, y + 5, paint);

        y += 22;
        paint.setColor(Color.parseColor("#374151"));
        paint.setTextSize(10.5f);
        paint.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.NORMAL));

        canvas.drawText("Total Days Worked: " + record.getTotalAttendanceDays() + " days", 40, y, paint);
        canvas.drawText("Approved Leaves: " + record.getApprovedLeaveDays() + " days", 320, y, paint);

        y += 18;
        canvas.drawText("Total Working Hours: " + String.format(Locale.ENGLISH, "%.2f hrs", record.getTotalWorkingHours()), 40, y, paint);
        canvas.drawText("Unpaid Leaves: " + record.getUnpaidLeaveDays() + " days", 320, y, paint);

        y += 18;
        canvas.drawText("Avg Hours / Day: " + String.format(Locale.ENGLISH, "%.2f hrs", record.getAverageWorkingHoursPerDay()), 40, y, paint);

        if (record.getRateBreakdown() != null && !record.getRateBreakdown().trim().isEmpty()) {
            y += 16;
            paint.setTextSize(9f);
            paint.setColor(Color.parseColor("#1E3A8A"));
            String bd = "Work Summary: " + record.getRateBreakdown().trim();
            if (bd.length() > 95) bd = bd.substring(0, 92) + "...";
            canvas.drawText(bd, 40, y, paint);
            paint.setTextSize(10.5f);
            paint.setColor(Color.parseColor("#374151"));
        }

        y += 24;

        // Section: Full 1-to-30/31 Day-by-Day Attendance & Daily Payment Ledger Table
        paint.setColor(Color.parseColor("#1E3A8A"));
        paint.setTextSize(12f);
        paint.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        canvas.drawText("DAILY PAYMENT STATEMENT (" + monthName.toUpperCase(Locale.ENGLISH) + " " + record.getYear() + ")", 40, y, paint);
        y += 12;

        drawPayslipDailyTableHeader(canvas, paint, y);
        y += 16;

        Map<String, AttendanceRecord> attByDate = new HashMap<>();
        for (AttendanceRecord ar : monthAttendance) {
            if (ar != null && ar.getDate() != null) {
                attByDate.put(ar.getDate(), ar);
            }
        }

        int safeYear = record.getYear() > 0 ? record.getYear() : LocalDate.now().getYear();
        int safeMonth = (record.getMonth() >= 1 && record.getMonth() <= 12) ? record.getMonth() : 1;
        YearMonth ym = YearMonth.of(safeYear, safeMonth);
        int daysInMonth = ym.lengthOfMonth();
        DateTimeFormatter rowDateFmt = DateTimeFormatter.ofPattern("dd MMM yyyy", Locale.ENGLISH);

        for (int day = 1; day <= daysInMonth; day++) {
            if (y > 775) {
                drawPayslipFooter(canvas, paint, pageNumber);
                document.finishPage(page);

                pageNumber++;
                pageInfo = new PdfDocument.PageInfo.Builder(595, 842, pageNumber).create();
                page = document.startPage(pageInfo);
                canvas = page.getCanvas();
                y = 48;

                drawPayslipDailyTableHeader(canvas, paint, y);
                y += 16;
            }

            LocalDate dateObj = ym.atDay(day);
            String isoDate = dateObj.toString();
            AttendanceRecord ar = attByDate.get(isoDate);

            if (day % 2 == 0) {
                paint.setColor(Color.parseColor("#F8FAFC"));
                canvas.drawRect(40, y - 11, 555, y + 5, paint);
            }

            String workText;
            double dailyPay = 0.0;
            if (ar != null && ar.getTotalMinutes() > 0) {
                double hrs = ar.getTotalHours();
                double rate = ar.getApplicableHourlyRate() > 0 ? ar.getApplicableHourlyRate() : 70.0;
                dailyPay = hrs * rate;
                workText = ar.getFormattedWorkSummary() + String.format(Locale.ENGLISH, " • %.2fh", hrs);
            } else if (ar != null) {
                workText = ar.getFormattedWorkSummary() + " (" + ar.getStatus() + ")";
            } else if (dateObj.getDayOfWeek() == DayOfWeek.SUNDAY) {
                workText = "Sunday (Off)";
            } else {
                workText = "-";
            }
            if (workText.length() > 54) {
                workText = workText.substring(0, 51) + "...";
            }

            paint.setColor(Color.parseColor("#334155"));
            paint.setTextSize(8.5f);
            paint.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.NORMAL));
            canvas.drawText(dateObj.format(rowDateFmt), 46, y, paint);
            canvas.drawText(workText, 140, y, paint);
            if (dailyPay > 0) {
                paint.setColor(Color.parseColor("#0F172A"));
                paint.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
            }
            canvas.drawText(String.format(Locale.ENGLISH, "₹ %.2f", dailyPay), 475, y, paint);

            paint.setColor(Color.parseColor("#E2E8F0"));
            paint.setStrokeWidth(0.7f);
            canvas.drawLine(40, y + 5, 555, y + 5, paint);
            y += 16;
        }

        if (y > 625) {
            drawPayslipFooter(canvas, paint, pageNumber);
            document.finishPage(page);

            pageNumber++;
            pageInfo = new PdfDocument.PageInfo.Builder(595, 842, pageNumber).create();
            page = document.startPage(pageInfo);
            canvas = page.getCanvas();
            y = 50;
        } else {
            y += 18;
        }

        // Section: Earnings Breakdown
        paint.setColor(Color.parseColor("#1E3A8A"));
        paint.setTextSize(12f);
        paint.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        canvas.drawText("TOTAL PAYMENT SUMMARY", 40, y, paint);

        paint.setColor(Color.parseColor("#E5E7EB"));
        paint.setStrokeWidth(1.2f);
        canvas.drawLine(40, y + 6, 555, y + 6, paint);

        y += 22;
        paint.setColor(Color.parseColor("#374151"));
        paint.setTextSize(10.5f);
        paint.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.NORMAL));

        canvas.drawText("Gross Daily Payment Total (" + daysInMonth + " Days):", 40, y, paint);
        canvas.drawText(String.format(Locale.ENGLISH, "₹ %.2f", record.getGrossEarnings()), 465, y, paint);

        y += 18;
        String adjLabel = record.getAdjustments() >= 0 ? "Adjustments (Bonus/Incentive):" : "Adjustments (Deduction):";
        canvas.drawText(adjLabel, 40, y, paint);
        canvas.drawText(String.format(Locale.ENGLISH, "₹ %.2f", record.getAdjustments()), 465, y, paint);

        if (record.getAdjustmentReason() != null && !record.getAdjustmentReason().isEmpty()) {
            y += 15;
            paint.setTextSize(9f);
            paint.setColor(Color.parseColor("#6B7280"));
            canvas.drawText("Reason: " + record.getAdjustmentReason(), 52, y, paint);
            paint.setTextSize(10.5f);
            paint.setColor(Color.parseColor("#374151"));
        }

        // Highlight Box: Total Payable Amount
        y += 18;
        paint.setColor(Color.parseColor("#DCFCE7")); // light green box
        canvas.drawRoundRect(40, y, 555, y + 46, 8, 8, paint);

        paint.setColor(Color.parseColor("#15803D"));
        paint.setTextSize(13f);
        paint.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        canvas.drawText("TOTAL PAYMENT (NET PAYABLE):", 55, y + 29, paint);

        paint.setTextSize(15f);
        canvas.drawText(String.format(Locale.ENGLISH, "₹ %.2f", record.getFinalPayableAmount()), 445, y + 29, paint);

        y += 66;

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

        drawPayslipFooter(canvas, paint, pageNumber);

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

        // Header Background (Executive Graphite)
        paint.setColor(Color.parseColor("#1A2132"));
        canvas.drawRect(0, 0, 595, 80, paint);

        // Header Title
        paint.setColor(Color.WHITE);
        paint.setTextSize(20f);
        paint.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        canvas.drawText("WORKPLACE 360 ATTENDANCE REPORT", 30, 45, paint);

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
                canvas.drawText("Workplace 360 Automated Workforce Compliance Log — Page " + pageNumber, 30, 810, paint);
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

        paint.setColor(Color.parseColor("#1A2132"));
        canvas.drawRect(0, 0, 842, 78, paint);

        paint.setColor(Color.WHITE);
        paint.setTextSize(19f);
        paint.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        canvas.drawText("WORKPLACE 360 PAYROLL STATEMENT", 32, 38, paint);

        paint.setTextSize(11f);
        paint.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.NORMAL));
        canvas.drawText("Student Welfare Association • Period: " + periodTitle + " | Students: " + records.size(), 32, 60, paint);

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
                canvas.drawText("Student Welfare Association • Workplace 360 Digital Team Stipend Statement — Page " + pageNumber, 32, 570, paint);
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
            canvas.drawText(String.valueOf(r.getTotalAttendanceDays()), 235, y, paint);
            canvas.drawText(String.format(Locale.ENGLISH, "%.2fh", r.getTotalWorkingHours()), 315, y, paint);
            canvas.drawText(String.format(Locale.ENGLISH, "%.2fh", r.getAverageWorkingHoursPerDay()), 395, y, paint);
            canvas.drawText(String.format(Locale.ENGLISH, "₹%.2f", r.getGrossEarnings()), 475, y, paint);
            canvas.drawText(String.format(Locale.ENGLISH, "%+.2f", r.getAdjustments()), 555, y, paint);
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
        canvas.drawText("Student Welfare Association • WorkSync Digital Team Stipend Statement — Page " + pageNumber, 32, 570, paint);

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

    private static void drawPayslipDailyTableHeader(@NonNull Canvas canvas, @NonNull Paint paint, int y) {
        paint.setColor(Color.parseColor("#E2E8F0"));
        canvas.drawRect(40, y - 12, 555, y + 6, paint);
        paint.setColor(Color.parseColor("#0F172A"));
        paint.setTextSize(8.5f);
        paint.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        canvas.drawText("Date", 46, y, paint);
        canvas.drawText("Work Type & Hours", 140, y, paint);
        canvas.drawText("Daily Payment", 475, y, paint);
    }

    private static void drawPayslipFooter(@NonNull Canvas canvas, @NonNull Paint paint, int pageNumber) {
        paint.setColor(Color.parseColor("#9CA3AF"));
        paint.setTextSize(8.5f);
        paint.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.ITALIC));
        canvas.drawText("Student Welfare Association • Electronically generated Payslip (Page " + pageNumber + ")", 40, 812, paint);
    }

    private static void drawPayrollSummaryTableHeader(@NonNull Canvas canvas, @NonNull Paint paint, int y) {
        paint.setColor(Color.parseColor("#E5E7EB"));
        canvas.drawRect(32, y - 16, 810, y + 8, paint);
        paint.setColor(Color.parseColor("#0F172A"));
        paint.setTextSize(9f);
        paint.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        canvas.drawText("Student (ID)", 36, y, paint);
        canvas.drawText("Days Worked", 235, y, paint);
        canvas.drawText("Total Hours", 315, y, paint);
        canvas.drawText("Avg Hrs/Day", 395, y, paint);
        canvas.drawText("Gross", 475, y, paint);
        canvas.drawText("Adj", 555, y, paint);
        canvas.drawText("Net Payable", 630, y, paint);
        canvas.drawText("Status", 715, y, paint);
    }
}
