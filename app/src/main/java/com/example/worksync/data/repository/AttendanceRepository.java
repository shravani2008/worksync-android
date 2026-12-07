package com.example.worksync.data.repository;

import androidx.annotation.NonNull;
import com.example.worksync.data.model.AttendanceRecord;
import com.example.worksync.data.model.AttendanceStatus;
import com.example.worksync.data.model.AuditLog;
import com.example.worksync.data.model.WorkType;
import com.example.worksync.domain.calculator.WorkingHoursCalculator;
import com.example.worksync.utils.Constants;
import com.example.worksync.utils.DateTimeUtils;
import com.google.firebase.Timestamp;
import com.google.firebase.firestore.DocumentReference;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FieldValue;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.ListenerRegistration;
import com.google.firebase.firestore.Query;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Repository for attendance history queries, real-time live attendance monitoring,
 * and audited administrator attendance corrections.
 */
public class AttendanceRepository {

    public interface AttendanceCallback<T> {
        void onSuccess(T data);
        void onError(String errorMessage);
    }

    private final FirebaseFirestore firestore;

    public AttendanceRepository() {
        this.firestore = FirebaseFirestore.getInstance();
    }

    public AttendanceRepository(FirebaseFirestore firestore) {
        this.firestore = firestore;
    }

    /**
     * Retrieves today's attendance record for an intern.
     */
    public void getTodayAttendance(@NonNull String internId, @NonNull AttendanceCallback<AttendanceRecord> callback) {
        String today = DateTimeUtils.getTodayDateString();
        String docId = internId + "_" + today;

        firestore.collection(Constants.COLLECTION_ATTENDANCE).document(docId).get()
                .addOnSuccessListener(doc -> {
                    if (doc.exists()) {
                        AttendanceRecord record = doc.toObject(AttendanceRecord.class);
                        if (record != null) {
                            record.setAttendanceId(doc.getId());
                            callback.onSuccess(record);
                            return;
                        }
                    }
                    callback.onSuccess(null);
                })
                .addOnFailureListener(e -> callback.onError("Failed to load today's attendance: " + e.getMessage()));
    }

    /**
     * Attaches a real-time listener to today's attendance record.
     */
    public ListenerRegistration listenToTodayAttendance(@NonNull String internId, @NonNull AttendanceCallback<AttendanceRecord> callback) {
        String today = DateTimeUtils.getTodayDateString();
        String docId = internId + "_" + today;

        return firestore.collection(Constants.COLLECTION_ATTENDANCE).document(docId)
                .addSnapshotListener((doc, error) -> {
                    if (error != null) {
                        callback.onError(error.getMessage());
                        return;
                    }
                    if (doc != null && doc.exists()) {
                        AttendanceRecord record = doc.toObject(AttendanceRecord.class);
                        if (record != null) {
                            record.setAttendanceId(doc.getId());
                            callback.onSuccess(record);
                            return;
                        }
                    }
                    callback.onSuccess(null);
                });
    }

    /**
     * Fetches attendance history for an individual intern ordered by date descending.
     */
    public void getInternAttendanceHistory(@NonNull String internId, @NonNull AttendanceCallback<List<AttendanceRecord>> callback) {
        firestore.collection(Constants.COLLECTION_ATTENDANCE)
                .whereEqualTo("internId", internId)
                .get()
                .addOnSuccessListener(querySnapshot -> {
                    List<AttendanceRecord> list = new ArrayList<>();
                    if (querySnapshot != null) {
                        for (DocumentSnapshot doc : querySnapshot.getDocuments()) {
                            AttendanceRecord record = doc.toObject(AttendanceRecord.class);
                            if (record != null) {
                                record.setAttendanceId(doc.getId());
                                list.add(record);
                            }
                        }
                    }
                    // Sort descending by date in memory (resilient against missing composite indexes)
                    list.sort((a, b) -> {
                        String d1 = a.getDate() != null ? a.getDate() : "";
                        String d2 = b.getDate() != null ? b.getDate() : "";
                        return d2.compareTo(d1);
                    });
                    callback.onSuccess(list);
                })
                .addOnFailureListener(e -> callback.onError("Failed to fetch attendance history: " + e.getMessage()));
    }

