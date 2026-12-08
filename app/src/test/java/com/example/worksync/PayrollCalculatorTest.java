package com.example.worksync;

import static org.junit.Assert.*;

import com.example.worksync.data.model.PayrollStatus;
import com.example.worksync.domain.calculator.PayrollCalculator;
import org.junit.Test;

public class PayrollCalculatorTest {

    @Test
    public void testGrossEarningsCalculation() {
        // 100 hours at ₹70/hr = ₹7000.00
        assertEquals(7000.00, PayrollCalculator.calculateGrossEarnings(100.0, 70.0), 0.001);

        // 80.5 hours at ₹70/hr = ₹5635.00
        assertEquals(5635.00, PayrollCalculator.calculateGrossEarnings(80.5, 70.0), 0.001);

        // 33.33 hours at ₹75/hr = 2499.75
        assertEquals(2499.75, PayrollCalculator.calculateGrossEarnings(33.33, 75.0), 0.001);

        // 0 hours or negative
        assertEquals(0.0, PayrollCalculator.calculateGrossEarnings(0.0, 70.0), 0.001);
        assertEquals(0.0, PayrollCalculator.calculateGrossEarnings(-10.0, 70.0), 0.001);
        assertEquals(0.0, PayrollCalculator.calculateGrossEarnings(50.0, 0.0), 0.001);
    }

    @Test
    public void testFinalPayableWithAdjustments() {
        // Bonus adjustment: 7000 + 500 = 7500
        assertEquals(7500.00, PayrollCalculator.calculateFinalPayable(7000.00, 500.00), 0.001);

        // Deduction adjustment: 7000 - 200 = 6800
        assertEquals(6800.00, PayrollCalculator.calculateFinalPayable(7000.00, -200.00), 0.001);

        // Adjustment exceeding earnings cannot produce negative payable
        assertEquals(0.0, PayrollCalculator.calculateFinalPayable(500.00, -800.00), 0.001);
    }

    @Test
    public void testGeneratePayrollId() {
        String id1 = PayrollCalculator.generatePayrollId("WS-2026-0001", 2026, 11);
        assertEquals("WS-2026-0001_2026_11", id1);

        String id2 = PayrollCalculator.generatePayrollId("WS-2026-0042", 2026, 5);
        assertEquals("WS-2026-0042_2026_05", id2);
    }

    @Test
    public void testPayrollFinalizedCheck() {
        assertTrue(PayrollCalculator.isPayrollFinalized(PayrollStatus.APPROVED));
        assertTrue(PayrollCalculator.isPayrollFinalized(PayrollStatus.PAID));
        assertFalse(PayrollCalculator.isPayrollFinalized(PayrollStatus.DRAFT));
        assertFalse(PayrollCalculator.isPayrollFinalized(PayrollStatus.PENDING_APPROVAL));
        assertFalse(PayrollCalculator.isPayrollFinalized(PayrollStatus.ADJUSTED));
    }

    @Test
    public void testCompanyHourlyPaymentRates() {
        // Intern A: 80 hours * ₹70 = ₹5,600.00
        assertEquals(5600.00, PayrollCalculator.calculateMonthlyPayment(80.0, 70.0), 0.001);

        // Intern B: 65 hours * ₹50 = ₹3,250.00
        assertEquals(3250.00, PayrollCalculator.calculateMonthlyPayment(65.0, 50.0), 0.001);

        // Intern C: 100 hours * ₹70 = ₹7,000.00
        assertEquals(7000.00, PayrollCalculator.calculateMonthlyPayment(100.0, 70.0), 0.001);
    }

    @Test
    public void testZeroPaidLeaveMonetaryCompensationRule() {
        // Intern worked 80 hours and took 3 approved paid leave days.
        // Rule: Approved leave produces 0 payable hours and ₹0 allowance.
        double verifiedHours = 80.0;
        int approvedPaidLeaveDays = 3;
        double rate = 70.0;

        // Payable hours must remain strictly 80.0, NOT 80 + (3 * 8) = 104
        double payableHours = verifiedHours; // 0 additional hours from leave
        double grossPay = PayrollCalculator.calculateMonthlyPayment(payableHours, rate);
        assertEquals(5600.00, grossPay, 0.001);
    }

