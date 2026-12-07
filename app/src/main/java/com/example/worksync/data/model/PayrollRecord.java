package com.example.worksync.data.model;

import com.google.firebase.Timestamp;
import com.google.firebase.firestore.Exclude;
import com.google.firebase.firestore.ServerTimestamp;
import java.io.Serializable;

/**
 * Monthly payroll record entity stored in Firestore 'payroll/{payrollId}' collection.
 * ID format: {internId}_{YYYY}_{MM}
 */
public class PayrollRecord implements Serializable {

    private String payrollId;
    private String internId;
    private String internName;
    private String departmentName;
    private int month; // 1-12
    private int year; // e.g. 2026
    private int totalAttendanceDays;
    private long totalWorkingMinutes;
    private double totalWorkingHours; // minutes / 60.0
    private int approvedLeaveDays;
    private int unpaidLeaveDays;
    private double hourlyRate;
    private String rateBreakdown;
    private double grossEarnings;
    private double adjustments;
    private String adjustmentReason;
    private double finalPayableAmount;
    private String payrollStatus; // DRAFT, PENDING_APPROVAL, PENDING_ADMIN_REVIEW, APPROVED, PAID, ADJUSTED
    private String paymentStatus; // UNPAID, PAID
    private Timestamp paymentDate;
    private String paymentReference; // Cheque / Bank UTR / Cash voucher number
    private boolean hasRateAnomalies;
    private int rateAnomalyCount;
    private java.util.List<String> rateAnomalyAttendanceIds;

    @ServerTimestamp
    private Timestamp generatedAt;
    private String approvedBy;
    private String paidBy;

    public PayrollRecord() {
        this.payrollStatus = PayrollStatus.DRAFT.name();
        this.paymentStatus = PaymentStatus.UNPAID.name();
        this.adjustments = 0.0;
        this.hasRateAnomalies = false;
        this.rateAnomalyCount = 0;
        this.rateAnomalyAttendanceIds = new java.util.ArrayList<>();
    }

    public String getPayrollId() {
        return payrollId;
    }

    public void setPayrollId(String payrollId) {
        this.payrollId = payrollId;
    }

    public String getInternId() {
        return internId;
    }

    public void setInternId(String internId) {
        this.internId = internId;
    }

    public String getInternName() {
        return internName;
    }

    public void setInternName(String internName) {
        this.internName = internName;
    }

    public String getDepartmentName() {
        return departmentName;
    }

    public void setDepartmentName(String departmentName) {
        this.departmentName = departmentName;
    }

    public int getMonth() {
        return month;
    }

    public void setMonth(int month) {
        this.month = month;
    }

    public int getYear() {
        return year;
    }

    public void setYear(int year) {
        this.year = year;
    }

    public int getTotalAttendanceDays() {
        return totalAttendanceDays;
    }

    public void setTotalAttendanceDays(int totalAttendanceDays) {
        this.totalAttendanceDays = totalAttendanceDays;
    }

    public long getTotalWorkingMinutes() {
        return totalWorkingMinutes;
    }

    public void setTotalWorkingMinutes(long totalWorkingMinutes) {
        this.totalWorkingMinutes = totalWorkingMinutes;
    }

    public double getTotalWorkingHours() {
        return totalWorkingHours;
    }

    public void setTotalWorkingHours(double totalWorkingHours) {
        this.totalWorkingHours = totalWorkingHours;
    }

    public int getApprovedLeaveDays() {
        return approvedLeaveDays;
    }

    public void setApprovedLeaveDays(int approvedLeaveDays) {
        this.approvedLeaveDays = approvedLeaveDays;
    }

    public int getUnpaidLeaveDays() {
        return unpaidLeaveDays;
    }

    public void setUnpaidLeaveDays(int unpaidLeaveDays) {
        this.unpaidLeaveDays = unpaidLeaveDays;
    }

    public double getHourlyRate() {
        return hourlyRate;
    }

    public void setHourlyRate(double hourlyRate) {
        this.hourlyRate = hourlyRate;
    }

    public double getGrossEarnings() {
        return grossEarnings;
    }

    public void setGrossEarnings(double grossEarnings) {
        this.grossEarnings = grossEarnings;
    }

    public double getAdjustments() {
        return adjustments;
    }

    public void setAdjustments(double adjustments) {
        this.adjustments = adjustments;
    }

    public String getAdjustmentReason() {
        return adjustmentReason;
    }

    public void setAdjustmentReason(String adjustmentReason) {
        this.adjustmentReason = adjustmentReason;
    }

    public double getFinalPayableAmount() {
        return finalPayableAmount;
    }

    public void setFinalPayableAmount(double finalPayableAmount) {
        this.finalPayableAmount = finalPayableAmount;
    }

    public String getPayrollStatus() {
        return payrollStatus;
    }

    public void setPayrollStatus(String payrollStatus) {
        this.payrollStatus = payrollStatus;
    }

    public PayrollStatus getStatus() {
        return PayrollStatus.fromString(payrollStatus);
    }

    public String getPaymentStatus() {
        return paymentStatus;
    }

    public void setPaymentStatus(String paymentStatus) {
        this.paymentStatus = paymentStatus;
    }

    public PaymentStatus getPayStatus() {
        return PaymentStatus.fromString(paymentStatus);
    }

    public Timestamp getPaymentDate() {
        return paymentDate;
    }

    public void setPaymentDate(Timestamp paymentDate) {
        this.paymentDate = paymentDate;
    }

    public String getPaymentReference() {
        return paymentReference;
    }

    public void setPaymentReference(String paymentReference) {
        this.paymentReference = paymentReference;
    }

    public String getRateBreakdown() {
        return rateBreakdown;
    }

    public void setRateBreakdown(String rateBreakdown) {
        this.rateBreakdown = rateBreakdown;
    }

    public Timestamp getGeneratedAt() {
        return generatedAt;
    }

    public void setGeneratedAt(Timestamp generatedAt) {
        this.generatedAt = generatedAt;
    }

    public String getApprovedBy() {
        return approvedBy;
    }

    public void setApprovedBy(String approvedBy) {
        this.approvedBy = approvedBy;
    }

    public String getPaidBy() {
        return paidBy;
    }

    public void setPaidBy(String paidBy) {
        this.paidBy = paidBy;
    }

    public boolean isHasRateAnomalies() {
        return hasRateAnomalies;
    }

    public void setHasRateAnomalies(boolean hasRateAnomalies) {
        this.hasRateAnomalies = hasRateAnomalies;
    }

    public int getRateAnomalyCount() {
        return rateAnomalyCount;
    }

    public void setRateAnomalyCount(int rateAnomalyCount) {
        this.rateAnomalyCount = rateAnomalyCount;
    }

    public java.util.List<String> getRateAnomalyAttendanceIds() {
        return rateAnomalyAttendanceIds;
    }

    public void setRateAnomalyAttendanceIds(java.util.List<String> rateAnomalyAttendanceIds) {
        this.rateAnomalyAttendanceIds = rateAnomalyAttendanceIds;
    }

    /**
     * Returns average working hours per worked attendance day for this monthly statement.
     */
    @Exclude
    public double getAverageWorkingHoursPerDay() {
        return com.example.worksync.domain.calculator.PayrollCalculator
                .calculateAverageDailyHours(totalWorkingHours, totalAttendanceDays);
    }
}