    /**
     * Fetches attendance records for an individual intern within a specific calendar month (YYYY-MM).
     */
    public void getInternAttendanceForMonth(@NonNull String internId,
                                            int year,
                                            int month,
                                            @NonNull AttendanceCallback<List<AttendanceRecord>> callback) {
        java.time.YearMonth ym = java.time.YearMonth.of(year, month);
        String startDate = ym.atDay(1).toString();
        String endDate = ym.atEndOfMonth().toString();
        firestore.collection(Constants.COLLECTION_ATTENDANCE)
                .whereEqualTo("internId", internId)
                .get()
                .addOnSuccessListener(querySnapshot -> {
                    List<AttendanceRecord> list = new ArrayList<>();
                    if (querySnapshot != null) {
                        for (DocumentSnapshot doc : querySnapshot.getDocuments()) {
                            AttendanceRecord record = doc.toObject(AttendanceRecord.class);
                            if (record != null) {
                                record.setAttendanceId(doc.getId());
                                if (record.getDate() != null
                                        && record.getDate().compareTo(startDate) >= 0
                                        && record.getDate().compareTo(endDate) <= 0) {
                                    list.add(record);
                                }
                            }
                        }
                    }
                    callback.onSuccess(list);
                })
                .addOnFailureListener(e -> callback.onError("Failed to fetch monthly attendance: " + e.getMessage()));
    }

    /**
     * Fetches recent attendance records across all interns ordered by date & check-in time descending (index-free).
     */
    public void getAllAttendanceRecords(@NonNull AttendanceCallback<List<AttendanceRecord>> callback) {
        firestore.collection(Constants.COLLECTION_ATTENDANCE)
                .get()
                .addOnSuccessListener(querySnapshot -> {
                    List<AttendanceRecord> list = new ArrayList<>();
                    if (querySnapshot != null) {
                        for (DocumentSnapshot doc : querySnapshot.getDocuments()) {
                            AttendanceRecord record = doc.toObject(AttendanceRecord.class);
                            if (record != null) {
                                record.setAttendanceId(doc.getId());
                                list.add(record);
                            }
                        }
                    }
                    list.sort((a, b) -> {
                        String d1 = a.getDate() != null ? a.getDate() : "";
                        String d2 = b.getDate() != null ? b.getDate() : "";
                        int cmp = d2.compareTo(d1);
                        if (cmp != 0) return cmp;
                        if (a.getCheckInTime() == null && b.getCheckInTime() == null) return 0;
                        if (a.getCheckInTime() == null) return 1;
                        if (b.getCheckInTime() == null) return -1;
                        return b.getCheckInTime().compareTo(a.getCheckInTime());
                    });
                    callback.onSuccess(list);
                })
                .addOnFailureListener(e -> callback.onError("Failed to fetch attendance history: " + e.getMessage()));
    }

    /**
     * Attaches a real-time listener to all punches on a specific date for administrator monitoring.
     */
    public ListenerRegistration listenToLiveAttendance(@NonNull String dateStr, @NonNull AttendanceCallback<List<AttendanceRecord>> callback) {
        return firestore.collection(Constants.COLLECTION_ATTENDANCE)
                .whereEqualTo("date", dateStr)
                .addSnapshotListener((querySnapshot, error) -> {
                    if (error != null) {
                        callback.onError(error.getMessage());
                        return;
                    }
                    List<AttendanceRecord> list = new ArrayList<>();
                    if (querySnapshot != null) {
                        for (DocumentSnapshot doc : querySnapshot.getDocuments()) {
                            AttendanceRecord record = doc.toObject(AttendanceRecord.class);
                            if (record != null) {
                                record.setAttendanceId(doc.getId());
                                list.add(record);
                            }
                        }
                    }
                    // Sort descending by checkInTime in memory (resilient against missing composite indexes)
                    list.sort((a, b) -> {
                        if (a.getCheckInTime() == null && b.getCheckInTime() == null) return 0;
                        if (a.getCheckInTime() == null) return 1;
                        if (b.getCheckInTime() == null) return -1;
                        return b.getCheckInTime().compareTo(a.getCheckInTime());
                    });
                    callback.onSuccess(list);
                });
    }

    /**
     * Performs an audited administrator attendance correction with mandatory reason tracking.
     */
    public void correctAttendance(@NonNull String attendanceId,
                                  @NonNull Timestamp newCheckIn,
                                  @NonNull Timestamp newCheckOut,
                                  @NonNull String reason,
                                  @NonNull String adminUid,
                                  @NonNull AttendanceCallback<AttendanceRecord> callback) {
        correctAttendance(attendanceId, newCheckIn, newCheckOut, reason, adminUid, null, null, callback);
    }

    /**
     * Performs an audited administrator attendance correction with optional WorkType/rate update.
     */
    public void correctAttendance(@NonNull String attendanceId,
                                  @NonNull Timestamp newCheckIn,
                                  @NonNull Timestamp newCheckOut,
                                  @NonNull String reason,
                                  @NonNull String adminUid,
                                  WorkType workType,
                                  String projectName,
                                  @NonNull AttendanceCallback<AttendanceRecord> callback) {
        double rate = workType != null ? workType.getHourlyRate() : 0.0;
        correctAttendance(attendanceId, newCheckIn, newCheckOut, reason, adminUid, workType, rate, projectName, callback);
    }