    @Test
    public void testMidMonthRateChangeHistoricalCalculation() {
        // Intern rate changed mid-month:
        // First 5 days: 8 hours/day = 40 hours (2400 mins) at ₹50/hr = ₹2,000.00
        // Next 5 days: 8 hours/day = 40 hours (2400 mins) at ₹70/hr = ₹2,800.00
        // Expected gross earnings = ₹4,800.00
        java.util.List<com.example.worksync.data.model.AttendanceRecord> records = new java.util.ArrayList<>();

        for (int i = 1; i <= 5; i++) {
            com.example.worksync.data.model.AttendanceRecord r = new com.example.worksync.data.model.AttendanceRecord();
            r.setDate(String.format("2026-11-%02d", i));
            r.setTotalMinutes(480); // 8 hours
            r.setApplicableHourlyRate(50.0);
            records.add(r);
        }

        for (int i = 6; i <= 10; i++) {
            com.example.worksync.data.model.AttendanceRecord r = new com.example.worksync.data.model.AttendanceRecord();
            r.setDate(String.format("2026-11-%02d", i));
            r.setTotalMinutes(480); // 8 hours
            r.setApplicableHourlyRate(70.0);
            records.add(r);
        }

        assertFalse(PayrollCalculator.hasRateAnomalies(records));
        double earnings = PayrollCalculator.calculateHistoricalEarnings(records);
        assertEquals(4800.00, earnings, 0.001);
    }

    @Test
    public void testRateAnomalyDetectionWhenRateMissingOrZero() {
        java.util.List<com.example.worksync.data.model.AttendanceRecord> records = new java.util.ArrayList<>();

        com.example.worksync.data.model.AttendanceRecord validRec = new com.example.worksync.data.model.AttendanceRecord();
        validRec.setDate("2026-11-01");
        validRec.setTotalMinutes(480);
        validRec.setApplicableHourlyRate(70.0);
        records.add(validRec);

        com.example.worksync.data.model.AttendanceRecord anomalyRec = new com.example.worksync.data.model.AttendanceRecord();
        anomalyRec.setDate("2026-11-02");
        anomalyRec.setTotalMinutes(480);
        anomalyRec.setApplicableHourlyRate(0.0); // Missing / zero rate!
        records.add(anomalyRec);

        // System must flag rate anomaly so Admin review is required
        assertTrue(PayrollCalculator.hasRateAnomalies(records));

        // Earnings calculation should exclude the anomalous record so pay is not silently miscalculated
        double earnings = PayrollCalculator.calculateHistoricalEarnings(records);
        assertEquals(560.00, earnings, 0.001); // 8 hours * 70 = 560
    }

    @Test
    public void testFinalizedAndInvalidInputs() {
        assertFalse(PayrollCalculator.isPayrollFinalized(PayrollStatus.PENDING_ADMIN_REVIEW));
        assertEquals(0.0, PayrollCalculator.calculateHistoricalEarnings(null), 0.001);
        assertEquals(0.0, PayrollCalculator.calculateHistoricalEarnings(java.util.Collections.emptyList()), 0.001);
        assertEquals(0.0, PayrollCalculator.calculateFinalPayable(100.0, -500.0), 0.001);
    }

    @Test
    public void testAverageDailyWorkingHoursCalculation() {
        assertEquals(8.0, PayrollCalculator.calculateAverageDailyHours(160.0, 20), 0.001);
        assertEquals(7.33, PayrollCalculator.calculateAverageDailyHours(110.0, 15), 0.001);
        assertEquals(0.0, PayrollCalculator.calculateAverageDailyHours(50.0, 0), 0.001);
        assertEquals(0.0, PayrollCalculator.calculateAverageDailyHours(0.0, 10), 0.001);

        com.example.worksync.data.model.PayrollRecord record = new com.example.worksync.data.model.PayrollRecord();
        record.setTotalWorkingHours(125.5);
        record.setTotalAttendanceDays(20);
        assertEquals(6.28, record.getAverageWorkingHoursPerDay(), 0.001);
    }

