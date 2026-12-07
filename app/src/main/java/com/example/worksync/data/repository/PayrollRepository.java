package com.example.worksync.data.repository;

import androidx.annotation.NonNull;
import com.example.worksync.data.model.AttendanceRecord;
import com.example.worksync.data.model.AuditLog;
import com.example.worksync.data.model.Intern;
import com.example.worksync.data.model.LeaveRequest;
import com.example.worksync.data.model.LeaveStatus;
import com.example.worksync.data.model.LeaveType;
import com.example.worksync.data.model.PaymentStatus;
import com.example.worksync.data.model.PayrollRecord;
import com.example.worksync.data.model.PayrollStatus;
import com.example.worksync.domain.calculator.PayrollCalculator;
import com.example.worksync.utils.Constants;
import com.example.worksync.utils.DateTimeUtils;
import com.google.firebase.Timestamp;
import com.google.firebase.firestore.DocumentReference;
import com.google.firebase.firestore.FieldValue;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.Query;
import com.google.firebase.firestore.WriteBatch;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public class PayrollRepository {

    public interface PayrollCallback<T> {
        void onSuccess(T data);
        void onError(String errorMessage);
    }

    private final FirebaseFirestore db;

    public PayrollRepository() {
        this.db = FirebaseFirestore.getInstance();
    }

    public PayrollRepository(FirebaseFirestore firestore) {
        this.db = firestore;
    }

    /**
     * Fetches monthly payroll history for a specific intern, sorted newest to oldest.
     */
    public void getInternPayrollHistory(@NonNull String internId, @NonNull PayrollCallback<List<PayrollRecord>> callback) {
        db.collection(Constants.COLLECTION_PAYROLL)
                .whereEqualTo("internId", internId)
                .get()
                .addOnSuccessListener(queryDocumentSnapshots -> {
                    List<PayrollRecord> records = new ArrayList<>();
                    if (queryDocumentSnapshots != null) {
                        records = queryDocumentSnapshots.toObjects(PayrollRecord.class);
                    }
                    records.sort((r1, r2) -> {
                        int comp1 = r1.getYear() * 100 + r1.getMonth();
                        int comp2 = r2.getYear() * 100 + r2.getMonth();
                        return Integer.compare(comp2, comp1); // descending
                    });
                    callback.onSuccess(records);
                })
                .addOnFailureListener(e -> callback.onError(e.getMessage()));
    }

    /**
     * Fetches all payroll records for all interns for a specified year and month.
     */
    public void getMonthlyPayrollForAdmin(int year, int month, @NonNull PayrollCallback<List<PayrollRecord>> callback) {
        db.collection(Constants.COLLECTION_PAYROLL)
                .whereEqualTo("year", year)
                .whereEqualTo("month", month)
                .get()
                .addOnSuccessListener(queryDocumentSnapshots -> {
                    List<PayrollRecord> records = new ArrayList<>();
                    if (queryDocumentSnapshots != null) {
                        records = queryDocumentSnapshots.toObjects(PayrollRecord.class);
                    }
                    records.sort((r1, r2) -> {
                        String n1 = r1.getInternName() != null ? r1.getInternName() : "";
                        String n2 = r2.getInternName() != null ? r2.getInternName() : "";
                        return n1.compareToIgnoreCase(n2);
                    });
                    callback.onSuccess(records);
                })
                .addOnFailureListener(e -> callback.onError(e.getMessage()));
    }

    /**
     * Calculates monthly stipend statements for all active interns directly in Firestore.
     */
    public void generateMonthlyPayrollBatch(int year, int month, @NonNull String adminUid, @NonNull PayrollCallback<Integer> callback) {
        directGenerateMonthlyPayrollBatch(year, month, adminUid, callback);
    }

    private void directGenerateMonthlyPayrollBatch(int year, int month, @NonNull String adminUid, @NonNull PayrollCallback<Integer> callback) {
        YearMonth ym = YearMonth.of(year, month);
        String monthStart = ym.atDay(1).toString();
        String monthEnd = ym.atEndOfMonth().toString();

        db.collection(Constants.COLLECTION_INTERNS).get()
                .addOnSuccessListener(internSnap -> {
                    List<Intern> interns = internSnap != null ? internSnap.toObjects(Intern.class) : new ArrayList<>();
                    if (interns.isEmpty()) {
                        callback.onSuccess(0);
                        return;
                    }

                    db.collection(Constants.COLLECTION_ATTENDANCE).get()
                            .addOnSuccessListener(attSnap -> {
                                List<AttendanceRecord> allAttendance = attSnap != null ? attSnap.toObjects(AttendanceRecord.class) : new ArrayList<>();

                                db.collection(Constants.COLLECTION_LEAVE_REQUESTS)
                                        .whereEqualTo("status", LeaveStatus.APPROVED.name())
                                        .get()
                                        .addOnSuccessListener(leaveSnap -> {
                                            List<LeaveRequest> approvedLeaves = leaveSnap != null ? leaveSnap.toObjects(LeaveRequest.class) : new ArrayList<>();

                                            db.collection(Constants.COLLECTION_PAYROLL)
                                                    .whereEqualTo("year", year)
                                                    .whereEqualTo("month", month)
                                                    .get()
                                                    .addOnSuccessListener(existingPayrollSnap -> {
                                                        Map<String, PayrollRecord> existingMap = new HashMap<>();
                                                        if (existingPayrollSnap != null) {
                                                            for (PayrollRecord rec : existingPayrollSnap.toObjects(PayrollRecord.class)) {
                                                                if (rec.getPayrollId() != null) {
                                                                    existingMap.put(rec.getPayrollId(), rec);
                                                                }
                                                            }
                                                        }

                                                        WriteBatch batch = db.batch();
                                                        int generatedCount = 0;

                                                        for (Intern intern : interns) {
                                                            if (intern == null || intern.getInternId() == null) continue;
                                                            String internId = intern.getInternId();

                                                            List<AttendanceRecord> monthRecords = new ArrayList<>();
                                                            long totalMinutes = 0;
                                                            int attendanceDays = 0;
                                                            for (AttendanceRecord ar : allAttendance) {
                                                                if (ar != null && internId.equals(ar.getInternId())
                                                                        && ar.getDate() != null
                                                                        && ar.getDate().compareTo(monthStart) >= 0
                                                                        && ar.getDate().compareTo(monthEnd) <= 0) {
                                                                    monthRecords.add(ar);
                                                                    if (ar.getTotalMinutes() > 0) {
                                                                        attendanceDays++;
                                                                        totalMinutes += ar.getTotalMinutes();
                                                                    }
                                                                }
                                                            }

                                                            boolean isActive = "ACTIVE".equalsIgnoreCase(intern.getStatus());
                                                            if (!isActive && monthRecords.isEmpty()) {
                                                                continue;
                                                            }

                                                            String payrollId = PayrollCalculator.generatePayrollId(internId, year, month);
                                                            PayrollRecord existing = existingMap.get(payrollId);
                                                            if (existing != null && PayrollCalculator.isPayrollFinalized(existing.getStatus())) {
                                                                continue; // Preserve immutable APPROVED / PAID statements
                                                            }

                                                            int paidOrEmergencyLeaveDays = 0;
                                                            int unpaidLeaveDays = 0;
                                                            for (LeaveRequest lr : approvedLeaves) {
                                                                if (lr != null && internId.equals(lr.getInternId()) && lr.getStartDate() != null) {
                                                                    String leaveDate = DateTimeUtils.formatDateString(lr.getStartDate());
                                                                    if (leaveDate.compareTo(monthStart) >= 0 && leaveDate.compareTo(monthEnd) <= 0) {
                                                                        if (LeaveType.UNPAID.name().equalsIgnoreCase(lr.getLeaveType())) {
                                                                            unpaidLeaveDays += lr.getTotalDays();
                                                                        } else {
                                                                            paidOrEmergencyLeaveDays += lr.getTotalDays();
                                                                        }
                                                                    }
                                                                }
                                                            }

                                                            double totalHours = PayrollCalculator.roundToTwoDecimals(totalMinutes / 60.0);
                                                            boolean hasAnomalies = PayrollCalculator.hasRateAnomalies(monthRecords);
                                                            List<String> anomalyIds = new ArrayList<>();
                                                            for (AttendanceRecord mr : monthRecords) {
                                                                if (mr.getTotalMinutes() > 0 && mr.getApplicableHourlyRate() <= 0 && mr.getAttendanceId() != null) {
                                                                    anomalyIds.add(mr.getAttendanceId());
                                                                }
                                                            }

                                                            double grossEarnings = PayrollCalculator.calculateHistoricalEarnings(monthRecords);
                                                            double fallbackRate = intern.getHourlyRate() > 0 ? intern.getHourlyRate() : Constants.DEFAULT_HOURLY_RATE;
                                                            double effectiveRate = PayrollCalculator.calculateEffectiveHourlyRate(grossEarnings, totalHours, fallbackRate);
                                                            String rateBreakdown = PayrollCalculator.buildRateBreakdown(monthRecords);
                                                            double adjustments = existing != null ? existing.getAdjustments() : 0.0;
                                                            double netPayable = PayrollCalculator.calculateFinalPayable(grossEarnings, adjustments);

                                                            Map<String, Object> recordMap = new HashMap<>();
                                                            recordMap.put("payrollId", payrollId);
                                                            recordMap.put("internId", internId);
                                                            recordMap.put("internName", intern.getFullName() != null ? intern.getFullName() : "Intern");
                                                            recordMap.put("departmentName", intern.getDepartmentName() != null ? intern.getDepartmentName() : "Digital Team");
                                                            recordMap.put("month", month);
                                                            recordMap.put("year", year);
                                                            recordMap.put("totalAttendanceDays", attendanceDays);
                                                            recordMap.put("totalWorkingMinutes", totalMinutes);
                                                            recordMap.put("totalWorkingHours", totalHours);
                                                            recordMap.put("approvedLeaveDays", paidOrEmergencyLeaveDays);
                                                            recordMap.put("unpaidLeaveDays", unpaidLeaveDays);
                                                            recordMap.put("hourlyRate", effectiveRate);
                                                            recordMap.put("rateBreakdown", rateBreakdown);
                                                            recordMap.put("grossEarnings", grossEarnings);
                                                            recordMap.put("adjustments", adjustments);
                                                            recordMap.put("adjustmentReason", existing != null ? existing.getAdjustmentReason() : null);
                                                            recordMap.put("finalPayableAmount", netPayable);
                                                            recordMap.put("payrollStatus", hasAnomalies ? PayrollStatus.PENDING_ADMIN_REVIEW.name() : PayrollStatus.PENDING_APPROVAL.name());
                                                            recordMap.put("paymentStatus", PaymentStatus.UNPAID.name());
                                                            recordMap.put("hasRateAnomalies", hasAnomalies);
                                                            recordMap.put("rateAnomalyCount", anomalyIds.size());
                                                            recordMap.put("rateAnomalyAttendanceIds", anomalyIds);
                                                            recordMap.put("generatedAt", FieldValue.serverTimestamp());
                                                            recordMap.put("generatedBy", adminUid);

                                                            batch.set(db.collection(Constants.COLLECTION_PAYROLL).document(payrollId), recordMap);
                                                            generatedCount++;
                                                        }

                                                        if (generatedCount == 0) {
                                                            callback.onSuccess(0);
                                                            return;
                                                        }

                                                        final int totalGenerated = generatedCount;
                                                        batch.commit()
                                                                .addOnSuccessListener(unused -> {
                                                                    com.example.worksync.utils.AuditLogger.logAdminAction(
                                                                            adminUid, "PAYROLL_BATCH_GENERATED", "PAYROLL",
                                                                            String.format(Locale.ENGLISH, "%04d_%02d", year, month),
                                                                            "Calculated monthly stipend for " + totalGenerated + " students.");
                                                                    callback.onSuccess(totalGenerated);
                                                                })
                                                                .addOnFailureListener(e -> callback.onError("Failed to save generated payroll: " + e.getMessage()));
                                                    })
                                                    .addOnFailureListener(e -> callback.onError("Failed to read existing payroll: " + e.getMessage()));
                                        })
                                        .addOnFailureListener(e -> callback.onError("Failed to load approved leaves: " + e.getMessage()));
                            })
                            .addOnFailureListener(e -> callback.onError("Failed to load attendance records: " + e.getMessage()));
                })
                .addOnFailureListener(e -> callback.onError("Failed to load interns: " + e.getMessage()));
    }

    /**
     * Approves a payroll statement directly in Firestore.
     */
    public void approvePayroll(@NonNull String payrollId, @NonNull String adminUid, @NonNull PayrollCallback<Void> callback) {
        directApprovePayroll(payrollId, adminUid, callback);
    }

    private void directApprovePayroll(@NonNull String payrollId, @NonNull String adminUid, @NonNull PayrollCallback<Void> callback) {
        DocumentReference ref = db.collection(Constants.COLLECTION_PAYROLL).document(payrollId);
        ref.get().addOnSuccessListener(snap -> {
            if (!snap.exists()) {
                callback.onError("Payroll record not found.");
                return;
            }
            PayrollRecord r = snap.toObject(PayrollRecord.class);
            if (r != null && (r.isHasRateAnomalies() || r.getStatus() == PayrollStatus.PENDING_ADMIN_REVIEW)) {
                callback.onError("Cannot approve statement with unresolved hourly rate anomalies.");
                return;
            }
            if (r != null && PayrollCalculator.isPayrollFinalized(r.getStatus())) {
                callback.onError("Payroll statement is already finalized (" + r.getPayrollStatus() + ").");
                return;
            }
            Map<String, Object> update = new HashMap<>();
            update.put("payrollStatus", PayrollStatus.APPROVED.name());
            update.put("approvedBy", adminUid);
            update.put("approvedAt", FieldValue.serverTimestamp());
            update.put("updatedAt", FieldValue.serverTimestamp());
            ref.update(update)
                    .addOnSuccessListener(aVoid -> {
                        com.example.worksync.utils.AuditLogger.logAdminAction(
                                adminUid, "PAYROLL_APPROVED", "PAYROLL", payrollId, "Approved student monthly stipend slip.");
                        callback.onSuccess(null);
                    })
                    .addOnFailureListener(e -> callback.onError("Failed to approve payroll: " + e.getMessage()));
        }).addOnFailureListener(e -> callback.onError("Failed to verify payroll record: " + e.getMessage()));
    }

    /**
     * Records payment settlement for an approved payroll record directly in Firestore.
     */
    public void recordPayment(@NonNull String payrollId,
                              @NonNull String paymentReference,
                              @NonNull String adminUid,
                              @NonNull PayrollCallback<Void> callback) {
        directRecordPayment(payrollId, paymentReference, adminUid, callback);
    }

    private void directRecordPayment(@NonNull String payrollId, @NonNull String paymentReference, @NonNull String adminUid, @NonNull PayrollCallback<Void> callback) {
        Map<String, Object> update = new HashMap<>();
        update.put("payrollStatus", PayrollStatus.PAID.name());
        update.put("paymentStatus", PaymentStatus.PAID.name());
        update.put("paymentReference", paymentReference);
        update.put("paymentDate", FieldValue.serverTimestamp());
        update.put("paidBy", adminUid);
        update.put("updatedAt", FieldValue.serverTimestamp());
        db.collection(Constants.COLLECTION_PAYROLL).document(payrollId)
                .update(update)
                .addOnSuccessListener(aVoid -> {
                    com.example.worksync.utils.AuditLogger.logAdminAction(
                            adminUid, "PAYROLL_PAID", "PAYROLL", payrollId,
                            "Marked stipend as PAID. Payment Ref: " + paymentReference);
                    callback.onSuccess(null);
                })
                .addOnFailureListener(e -> callback.onError("Failed to record payment: " + e.getMessage()));
    }

    /**
     * Applies bonus or deduction adjustment to a payroll record directly in Firestore.
     */
    public void applyAdjustment(@NonNull String payrollId,
                                double adjustmentAmount,
                                @NonNull String reason,
                                @NonNull String adminUid,
                                @NonNull PayrollCallback<Void> callback) {
        directApplyAdjustment(payrollId, adjustmentAmount, reason, adminUid, callback);
    }

    private void directApplyAdjustment(@NonNull String payrollId, double adjustmentAmount, @NonNull String reason, @NonNull String adminUid, @NonNull PayrollCallback<Void> callback) {
        DocumentReference ref = db.collection(Constants.COLLECTION_PAYROLL).document(payrollId);
        ref.get().addOnSuccessListener(snapshot -> {
            if (!snapshot.exists()) {
                callback.onError("Payroll record not found.");
                return;
            }
            PayrollRecord r = snapshot.toObject(PayrollRecord.class);
            if (r == null) {
                callback.onError("Failed to parse payroll record.");
                return;
            }
            if (PayrollCalculator.isPayrollFinalized(r.getStatus())) {
                callback.onError("Cannot adjust a finalized payroll record (" + r.getPayrollStatus() + ").");
                return;
            }
            double newAdj = PayrollCalculator.roundToTwoDecimals(r.getAdjustments() + adjustmentAmount);
            double newNet = PayrollCalculator.calculateFinalPayable(r.getGrossEarnings(), newAdj);
            Map<String, Object> update = new HashMap<>();
            update.put("adjustments", newAdj);
            update.put("finalPayableAmount", newNet);
            update.put("adjustmentReason", reason.trim());
            update.put("updatedAt", FieldValue.serverTimestamp());
            ref.update(update)
                    .addOnSuccessListener(aVoid -> {
                        com.example.worksync.utils.AuditLogger.logAdminAction(
                                adminUid, "PAYROLL_ADJUSTED", "PAYROLL", payrollId,
                                String.format(Locale.ENGLISH, "Applied stipend adjustment ₹%.2f. Reason: %s",
                                        adjustmentAmount, reason.trim()));
                        callback.onSuccess(null);
                    })
                    .addOnFailureListener(e -> callback.onError("Failed to apply adjustment: " + e.getMessage()));
        }).addOnFailureListener(e -> callback.onError("Failed to fetch payroll record: " + e.getMessage()));
    }
}