    /**
     * Performs an audited administrator attendance correction supporting custom WorkType rates (> ₹100).
     */
    public void correctAttendance(@NonNull String attendanceId,
                                  @NonNull Timestamp newCheckIn,
                                  @NonNull Timestamp newCheckOut,
                                  @NonNull String reason,
                                  @NonNull String adminUid,
                                  WorkType workType,
                                  double overrideHourlyRate,
                                  String projectName,
                                  @NonNull AttendanceCallback<AttendanceRecord> callback) {

        if (reason.trim().isEmpty()) {
            callback.onError("A mandatory explanation reason is required for attendance correction.");
            return;
        }

        if (newCheckIn.compareTo(newCheckOut) >= 0) {
            callback.onError("Check-out time must be after check-in time.");
            return;
        }

        long totalMinutes = WorkingHoursCalculator.calculateWorkingMinutes(newCheckIn, newCheckOut);
        directCorrectAttendance(attendanceId, newCheckIn, newCheckOut, totalMinutes, reason, adminUid, workType, overrideHourlyRate, projectName, callback);
    }

    private void directCorrectAttendance(@NonNull String attendanceId,
                                         @NonNull Timestamp newCheckIn,
                                         @NonNull Timestamp newCheckOut,
                                         long totalMinutes,
                                         @NonNull String reason,
                                         @NonNull String adminUid,
                                         WorkType workType,
                                         double overrideHourlyRate,
                                         String projectName,
                                         @NonNull AttendanceCallback<AttendanceRecord> callback) {
        DocumentReference ref = firestore.collection(Constants.COLLECTION_ATTENDANCE).document(attendanceId);
        Map<String, Object> update = new HashMap<>();
        update.put("checkInTime", newCheckIn);
        update.put("checkOutTime", newCheckOut);
        update.put("totalMinutes", totalMinutes);
        update.put("status", AttendanceStatus.COMPLETED.name());
        update.put("isCorrected", true);
        update.put("correctionReason", reason.trim());
        update.put("correctedBy", adminUid);
        update.put("correctedAt", FieldValue.serverTimestamp());
        update.put("updatedAt", FieldValue.serverTimestamp());
        double resolvedRate = (workType != null && workType.isCustomRate())
                ? overrideHourlyRate
                : (workType != null ? workType.getHourlyRate() : overrideHourlyRate);
        if (workType != null) {
            update.put("applicableHourlyRate", resolvedRate);
            update.put("workType", workType.name());
            update.put("workTypeLabel", workType.getShortLabel());
            update.put("projectName", (workType.isExternalProject() && projectName != null) ? projectName.trim() : "");
        }

        ref.update(update)
                .addOnSuccessListener(aVoid -> {
                    String rateNote = workType != null
                            ? " | Rate: " + workType.getShortLabel() + " (₹" + Math.round(resolvedRate) + "/hr)"
                            : "";
                    com.example.worksync.utils.AuditLogger.logAdminAction(
                            adminUid, "ATTENDANCE_CORRECTED", "ATTENDANCE", attendanceId,
                            "Manually corrected attendance times (" + totalMinutes + " min" + rateNote + "). Reason: " + reason.trim());
                    ref.get().addOnSuccessListener(snap -> {
                        AttendanceRecord record = snap.toObject(AttendanceRecord.class);
                        if (record != null) {
                            record.setAttendanceId(snap.getId());
                            callback.onSuccess(record);
                        } else {
                            buildAndReturnCorrectedRecord(attendanceId, newCheckIn, newCheckOut, totalMinutes, reason, callback);
                        }
                    }).addOnFailureListener(e -> buildAndReturnCorrectedRecord(attendanceId, newCheckIn, newCheckOut, totalMinutes, reason, callback));
                })
                .addOnFailureListener(e -> callback.onError("Failed to update attendance record: " + e.getMessage()));
    }

    private void buildAndReturnCorrectedRecord(String attendanceId, Timestamp in, Timestamp out, long minutes, String reason, AttendanceCallback<AttendanceRecord> cb) {
        AttendanceRecord r = new AttendanceRecord();
        r.setAttendanceId(attendanceId);
        r.setCheckInTime(in);
        r.setCheckOutTime(out);
        r.setTotalMinutes(minutes);
        r.setStatus(AttendanceStatus.COMPLETED.name());
        r.setCorrected(true);
        r.setCorrectionReason(reason.trim());
        cb.onSuccess(r);
    }
}