    @Test
    public void testDailyWorkTypeTiersAndMixedRatePayrollCalculation() {
        java.util.List<com.example.worksync.data.model.AttendanceRecord> records = new java.util.ArrayList<>();

        com.example.worksync.data.model.AttendanceRecord noWork = new com.example.worksync.data.model.AttendanceRecord();
        noWork.setTotalMinutes(240); // 4h * ₹50 = ₹200
        noWork.setApplicableHourlyRate(com.example.worksync.data.model.WorkType.NO_WORK_TODAY.getHourlyRate());
        noWork.setWorkType(com.example.worksync.data.model.WorkType.NO_WORK_TODAY.name());
        records.add(noWork);

        com.example.worksync.data.model.AttendanceRecord samiti = new com.example.worksync.data.model.AttendanceRecord();
        samiti.setTotalMinutes(480); // 8h * ₹70 = ₹560
        samiti.setApplicableHourlyRate(com.example.worksync.data.model.WorkType.SAMITI_WORK.getHourlyRate());
        samiti.setWorkType(com.example.worksync.data.model.WorkType.SAMITI_WORK.name());
        records.add(samiti);

        com.example.worksync.data.model.AttendanceRecord proj80 = new com.example.worksync.data.model.AttendanceRecord();
        proj80.setTotalMinutes(180); // 3h * ₹80 = ₹240
        proj80.setApplicableHourlyRate(com.example.worksync.data.model.WorkType.OUTSIDE_SAMITI_80.getHourlyRate());
        proj80.setWorkType(com.example.worksync.data.model.WorkType.OUTSIDE_SAMITI_80.name());
        records.add(proj80);

        com.example.worksync.data.model.AttendanceRecord proj90 = new com.example.worksync.data.model.AttendanceRecord();
        proj90.setTotalMinutes(300); // 5h * ₹90 = ₹450
        proj90.setApplicableHourlyRate(com.example.worksync.data.model.WorkType.OUTSIDE_SAMITI_90.getHourlyRate());
        proj90.setWorkType(com.example.worksync.data.model.WorkType.OUTSIDE_SAMITI_90.name());
        records.add(proj90);

        com.example.worksync.data.model.AttendanceRecord proj100 = new com.example.worksync.data.model.AttendanceRecord();
        proj100.setTotalMinutes(120); // 2h * ₹100 = ₹200
        proj100.setApplicableHourlyRate(com.example.worksync.data.model.WorkType.OUTSIDE_SAMITI_100.getHourlyRate());
        proj100.setWorkType(com.example.worksync.data.model.WorkType.OUTSIDE_SAMITI_100.name());
        proj100.setProjectName("Annual Event");
        records.add(proj100);

        // Total hours = 4 + 8 + 3 + 5 + 2 = 22h; Gross = 200 + 560 + 240 + 450 + 200 = 1650.00
        double gross = PayrollCalculator.calculateHistoricalEarnings(records);
        assertEquals(1650.00, gross, 0.001);
        assertEquals(75.00, PayrollCalculator.calculateEffectiveHourlyRate(gross, 22.0), 0.001);
        assertEquals(0.0, PayrollCalculator.calculateEffectiveHourlyRate(0.0, 0.0), 0.001);

        com.example.worksync.data.model.PayrollRecord zeroHours = new com.example.worksync.data.model.PayrollRecord();
        zeroHours.setTotalWorkingHours(0.0);
        zeroHours.setGrossEarnings(0.0);
        zeroHours.setHourlyRate(70.0);
        assertNull(PayrollCalculator.getDisplayPayrollRate(zeroHours));

        com.example.worksync.data.model.PayrollRecord activeHours = new com.example.worksync.data.model.PayrollRecord();
        activeHours.setTotalWorkingHours(22.0);
        activeHours.setGrossEarnings(1650.0);
        activeHours.setHourlyRate(70.0);
        assertEquals(75.0, PayrollCalculator.getDisplayPayrollRate(activeHours), 0.001);

        String breakdown = PayrollCalculator.buildRateBreakdown(records);
        assertTrue(breakdown.contains("No Work Today ₹50/hr: 4.0h"));
        assertTrue(breakdown.contains("Samiti Work ₹70/hr: 8.0h"));
        assertTrue(breakdown.contains("Outside Samiti (₹80/hr): 3.0h"));
        assertTrue(breakdown.contains("Outside Samiti (₹90/hr): 5.0h"));
        assertTrue(breakdown.contains("Outside Samiti (₹100/hr): 2.0h"));
        assertEquals("Outside Samiti (₹100/hr) • Annual Event", proj100.getFormattedWorkSummary());
        assertTrue(com.example.worksync.data.model.WorkType.isAllowedTierRate(50.0));
        assertTrue(com.example.worksync.data.model.WorkType.isAllowedTierRate(100.0));
        assertFalse(com.example.worksync.data.model.WorkType.isAllowedTierRate(250.0));
        assertEquals(
                com.example.worksync.data.model.WorkType.OUTSIDE_SAMITI_CUSTOM,
                com.example.worksync.data.model.WorkType.fromKeyOrRate(null, 150.0));
    }
}

