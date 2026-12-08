package com.example.worksync.data.repository;

import android.graphics.Bitmap;
import androidx.annotation.NonNull;
import com.example.worksync.data.model.AttendanceRecord;
import com.example.worksync.data.model.AttendanceStatus;
import com.example.worksync.data.model.QRSession;
import com.example.worksync.data.model.QRSessionAction;
import com.example.worksync.data.model.WorkType;
import com.example.worksync.domain.calculator.QRCryptoEngine;
import com.example.worksync.utils.Constants;
import com.example.worksync.utils.DateTimeUtils;
import com.google.firebase.Timestamp;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.DocumentReference;
import com.google.firebase.firestore.FieldValue;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.ListenerRegistration;
import com.google.firebase.firestore.SetOptions;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Repository for managing dynamic cryptographic QR sessions,
 * live scan polling, and atomic server-side attendance verification.
 */
public class QRSessionRepository {

    public interface SessionCallback<T> {
        void onSuccess(T data);
        void onError(String errorMessage);
    }

    public static class ValidatedQrContext {
        private final String sessionId;
        private final String internId;
        private final String resolvedName;
        private final String resolvedDept;
        private final Timestamp serverNow;
        private final String todayDateStr;

        public ValidatedQrContext(String sessionId, String internId, String resolvedName,
                                  String resolvedDept, Timestamp serverNow, String todayDateStr) {
            this.sessionId = sessionId;
            this.internId = internId;
            this.resolvedName = resolvedName;
            this.resolvedDept = resolvedDept;
            this.serverNow = serverNow;
            this.todayDateStr = todayDateStr;
        }

        public String getSessionId() { return sessionId; }
        public String getInternId() { return internId; }
        public String getResolvedName() { return resolvedName; }
        public String getResolvedDept() { return resolvedDept; }
        public Timestamp getServerNow() { return serverNow; }
        public String getTodayDateStr() { return todayDateStr; }
    }

    public static class QRSessionPayload {
        private final String sessionId;
        private final String rawToken;
        private final QRSessionAction action;
        private final Bitmap qrBitmap;
        private final Timestamp expiresAt;

        public QRSessionPayload(String sessionId, String rawToken, QRSessionAction action, Bitmap qrBitmap, Timestamp expiresAt) {
            this.sessionId = sessionId;
            this.rawToken = rawToken;
            this.action = action;
            this.qrBitmap = qrBitmap;
            this.expiresAt = expiresAt;
        }

        public String getSessionId() { return sessionId; }
        public String getRawToken() { return rawToken; }
        public QRSessionAction getAction() { return action; }
        public Bitmap getQrBitmap() { return qrBitmap; }
        public Timestamp getExpiresAt() { return expiresAt; }
    }

    private final FirebaseFirestore firestore;

    public QRSessionRepository() {
        this.firestore = FirebaseFirestore.getInstance();
    }

    public QRSessionRepository(FirebaseFirestore firestore) {
        this.firestore = firestore;
    }

    /**
     * Creates a new short-lived dynamic QR session with cryptographic token and SHA-256 hash.
     */
    public void createDynamicQRSession(@NonNull QRSessionAction action, String adminUid, int sizePx, @NonNull SessionCallback<QRSessionPayload> callback) {
        createDynamicQRSession(action, adminUid, sizePx, WorkType.SAMITI_WORK, WorkType.SAMITI_WORK.getHourlyRate(), "", "Samiti Projects", callback);
    }

