package com.example.worksync;

import static org.junit.Assert.*;

import com.example.worksync.data.model.LeaveRequest;
import com.example.worksync.data.model.LeaveStatus;
import com.example.worksync.data.model.LeaveType;
import com.example.worksync.domain.validator.LeavePolicyValidator;
import com.example.worksync.utils.DateTimeUtils;
import com.google.firebase.Timestamp;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import org.junit.Test;

public class LeavePolicyValidatorTest {

    @Test
    public void testCalculateTotalDays() {
        Timestamp start = DateTimeUtils.fromLocalDate(LocalDate.of(2026, 12, 1));
        Timestamp sameEnd = DateTimeUtils.fromLocalDate(LocalDate.of(2026, 12, 1));
        Timestamp threeDaysEnd = DateTimeUtils.fromLocalDate(LocalDate.of(2026, 12, 3));
        Timestamp invalidEnd = DateTimeUtils.fromLocalDate(LocalDate.of(2026, 11, 28));

        assertEquals(1, LeavePolicyValidator.calculateTotalDays(start, sameEnd));
        assertEquals(3, LeavePolicyValidator.calculateTotalDays(start, threeDaysEnd));
        assertEquals(0, LeavePolicyValidator.calculateTotalDays(start, invalidEnd));
        assertEquals(0, LeavePolicyValidator.calculateTotalDays(null, threeDaysEnd));
        assertEquals(0, LeavePolicyValidator.calculateTotalDays(start, null));
    }

    @Test
    public void testSundayAndHolidayExclusion() {
        // Range: 2026-11-27 (Friday) to 2026-11-30 (Monday)
        // Spans: Friday (working), Saturday (working), Sunday (weekly holiday), Monday (working)
        Timestamp start = DateTimeUtils.fromLocalDate(LocalDate.of(2026, 11, 27));
        Timestamp end = DateTimeUtils.fromLocalDate(LocalDate.of(2026, 11, 30));

        // Sunday excluded -> 3 working days (not 4 calendar days)
        int daysWithoutHoliday = LeavePolicyValidator.calculateTotalDays(start, end);
        assertEquals(3, daysWithoutHoliday);

        // Monday 2026-11-30 declared company holiday -> Sunday + Monday excluded -> 2 working days
        List<String> holidays = Collections.singletonList("2026-11-30");
        int daysWithHoliday = LeavePolicyValidator.calculateTotalDays(start, end, holidays);
        assertEquals(2, daysWithHoliday);
    }

    @Test
    public void testHasDateOverlap() {
        // Existing leave: 2026-12-05 to 2026-12-07 (APPROVED)
        LeaveRequest existingApproved = new LeaveRequest();
        existingApproved.setRequestId("req-1");
        existingApproved.setStartDate(DateTimeUtils.fromLocalDate(LocalDate.of(2026, 12, 5)));
        existingApproved.setEndDate(DateTimeUtils.fromLocalDate(LocalDate.of(2026, 12, 7)));
        existingApproved.setStatus(LeaveStatus.APPROVED.name());

        // Existing leave: 2026-12-10 to 2026-12-12 (REJECTED)
        LeaveRequest existingRejected = new LeaveRequest();
        existingRejected.setRequestId("req-2");
        existingRejected.setStartDate(DateTimeUtils.fromLocalDate(LocalDate.of(2026, 12, 10)));
        existingRejected.setEndDate(DateTimeUtils.fromLocalDate(LocalDate.of(2026, 12, 12)));
        existingRejected.setStatus(LeaveStatus.REJECTED.name());

        List<LeaveRequest> existingList = new ArrayList<>();
        existingList.add(existingApproved);
        existingList.add(existingRejected);

        // Test 1: Exact overlap
        Timestamp req1Start = DateTimeUtils.fromLocalDate(LocalDate.of(2026, 12, 5));
        Timestamp req1End = DateTimeUtils.fromLocalDate(LocalDate.of(2026, 12, 6));
        assertTrue(LeavePolicyValidator.hasDateOverlap(req1Start, req1End, existingList));

        // Test 2: Overlap crossing start boundary (2026-12-04 to 2026-12-05)
        Timestamp req2Start = DateTimeUtils.fromLocalDate(LocalDate.of(2026, 12, 4));
        Timestamp req2End = DateTimeUtils.fromLocalDate(LocalDate.of(2026, 12, 5));
        assertTrue(LeavePolicyValidator.hasDateOverlap(req2Start, req2End, existingList));

        // Test 3: Overlap with rejected leave should NOT count
        Timestamp req3Start = DateTimeUtils.fromLocalDate(LocalDate.of(2026, 12, 10));
        Timestamp req3End = DateTimeUtils.fromLocalDate(LocalDate.of(2026, 12, 11));
        assertFalse(LeavePolicyValidator.hasDateOverlap(req3Start, req3End, existingList));

        // Test 4: Completely separate date (2026-12-01 to 2026-12-03)
        Timestamp req4Start = DateTimeUtils.fromLocalDate(LocalDate.of(2026, 12, 1));
        Timestamp req4End = DateTimeUtils.fromLocalDate(LocalDate.of(2026, 12, 3));
        assertFalse(LeavePolicyValidator.hasDateOverlap(req4Start, req4End, existingList));
    }

    @Test
    public void testSufficientBalance() {
        // Emergency leave
        assertTrue(LeavePolicyValidator.hasSufficientBalance(LeaveType.EMERGENCY, 1, 0, 2));
        assertFalse(LeavePolicyValidator.hasSufficientBalance(LeaveType.EMERGENCY, 3, 0, 2));

        // Unpaid leave - always true (no quota limit, ₹0 pay)
        assertTrue(LeavePolicyValidator.hasSufficientBalance(LeaveType.UNPAID, 10, 0, 0));
    }
}
