package com.example.worksync;

import static org.junit.Assert.*;

import com.example.worksync.data.model.AttendanceStatus;
import com.example.worksync.domain.calculator.WorkingHoursCalculator;
import com.google.firebase.Timestamp;
import org.junit.Test;

public class WorkingHoursCalculatorTest {

    @Test
    public void testWorkingMinutesMath() {
        long base = 1700000000L;
        Timestamp in = new Timestamp(base, 0);
        Timestamp outHalfHour = new Timestamp(base + 1800, 0); // 30 mins
        Timestamp outOneHour = new Timestamp(base + 3600, 0); // 60 mins
        Timestamp outFullDay = new Timestamp(base + 28800, 0); // 480 mins (8 hours)

        assertEquals(30, WorkingHoursCalculator.calculateWorkingMinutes(in, outHalfHour));
        assertEquals(60, WorkingHoursCalculator.calculateWorkingMinutes(in, outOneHour));
        assertEquals(480, WorkingHoursCalculator.calculateWorkingMinutes(in, outFullDay));
    }

    @Test
    public void testDecimalHoursRounding() {
        // 30 mins -> 0.50 hrs
        assertEquals(0.50, WorkingHoursCalculator.calculateWorkingHours(30), 0.001);
        // 60 mins -> 1.00 hrs
        assertEquals(1.00, WorkingHoursCalculator.calculateWorkingHours(60), 0.001);
        // 150 mins -> 2.50 hrs
        assertEquals(2.50, WorkingHoursCalculator.calculateWorkingHours(150), 0.001);
        // 45 mins -> 0.75 hrs
        assertEquals(0.75, WorkingHoursCalculator.calculateWorkingHours(45), 0.001);
        // 20 mins -> 0.33 hrs
        assertEquals(0.33, WorkingHoursCalculator.calculateWorkingHours(20), 0.001);
        // 0 mins -> 0.00 hrs
        assertEquals(0.00, WorkingHoursCalculator.calculateWorkingHours(0), 0.001);
    }

    @Test
    public void testShiftClassification() {
        assertEquals("FULL_DAY", WorkingHoursCalculator.getShiftClassification(480));
        assertEquals("FULL_DAY", WorkingHoursCalculator.getShiftClassification(500));
        assertEquals("HALF_DAY", WorkingHoursCalculator.getShiftClassification(240));
        assertEquals("HALF_DAY", WorkingHoursCalculator.getShiftClassification(360));
        assertEquals("SHORT_SHIFT", WorkingHoursCalculator.getShiftClassification(200));
        assertEquals("SHORT_SHIFT", WorkingHoursCalculator.getShiftClassification(45));
    }

    @Test
    public void testMissedCheckoutDetection() {
        long base = 1700000000L;
        Timestamp in = new Timestamp(base, 0);

        // 8 hours later -> shift still open, NOT missed checkout yet (< 12 hours)
        Timestamp time8h = new Timestamp(base + (8 * 3600), 0);
        assertFalse(WorkingHoursCalculator.isMissedCheckout(in, null, time8h));

        // 12 hours and 1 minute later -> exceeds threshold, flagged as missed checkout
        Timestamp time12h = new Timestamp(base + (12 * 3600) + 60, 0);
        assertTrue(WorkingHoursCalculator.isMissedCheckout(in, null, time12h));

        // If checkout timestamp exists, it is never a missed checkout
        Timestamp out = new Timestamp(base + (8 * 3600), 0);
        assertFalse(WorkingHoursCalculator.isMissedCheckout(in, out, time12h));
    }

    @Test
    public void testStatusEvaluation() {
        long base = 1700000000L;
        Timestamp in = new Timestamp(base, 0);
        Timestamp out = new Timestamp(base + 1800, 0);
        Timestamp nowRecent = new Timestamp(base + 3600, 0);
        Timestamp nowOld = new Timestamp(base + (14 * 3600), 0);

        assertEquals(AttendanceStatus.NOT_CHECKED_IN, WorkingHoursCalculator.evaluateStatus(null, null, false, nowRecent));
        assertEquals(AttendanceStatus.CHECKED_IN, WorkingHoursCalculator.evaluateStatus(in, null, false, nowRecent));
        assertEquals(AttendanceStatus.COMPLETED, WorkingHoursCalculator.evaluateStatus(in, out, false, nowRecent));
        assertEquals(AttendanceStatus.INCOMPLETE, WorkingHoursCalculator.evaluateStatus(in, null, false, nowOld));
    }
}