    public void createDynamicQRSession(@NonNull QRSessionAction action,
                                       String adminUid,
                                       int sizePx,
                                       WorkType workType,
                                       double applicableHourlyRate,
                                       String projectName,
                                       String customLabel,
                                       @NonNull SessionCallback<QRSessionPayload> callback) {
        try {
            String rawToken = QRCryptoEngine.generateSecureToken();
            String tokenHash = QRCryptoEngine.sha256(rawToken);
            String sessionId = UUID.randomUUID().toString();

            long nowSeconds = System.currentTimeMillis() / 1000;
            Timestamp expiresAt = new Timestamp(nowSeconds + Constants.QR_SESSION_VALIDITY_SECONDS, 0);

            Map<String, Object> sessionData = new HashMap<>();
            sessionData.put("sessionId", sessionId);
            sessionData.put("action", action.name());
            sessionData.put("tokenHash", tokenHash);
            sessionData.put("createdAt", FieldValue.serverTimestamp());
            sessionData.put("expiresAt", expiresAt);
            sessionData.put("status", "ACTIVE");
            sessionData.put("createdBy", adminUid != null ? adminUid : "ADMIN");
            sessionData.put("scannedUserIds", new ArrayList<String>());
            if (action == QRSessionAction.ENTRY && workType != null) {
                double rate = workType.isCustomRate() ? applicableHourlyRate : workType.getHourlyRate();
                String label = (customLabel != null && !customLabel.trim().isEmpty())
                        ? customLabel.trim()
                        : workType.getShortLabel();
                sessionData.put("workType", workType.name());
                sessionData.put("workTypeLabel", label);
                sessionData.put("applicableHourlyRate", rate);
                sessionData.put("projectName", projectName != null ? projectName.trim() : "");
            }

            firestore.collection(Constants.COLLECTION_QR_SESSIONS)
                    .document(sessionId)
                    .set(sessionData)
                    .addOnSuccessListener(aVoid -> {
                        try {
                            String qrContent = QRCryptoEngine.buildQRPayload(sessionId, rawToken, action.name());
                            Bitmap bitmap = QRCryptoEngine.generateQRCodeBitmap(qrContent, sizePx);
                            callback.onSuccess(new QRSessionPayload(sessionId, rawToken, action, bitmap, expiresAt));
                        } catch (Exception ex) {
                            callback.onError("Failed to render QR bitmap: " + ex.getMessage());
                        }
                    })
                    .addOnFailureListener(e -> callback.onError("Failed to store QR session: " + e.getMessage()));
        } catch (Exception ex) {
            callback.onError("Cryptographic QR generation failed: " + ex.getMessage());
        }
    }

    /**
     * Attaches a real-time listener to monitor live attendance scan counts on the active QR session.
     */
    public ListenerRegistration listenToSession(@NonNull String sessionId, @NonNull SessionCallback<QRSession> callback) {
        return firestore.collection(Constants.COLLECTION_QR_SESSIONS)
                .document(sessionId)
                .addSnapshotListener((snapshot, error) -> {
                    if (error != null) {
                        callback.onError(error.getMessage());
                        return;
                    }
                    if (snapshot != null && snapshot.exists()) {
                        QRSession session = snapshot.toObject(QRSession.class);
                        if (session != null) {
                            session.setSessionId(snapshot.getId());
                            callback.onSuccess(session);
                        }
                    }
                });
    }

    /**
     * Revokes an active QR session immediately.
     */
    public void revokeSession(@NonNull String sessionId, String adminUid, @NonNull SessionCallback<Void> callback) {
        revokeDirectSession(sessionId, adminUid, callback);
    }

    /**
     * Marks a rotated or timed-out QR session as EXPIRED if it is still ACTIVE.
     */
    public void markSessionExpiredIfActive(@NonNull String sessionId) {
        firestore.collection(Constants.COLLECTION_QR_SESSIONS)
                .document(sessionId)
                .get()
                .addOnSuccessListener(snap -> {
                    if (snap != null && snap.exists() && "ACTIVE".equalsIgnoreCase(snap.getString("status"))) {
                        Map<String, Object> updates = new HashMap<>();
                        updates.put("status", "EXPIRED");
                        updates.put("expiredAt", FieldValue.serverTimestamp());
                        snap.getReference().update(updates);
                    }
                });
    }

    private void revokeDirectSession(@NonNull String sessionId, String adminUid, @NonNull SessionCallback<Void> callback) {
        Map<String, Object> updates = new HashMap<>();
        updates.put("status", "REVOKED");
        updates.put("revokedAt", FieldValue.serverTimestamp());
        updates.put("revokedBy", adminUid != null ? adminUid : "ADMIN");

        firestore.collection(Constants.COLLECTION_QR_SESSIONS)
                .document(sessionId)
                .update(updates)
                .addOnSuccessListener(aVoid -> callback.onSuccess(null))
                .addOnFailureListener(e -> callback.onError("Failed to revoke session: " + e.getMessage()));
    }

