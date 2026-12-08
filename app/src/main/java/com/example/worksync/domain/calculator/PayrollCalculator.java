package com.example.worksync.domain.calculator;

import com.example.worksync.data.model.PayrollStatus;
import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * Domain calculation engine for monthly intern payroll, gross earnings, adjustments, and payable amounts.
 */
public final class PayrollCalculator {

    private PayrollCalculator() {}

    /**
     * Calculates gross earnings from total working hours and hourly rate.
     */
    public static double calculateGrossEarnings(double workingHours, double hourlyRate) {
        if (workingHours <= 0 || hourlyRate <= 0) {
            return 0.0;
        }
        double rawEarnings = workingHours * hourlyRate;
        return roundToTwoDecimals(rawEarnings);
    }

    /**
     * Calculates monthly payment strictly based on verified working hours and applicable hourly rate.
     * Corporate Policy: Approved leave generates 0 payable hours and ₹0 allowance.
     * Formula: Monthly Payment = Total Verified Working Hours × Applicable Hourly Rate.
     */
    public static double calculateMonthlyPayment(double totalWorkingHours, double applicableHourlyRate) {
        return calculateGrossEarnings(totalWorkingHours, applicableHourlyRate);
    }

    /**
     * Calculates average hours worked per attendance day in a monthly period.
     */
    public static double calculateAverageDailyHours(double totalWorkingHours, int totalAttendanceDays) {
        if (totalWorkingHours <= 0 || totalAttendanceDays <= 0) {
            return 0.0;
        }
        return roundToTwoDecimals(totalWorkingHours / totalAttendanceDays);
    }

    /**
     * Calculates final payable amount after applying adjustments (bonuses / deductions).
     * Final payable cannot be negative.
     */
    public static double calculateFinalPayable(double grossEarnings, double adjustments) {
        double total = grossEarnings + adjustments;
        if (total < 0) {
            return 0.0;
        }
        return roundToTwoDecimals(total);
    }

    /**
     * Rounds a double to two decimal places using standard Half-Up rounding.
     */
    public static double roundToTwoDecimals(double value) {
        return BigDecimal.valueOf(value)
                .setScale(2, RoundingMode.HALF_UP)
                .doubleValue();
    }

    /**
     * Generates a deterministic document ID for Firestore 'payroll' collection.
     * Format: {internId}_{year}_{month} (e.g., WS-2026-0001_2026_11)
     */
    public static String generatePayrollId(String internId, int year, int month) {
        if (internId == null || internId.trim().isEmpty()) {
            throw new IllegalArgumentException("Intern ID cannot be empty");
        }
        return String.format("%s_%04d_%02d", internId.trim(), year, month);
    }

    /**
     * Checks if a payroll record has reached an immutable finalized state (APPROVED or PAID).
     */
    public static boolean isPayrollFinalized(PayrollStatus status) {
        return status == PayrollStatus.APPROVED || status == PayrollStatus.PAID;
    }

    /**
     * Calculates earnings from a collection of attendance records honoring each record's applicableHourlyRate.
     * Records with non-positive rates are excluded so anomalies can be flagged without silent substitution.
     */
    public static double calculateHistoricalEarnings(java.util.List<com.example.worksync.data.model.AttendanceRecord> records) {
        if (records == null || records.isEmpty()) return 0.0;
        double total = 0.0;
        for (com.example.worksync.data.model.AttendanceRecord rec : records) {
            if (rec != null && rec.getTotalMinutes() > 0 && rec.getApplicableHourlyRate() > 0) {
                total += (rec.getTotalMinutes() / 60.0) * rec.getApplicableHourlyRate();
            }
        }
        return roundToTwoDecimals(total);
    }

    /**
     * Checks if any attendance records contain missing or non-positive applicableHourlyRate.
     */
    public static boolean hasRateAnomalies(java.util.List<com.example.worksync.data.model.AttendanceRecord> records) {
        if (records == null || records.isEmpty()) return false;
        for (com.example.worksync.data.model.AttendanceRecord rec : records) {
            if (rec != null && rec.getTotalMinutes() > 0 && rec.getApplicableHourlyRate() <= 0) {
                return true;
            }
        }
        return false;
    }

    /**
     * Computes effective weighted-average hourly rate across variable-rate attendance days.
     * Zero-hour months return 0.0 so no fallback ₹70 rate is stamped on 0-hour records.
     */
    public static double calculateEffectiveHourlyRate(double grossEarnings, double totalHours) {
        if (totalHours > 0 && grossEarnings > 0) {
            return roundToTwoDecimals(grossEarnings / totalHours);
        }
        return 0.0;
    }

    public static double calculateEffectiveHourlyRate(double grossEarnings, double totalHours, double unusedFallbackRate) {
        return calculateEffectiveHourlyRate(grossEarnings, totalHours);
    }

    /**
     * Returns the effective hourly rate for display only when hours > 0; returns null on 0-hour rows.
     */
    public static Double getDisplayPayrollRate(com.example.worksync.data.model.PayrollRecord record) {
        if (record == null || record.getTotalWorkingHours() <= 0) {
            return null;
        }
        if (record.getGrossEarnings() > 0) {
            return roundToTwoDecimals(record.getGrossEarnings() / record.getTotalWorkingHours());
        }
        return record.getHourlyRate() > 0 ? roundToTwoDecimals(record.getHourlyRate()) : null;
    }

    /**
     * Builds a readable summary of hours logged under each hourly work-type rate tier.
     */
    public static String buildRateBreakdown(java.util.List<com.example.worksync.data.model.AttendanceRecord> records) {
        if (records == null || records.isEmpty()) return "";
        java.util.Map<Double, Long> minutesByRate = new java.util.TreeMap<>();
        for (com.example.worksync.data.model.AttendanceRecord rec : records) {
            if (rec != null && rec.getTotalMinutes() > 0 && rec.getApplicableHourlyRate() > 0) {
                double rateKey = roundToTwoDecimals(rec.getApplicableHourlyRate());
                Long prev = minutesByRate.get(rateKey);
                minutesByRate.put(rateKey, (prev != null ? prev : 0L) + rec.getTotalMinutes());
            }
        }
        if (minutesByRate.isEmpty()) return "";
        StringBuilder sb = new StringBuilder();
        for (java.util.Map.Entry<Double, Long> entry : minutesByRate.entrySet()) {
            if (sb.length() > 0) sb.append(" • ");
            double r = entry.getKey();
            double hrs = roundToTwoDecimals(entry.getValue() / 60.0);
            com.example.worksync.data.model.WorkType wt = com.example.worksync.data.model.WorkType.fromKeyOrRate(null, r);
            String label = Math.abs(wt.getHourlyRate() - r) < 0.01
                    ? wt.getShortLabel()
                    : String.format(java.util.Locale.ENGLISH, "₹%.0f/hr", r);
            if (!label.contains("₹")) {
                label = String.format(java.util.Locale.ENGLISH, "%s ₹%.0f/hr", label, r);
            }
            sb.append(String.format(java.util.Locale.ENGLISH, "%s: %.1fh", label, hrs));
        }
        return sb.toString();
    }
}

