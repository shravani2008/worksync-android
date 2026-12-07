package com.example.worksync.domain.validator;

import com.example.worksync.data.model.LeaveRequest;
import com.example.worksync.data.model.LeaveStatus;
import com.example.worksync.data.model.LeaveType;
import com.example.worksync.utils.DateTimeUtils;
import com.google.firebase.Timestamp;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;

/**
 * Pure domain logic for validating leave requests, quota limits, and overlapping date ranges.
 */
public final class LeavePolicyValidator {

    private LeavePolicyValidator() {}

    /**
     * Calculates net working days between start and end date,
     * excluding Sundays (weekly holidays).
     */
    public static int calculateTotalDays(Timestamp startDate, Timestamp endDate) {
        return calculateTotalDays(startDate, endDate, null);
    }

    /**
     * Calculates net working days between start and end date,
     * strictly excluding Sundays (weekly holidays) and recognized company holidays.
     * E.g., if a date range spans Friday to Monday, Sunday is excluded, yielding 3 working days.
     */
    public static int calculateTotalDays(Timestamp startDate, Timestamp endDate, List<String> holidayDates) {
        if (startDate == null || endDate == null) return 0;
        if (startDate.compareTo(endDate) > 0) return 0;

        LocalDate start = DateTimeUtils.toLocalDate(startDate);
        LocalDate end = DateTimeUtils.toLocalDate(endDate);

        int workingDays = 0;
        LocalDate current = start;
        while (!current.isAfter(end)) {
            // Exclude Sundays
            if (current.getDayOfWeek() != java.time.DayOfWeek.SUNDAY) {
                String dateStr = current.toString(); // YYYY-MM-DD
                if (holidayDates == null || !holidayDates.contains(dateStr)) {
                    workingDays++;
                }
            }
            current = current.plusDays(1);
        }
        return workingDays;
    }

    /**
     * Checks if requested start and end dates overlap with any active (PENDING or APPROVED) leave requests.
     */
    public static boolean hasDateOverlap(Timestamp newStart, Timestamp newEnd, List<LeaveRequest> existingLeaves) {
        if (newStart == null || newEnd == null || existingLeaves == null) return false;

        LocalDate reqStart = DateTimeUtils.toLocalDate(newStart);
        LocalDate reqEnd = DateTimeUtils.toLocalDate(newEnd);

        for (LeaveRequest existing : existingLeaves) {
            LeaveStatus status = existing.getLeaveStatus();
            if (status != LeaveStatus.PENDING && status != LeaveStatus.APPROVED) {
                continue; // Ignore cancelled or rejected leaves
            }

            if (existing.getStartDate() == null || existing.getEndDate() == null) continue;

            LocalDate exStart = DateTimeUtils.toLocalDate(existing.getStartDate());
            LocalDate exEnd = DateTimeUtils.toLocalDate(existing.getEndDate());

            // Overlap condition: (StartA <= EndB) and (EndA >= StartB)
            if (!reqStart.isAfter(exEnd) && !reqEnd.isBefore(exStart)) {
                return true; // Overlap detected
            }
        }
        return false;
    }

    /**
     * Validates if intern has sufficient balance for the selected leave type.
     */
    public static boolean hasSufficientBalance(LeaveType type, int requestedDays, int paidBalance, int emergencyBalance) {
        if (type == LeaveType.UNPAID) {
            return true; // Unpaid leave has no quota limit
        }
        if (type == LeaveType.EMERGENCY) {
            return emergencyBalance >= requestedDays;
        }
        return false;
    }
}