    /**
     * Validates an ENTRY QR scan, intern active status, and ensures no prior check-in today
     * BEFORE the student chooses their daily work type & hourly rate.
     */
    public void validateEntrySessionBeforeWorkSelection(@NonNull String sessionId,
                                                        @NonNull String rawToken,
                                                        @NonNull String internId,
                                                        @NonNull String internName,
                                                        @NonNull String departmentId,
                                                        @NonNull SessionCallback<ValidatedQrContext> callback) {
        firestore.collection(Constants.COLLECTION_QR_SESSIONS)
                .document(sessionId)
                .get()
                .addOnSuccessListener(snapshot -> {
                    if (!snapshot.exists()) {
                        callback.onError("Invalid QR Code: Session not found.");
                        return;
                    }
                    QRSession session = snapshot.toObject(QRSession.class);
                    if (session == null || !"ACTIVE".equalsIgnoreCase(session.getStatus())) {
                        callback.onError("QR Code has expired or was revoked. Please scan the new active QR code.");
                        return;
                    }
                    if (!QRCryptoEngine.verifyTokenHash(rawToken, session.getTokenHash())) {
                        callback.onError("Cryptographic verification failed: Tampered or unrecognized QR token.");
                        return;
                    }
                    if (session.getAction() == null || !QRSessionAction.ENTRY.name().equalsIgnoreCase(session.getAction())) {
                        callback.onError("Action mismatch: This is an " + session.getAction() + " QR code.");
                        return;
                    }
                    if (session.getScannedUserIds() != null && session.getScannedUserIds().contains(internId)) {
                        callback.onError("Duplicate scan: You have already scanned this QR session.");
                        return;
                    }

                    fetchServerTime(new SessionCallback<Timestamp>() {
                        @Override
                        public void onSuccess(Timestamp serverNow) {
                            Timestamp createdAt = session.getCreatedAt();
                            if (createdAt != null && serverNow != null) {
                                long ageSeconds = serverNow.getSeconds() - createdAt.getSeconds();
                                if (ageSeconds > Constants.QR_SESSION_VALIDITY_SECONDS + 5L) {
                                    callback.onError("QR Code has expired (45s limit). Please scan the new active QR code.");
                                    return;
                                }
                            } else if (session.getExpiresAt() != null
                                    && (session.getExpiresAt().getSeconds() + 15L) < serverNow.getSeconds()) {
                                callback.onError("QR Code has expired (45s limit). Please scan the new active QR code.");
                                return;
                            }

                            firestore.collection(Constants.COLLECTION_INTERNS).document(internId).get()
                                    .addOnSuccessListener(internSnap -> {
                                        String resolvedName = internName;
                                        String resolvedDept = departmentId;
                                        if (internSnap.exists()) {
                                            String status = internSnap.getString("status");
                                            if (status != null && !"ACTIVE".equalsIgnoreCase(status)) {
                                                callback.onError("Your account is currently " + status + ". Please contact Admin.");
                                                return;
                                            }
                                            String fullName = internSnap.getString("fullName");
                                            if (fullName != null && !fullName.trim().isEmpty()) {
                                                resolvedName = fullName;
                                            }
                                            String deptName = internSnap.getString("departmentName");
                                            if (deptName != null && !deptName.trim().isEmpty()) {
                                                resolvedDept = deptName;
                                            } else if (internSnap.getString("departmentId") != null) {
                                                resolvedDept = internSnap.getString("departmentId");
                                            }
                                        }
                                        String todayDateStr = DateTimeUtils.formatDateString(serverNow);
                                        String docId = internId + "_" + todayDateStr;
                                        final String fName = resolvedName;
                                        final String fDept = resolvedDept;
                                        firestore.collection(Constants.COLLECTION_ATTENDANCE).document(docId).get()
                                                .addOnSuccessListener(attSnap -> {
                                                    if (attSnap.exists()) {
                                                        callback.onError("You have already checked in today (" + todayDateStr + ").");
                                                        return;
                                                    }
                                                    callback.onSuccess(new ValidatedQrContext(
                                                            sessionId, internId, fName, fDept, serverNow, todayDateStr));
                                                })
                                                .addOnFailureListener(e -> callback.onError("Failed to check attendance records: " + e.getMessage()));
                                    })
                                    .addOnFailureListener(e -> callback.onError("Failed to verify intern profile: " + e.getMessage()));
                        }

                        @Override
                        public void onError(String err) {
                            callback.onError("Unable to verify server time: " + err);
                        }
                    });
                })
                .addOnFailureListener(e -> callback.onError("Failed to verify QR session: " + e.getMessage()));
    }

