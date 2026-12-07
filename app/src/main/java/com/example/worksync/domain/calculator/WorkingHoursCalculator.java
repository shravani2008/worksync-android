package com.example.worksync.domain.calculator;

import com.example.worksync.data.model.AttendanceStatus;
import com.example.worksync.utils.DateTimeUtils;
import com.google.firebase.Timestamp;
import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * Pure domain calculation engine for WorkSync attendance and working hours.
 * Implements precise minute calculations, decimal hour conversions with documented rounding,
 * half-day / full-day status classifications, and missed checkout detection.
 */
public final class WorkingHoursCalculator {

    public static final long FULL_DAY_MINUTES_THRESHOLD = 480; // 8 hours
    public static final long HALF_DAY_MINUTES_THRESHOLD = 240; // 4 hours
    public static final long MISSED_CHECKOUT_ELAPSED_MINUTES = 720; // 12 hours max open shift

    private WorkingHoursCalculator() {}

    /**
     * Calculates working minutes between check-in and check-out.
     * Returns 0 if either timestamp is null or check-out is before check-in.
     */
    public static long calculateWorkingMinutes(Timestamp checkIn, Timestamp checkOut) {
        if (checkIn == null || checkOut == null) return 0;
        return DateTimeUtils.calculateMinutesBetween(checkIn, checkOut);
    }

    /**
     * Converts approved working minutes into decimal hours with precise 2-decimal rounding.
     * Formula: Working Hours = Approved Working Minutes / 60
     * Rounding policy: HALF_UP (e.g. 150 minutes -> 2.50 hours, 45 minutes -> 0.75 hours).
     */
    public static double calculateWorkingHours(long approvedMinutes) {
        if (approvedMinutes <= 0) return 0.0;
        BigDecimal minutes = BigDecimal.valueOf(approvedMinutes);
        BigDecimal divisor = BigDecimal.valueOf(60);
        return minutes.divide(divisor, 2, RoundingMode.HALF_UP).doubleValue();
    }

    /**
     * Determines whether an attendance record represents a full day, half day, or short shift.
     */
    public static String getShiftClassification(long totalMinutes) {
        if (totalMinutes >= FULL_DAY_MINUTES_THRESHOLD) {
            return "FULL_DAY";
        } else if (totalMinutes >= HALF_DAY_MINUTES_THRESHOLD) {
            return "HALF_DAY";
        } else {
            return "SHORT_SHIFT";
        }
    }

    /**
     * Detects if an active CHECKED_IN record has exceeded the maximum permissible shift
     * and qualifies as an INCOMPLETE missed checkout.
     */
    public static boolean isMissedCheckout(Timestamp checkIn, Timestamp checkOut, Timestamp currentTime) {
        if (checkIn == null) return false;
        if (checkOut != null) return false; // Already checked out

        Timestamp now = currentTime != null ? currentTime : Timestamp.now();
        long elapsedMinutes = DateTimeUtils.calculateMinutesBetween(checkIn, now);
        return elapsedMinutes >= MISSED_CHECKOUT_ELAPSED_MINUTES;
    }

    /**
     * Resolves the appropriate AttendanceStatus for a record.
     */
    public static AttendanceStatus evaluateStatus(Timestamp checkIn, Timestamp checkOut, boolean isCorrected, Timestamp currentTime) {
        if (checkIn == null) {
            return AttendanceStatus.NOT_CHECKED_IN;
        }
        if (checkOut != null) {
            return AttendanceStatus.COMPLETED;
        }
        if (isMissedCheckout(checkIn, null, currentTime)) {
            return AttendanceStatus.INCOMPLETE;
        }
        return AttendanceStatus.CHECKED_IN;
    }
}