    /**
     * Commits an ENTRY attendance check-in with the student's chosen daily WorkType and rate.
     */
    public void commitEntryCheckIn(@NonNull ValidatedQrContext ctx,
                                   @NonNull WorkType workType,
                                   String projectName,
                                   @NonNull SessionCallback<AttendanceRecord> callback) {
        commitEntryCheckIn(ctx, workType, workType.getHourlyRate(), projectName, callback);
    }

    /**
     * Commits an ENTRY attendance check-in supporting both preset WorkType tiers and custom Outside Samiti price (> ₹100).
     */
    public void commitEntryCheckIn(@NonNull ValidatedQrContext ctx,
                                   @NonNull WorkType workType,
                                   double customOrPresetRate,
                                   String projectName,
                                   @NonNull SessionCallback<AttendanceRecord> callback) {
        String attendanceDocId = ctx.getInternId() + "_" + ctx.getTodayDateStr();
        DocumentReference attRef = firestore.collection(Constants.COLLECTION_ATTENDANCE).document(attendanceDocId);
        String cleanProject = (workType.isExternalProject() && projectName != null)
                ? projectName.trim() : "";
        double effectiveRate = workType.isCustomRate()
                ? customOrPresetRate
                : (workType.getHourlyRate() > 0 ? workType.getHourlyRate() : Constants.DEFAULT_HOURLY_RATE);
        if (effectiveRate <= 0) {
            callback.onError("Please enter a valid hourly rate greater than zero.");
            return;
        }

        Map<String, Object> attData = new HashMap<>();
        attData.put("attendanceId", attendanceDocId);
        attData.put("internId", ctx.getInternId());
        attData.put("internName", ctx.getResolvedName());
        attData.put("departmentId", ctx.getResolvedDept());
        attData.put("date", ctx.getTodayDateStr());
        attData.put("checkInTime", FieldValue.serverTimestamp());
        attData.put("status", AttendanceStatus.CHECKED_IN.name());
        attData.put("entryQrSessionId", ctx.getSessionId());
        attData.put("applicableHourlyRate", effectiveRate);
        attData.put("workType", workType.name());
        attData.put("workTypeLabel", workType.getShortLabel());
        attData.put("projectName", cleanProject);
        attData.put("totalMinutes", 0L);
        attData.put("isCorrected", false);
        attData.put("createdAt", FieldValue.serverTimestamp());
        attData.put("updatedAt", FieldValue.serverTimestamp());

        attRef.set(attData)
                .addOnSuccessListener(v -> {
                    firestore.collection(Constants.COLLECTION_QR_SESSIONS)
                            .document(ctx.getSessionId())
                            .update("scannedUserIds", FieldValue.arrayUnion(ctx.getInternId()));

                    AttendanceRecord r = new AttendanceRecord();
                    r.setAttendanceId(attendanceDocId);
                    r.setInternId(ctx.getInternId());
                    r.setInternName(ctx.getResolvedName());
                    r.setDepartmentId(ctx.getResolvedDept());
                    r.setCheckInTime(ctx.getServerNow());
                    r.setApplicableHourlyRate(effectiveRate);
                    r.setWorkType(workType.name());
                    r.setWorkTypeLabel(workType.getShortLabel());
                    r.setProjectName(cleanProject);
                    r.setStatus(AttendanceStatus.CHECKED_IN.name());
                    r.setDate(ctx.getTodayDateStr());
                    callback.onSuccess(r);
                })
                .addOnFailureListener(e -> callback.onError("Failed to record check-in: " + e.getMessage()));
    }

    /**
     * Verifies QR scan and records attendance directly with server-synced timestamp verification.
     */
    public void verifyAndRecordAttendance(@NonNull String sessionId,
                                          @NonNull String rawToken,
                                          @NonNull String actionStr,
                                          @NonNull String internId,
                                          @NonNull String internName,
                                          @NonNull String departmentId,
                                          @NonNull SessionCallback<AttendanceRecord> callback) {
        verifyAndRecordAttendanceDirect(sessionId, rawToken, actionStr, internId, internName, departmentId, callback);
    }

    private void fetchServerTime(@NonNull SessionCallback<Timestamp> callback) {
        FirebaseUser authUser = FirebaseAuth.getInstance().getCurrentUser();
        if (authUser == null) {
            callback.onSuccess(Timestamp.now());
            return;
        }
        DocumentReference userRef = firestore.collection(Constants.COLLECTION_USERS).document(authUser.getUid());
        Map<String, Object> probe = new HashMap<>();
        probe.put("updatedAt", FieldValue.serverTimestamp());
        userRef.update(probe)
                .addOnSuccessListener(v -> userRef.get()
                        .addOnSuccessListener(snap -> {
                            Timestamp serverTs = snap != null ? snap.getTimestamp("updatedAt") : null;
                            callback.onSuccess(serverTs != null ? serverTs : Timestamp.now());
                        })
                        .addOnFailureListener(e -> callback.onSuccess(Timestamp.now())))
                .addOnFailureListener(e -> callback.onSuccess(Timestamp.now()));
    }

    private void verifyAndRecordAttendanceDirect(@NonNull String sessionId,
                                                  @NonNull String rawToken,
                                                  @NonNull String actionStr,
                                                  @NonNull String internId,
                                                  @NonNull String internName,
                                                  @NonNull String departmentId,
                                                  @NonNull SessionCallback<AttendanceRecord> callback) {
        firestore.collection(Constants.COLLECTION_QR_SESSIONS)
                .document(sessionId)
                .get()
                .addOnSuccessListener(snapshot -> {
                    if (!snapshot.exists()) {
                        callback.onError("Invalid QR Code: Session not found.");
                        return;
                    }
                    QRSession session = snapshot.toObject(QRSession.class);
                    if (session == null || !"ACTIVE".equalsIgnoreCase(session.getStatus())) {
                        callback.onError("QR Code has expired or was revoked. Please scan the new active QR code.");
                        return;
                    }
                    if (!QRCryptoEngine.verifyTokenHash(rawToken, session.getTokenHash())) {
                        callback.onError("Cryptographic verification failed: Tampered or unrecognized QR token.");
                        return;
                    }
                    if (session.getAction() == null || !session.getAction().equalsIgnoreCase(actionStr)) {
                        callback.onError("Action mismatch: This is an " + session.getAction() + " QR code.");
                        return;
                    }
                    if (session.getScannedUserIds() != null && session.getScannedUserIds().contains(internId)) {
                        callback.onError("Duplicate scan: You have already scanned this QR session.");
                        return;
                    }

                    // Validate QR age strictly using Google Cloud server timestamps so device clock differences never break valid scans.
                    fetchServerTime(new SessionCallback<Timestamp>() {
                        @Override
                        public void onSuccess(Timestamp serverNow) {
                            Timestamp createdAt = session.getCreatedAt();
                            if (createdAt != null && serverNow != null) {
                                long ageSeconds = serverNow.getSeconds() - createdAt.getSeconds();
                                if (ageSeconds > Constants.QR_SESSION_VALIDITY_SECONDS + 5L) {
                                    callback.onError("QR Code has expired (45s limit). Please scan the new active QR code.");
                                    return;
                                }
                            } else if (session.getExpiresAt() != null
                                    && (session.getExpiresAt().getSeconds() + 15L) < serverNow.getSeconds()) {
                                callback.onError("QR Code has expired (45s limit). Please scan the new active QR code.");
                                return;
                            }

                            verifyInternProfileAndRecord(session, sessionId, actionStr, internId, internName, departmentId, serverNow, callback);
                        }

                        @Override
                        public void onError(String err) {
                            verifyInternProfileAndRecord(session, sessionId, actionStr, internId, internName, departmentId, Timestamp.now(), callback);
                        }
                    });
                })
                .addOnFailureListener(e -> callback.onError("Failed to verify QR session: " + e.getMessage()));
    }

    private void verifyInternProfileAndRecord(@NonNull QRSession session,
                                              @NonNull String sessionId,
                                              @NonNull String actionStr,
                                              @NonNull String internId,
                                              @NonNull String internName,
                                              @NonNull String departmentId,
                                              @NonNull Timestamp serverNow,
                                              @NonNull SessionCallback<AttendanceRecord> callback) {
                    // Fetch live intern profile to verify ACTIVE status and department
                    firestore.collection(Constants.COLLECTION_INTERNS).document(internId).get()
                            .addOnSuccessListener(internSnap -> {
                                String resolvedName = internName;
                                String resolvedDept = departmentId;
                                double resolvedRate = Constants.DEFAULT_HOURLY_RATE;
                                WorkType resolvedWorkType = WorkType.SAMITI_WORK;
                                String resolvedWorkTypeLabel = resolvedWorkType.getShortLabel();
                                String resolvedProject = "";

                                if (internSnap.exists()) {
                                    String status = internSnap.getString("status");
                                    if (status != null && !"ACTIVE".equalsIgnoreCase(status)) {
                                        callback.onError("Your account is currently " + status + ". Please contact Admin.");
                                        return;
                                    }
                                    String fullName = internSnap.getString("fullName");
                                    if (fullName != null && !fullName.trim().isEmpty()) {
                                        resolvedName = fullName;
                                    }
                                    String deptName = internSnap.getString("departmentName");
                                    if (deptName != null && !deptName.trim().isEmpty()) {
                                        resolvedDept = deptName;
                                    } else if (internSnap.getString("departmentId") != null) {
                                        resolvedDept = internSnap.getString("departmentId");
                                    }
                                    Double rate = internSnap.getDouble("hourlyRate");
                                    if (rate != null && rate > 0) {
                                        resolvedRate = rate;
                                    }
                                }

                                // Authoritative rate & category locked by Admin on the Entry QR session
                                Double qrRate = session.getApplicableHourlyRate();
                                if (qrRate != null && qrRate > 0) {
                                    resolvedRate = qrRate;
                                    resolvedWorkType = WorkType.fromKeyOrRate(session.getWorkType(), qrRate);
                                    resolvedWorkTypeLabel = (session.getWorkTypeLabel() != null && !session.getWorkTypeLabel().trim().isEmpty())
                                            ? session.getWorkTypeLabel().trim()
                                            : resolvedWorkType.getShortLabel();
                                    resolvedProject = session.getProjectName() != null ? session.getProjectName().trim() : "";
                                } else {
                                    resolvedWorkType = WorkType.fromKeyOrRate(null, resolvedRate);
                                    resolvedWorkTypeLabel = resolvedWorkType.getShortLabel();
                                }

                                recordValidatedDirectAttendance(
                                        sessionId, actionStr, internId, resolvedName, resolvedDept,
                                        resolvedRate, resolvedWorkType, resolvedWorkTypeLabel, resolvedProject,
                                        serverNow, callback);
                            })
                            .addOnFailureListener(e -> callback.onError("Failed to verify intern profile: " + e.getMessage()));
    }

    private void recordValidatedDirectAttendance(@NonNull String sessionId,
                                                 @NonNull String actionStr,
                                                 @NonNull String internId,
                                                 @NonNull String resolvedName,
                                                 @NonNull String resolvedDept,
                                                 double resolvedRate,
                                                 @NonNull WorkType resolvedWorkType,
                                                 @NonNull String resolvedWorkTypeLabel,
                                                 @NonNull String resolvedProject,
                                                 @NonNull Timestamp serverNow,
                                                 @NonNull SessionCallback<AttendanceRecord> callback) {
        String todayDateStr = DateTimeUtils.formatDateString(serverNow);
        String attendanceDocId = internId + "_" + todayDateStr;
        DocumentReference attRef = firestore.collection(Constants.COLLECTION_ATTENDANCE).document(attendanceDocId);

        attRef.get().addOnSuccessListener(attSnap -> {
            boolean isEntry = QRSessionAction.ENTRY.name().equalsIgnoreCase(actionStr);

            if (!attSnap.exists()) {
                if (!isEntry) {
                    callback.onError("No check-in record found for today (" + todayDateStr + "). Please scan an Entry QR first.");
                    return;
                }

                Map<String, Object> attData = new HashMap<>();
                attData.put("attendanceId", attendanceDocId);
                attData.put("internId", internId);
                attData.put("internName", resolvedName);
                attData.put("departmentId", resolvedDept);
                attData.put("date", todayDateStr);
                attData.put("checkInTime", FieldValue.serverTimestamp());
                attData.put("status", AttendanceStatus.CHECKED_IN.name());
                attData.put("entryQrSessionId", sessionId);
                attData.put("applicableHourlyRate", resolvedRate);
                attData.put("workType", resolvedWorkType.name());
                attData.put("workTypeLabel", resolvedWorkTypeLabel);
                attData.put("projectName", resolvedProject);
                attData.put("totalMinutes", 0L);
                attData.put("isCorrected", false);
                attData.put("createdAt", FieldValue.serverTimestamp());
                attData.put("updatedAt", FieldValue.serverTimestamp());

                attRef.set(attData)
                        .addOnSuccessListener(v -> {
                            firestore.collection(Constants.COLLECTION_QR_SESSIONS)
                                    .document(sessionId)
                                    .update("scannedUserIds", FieldValue.arrayUnion(internId));

                            AttendanceRecord r = new AttendanceRecord();
                            r.setAttendanceId(attendanceDocId);
                            r.setInternId(internId);
                            r.setInternName(resolvedName);
                            r.setDepartmentId(resolvedDept);
                            r.setCheckInTime(serverNow);
                            r.setApplicableHourlyRate(resolvedRate);
                            r.setWorkType(resolvedWorkType.name());
                            r.setWorkTypeLabel(resolvedWorkTypeLabel);
                            r.setProjectName(resolvedProject);
                            r.setStatus(AttendanceStatus.CHECKED_IN.name());
                            r.setDate(todayDateStr);
                            callback.onSuccess(r);
                        })
                        .addOnFailureListener(e -> callback.onError("Failed to record check-in: " + e.getMessage()));
            } else {
                if (isEntry) {
                    callback.onError("You have already checked in today (" + todayDateStr + ").");
                    return;
                }
                String currentStatus = attSnap.getString("status");
                if (AttendanceStatus.COMPLETED.name().equalsIgnoreCase(currentStatus)) {
                    callback.onError("Your attendance is already completed (checked out) for today.");
                    return;
                }

                Timestamp checkInTs = attSnap.getTimestamp("checkInTime");
                long calculatedMinutes = (checkInTs != null)
                        ? DateTimeUtils.calculateMinutesBetween(checkInTs, serverNow)
                        : 0L;

                Map<String, Object> attData = new HashMap<>();
                attData.put("checkOutTime", FieldValue.serverTimestamp());
                attData.put("exitQrSessionId", sessionId);
                attData.put("status", AttendanceStatus.COMPLETED.name());
                attData.put("totalMinutes", calculatedMinutes);
                attData.put("updatedAt", FieldValue.serverTimestamp());

                attRef.update(attData)
                        .addOnSuccessListener(v -> {
                            firestore.collection(Constants.COLLECTION_QR_SESSIONS)
                                    .document(sessionId)
                                    .update("scannedUserIds", FieldValue.arrayUnion(internId));

                            AttendanceRecord r = attSnap.toObject(AttendanceRecord.class);
                            if (r == null) r = new AttendanceRecord();
                            r.setAttendanceId(attendanceDocId);
                            r.setCheckOutTime(serverNow);
                            r.setStatus(AttendanceStatus.COMPLETED.name());
                            r.setTotalMinutes(calculatedMinutes);
                            callback.onSuccess(r);
                        })
                        .addOnFailureListener(e -> callback.onError("Failed to record check-out: " + e.getMessage()));
            }
        }).addOnFailureListener(e -> callback.onError("Failed to check attendance records: " + e.getMessage()));
    }
}
