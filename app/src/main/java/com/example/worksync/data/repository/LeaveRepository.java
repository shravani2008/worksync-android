package com.example.worksync.data.repository;

import androidx.annotation.NonNull;
import com.example.worksync.data.model.AuditLog;
import com.example.worksync.data.model.LeaveRequest;
import com.example.worksync.data.model.LeaveStatus;
import com.example.worksync.data.model.LeaveType;
import com.example.worksync.domain.validator.LeavePolicyValidator;
import com.example.worksync.utils.Constants;
import com.example.worksync.utils.DateTimeUtils;
import com.google.firebase.Timestamp;
import com.google.firebase.firestore.DocumentReference;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FieldValue;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.FirebaseFirestoreException;
import com.google.firebase.firestore.ListenerRegistration;
import com.google.firebase.firestore.Query;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Repository for leave applications, balance management, and administrator reviews.
 */
public class LeaveRepository {

    public interface LeaveCallback<T> {
        void onSuccess(T data);
        void onError(String errorMessage);
    }

    private final FirebaseFirestore firestore;

    public LeaveRepository() {
        this.firestore = FirebaseFirestore.getInstance();
    }

    public LeaveRepository(FirebaseFirestore firestore) {
        this.firestore = firestore;
    }

    /**
     * Submits a new leave request directly in Firestore with overlap & balance validation.
     */
    public void applyForLeave(@NonNull LeaveRequest request, @NonNull LeaveCallback<LeaveRequest> callback) {
        directApplyForLeave(request, callback);
    }

    private void directApplyForLeave(@NonNull LeaveRequest request, @NonNull LeaveCallback<LeaveRequest> callback) {
        String internId = request.getInternId();
        if (internId == null || internId.trim().isEmpty()) {
            callback.onError("Intern profile not loaded.");
            return;
        }

        // Validate date overlap & quota directly in Spark mode before persisting
        firestore.collection(Constants.COLLECTION_INTERNS).document(internId).get()
                .addOnSuccessListener(internSnap -> {
                    int emergencyBalance = Constants.DEFAULT_EMERGENCY_LEAVES_PER_MONTH;
                    String resolvedDept = request.getDepartmentName();
                    if (internSnap.exists()) {
                        Long eb = internSnap.getLong("emergencyLeaveBalance");
                        if (eb != null) emergencyBalance = eb.intValue();
                        String deptName = internSnap.getString("departmentName");
                        if (deptName != null && !deptName.trim().isEmpty()) {
                            resolvedDept = deptName;
                        }
                    }

                    final int finalEmergBal = emergencyBalance;
                    final String finalDept = resolvedDept != null ? resolvedDept : "Digital Team";

                    firestore.collection(Constants.COLLECTION_LEAVE_REQUESTS)
                            .whereEqualTo("internId", internId)
                            .get()
                            .addOnSuccessListener(existingSnap -> {
                                List<LeaveRequest> existingLeaves = new ArrayList<>();
                                int pendingEmergencyDays = 0;

                                if (existingSnap != null) {
                                    for (DocumentSnapshot d : existingSnap.getDocuments()) {
                                        LeaveRequest lr = d.toObject(LeaveRequest.class);
                                        if (lr != null) {
                                            existingLeaves.add(lr);
                                            if (LeaveStatus.PENDING.name().equalsIgnoreCase(lr.getStatus())
                                                    && LeaveType.EMERGENCY.name().equalsIgnoreCase(lr.getLeaveType())) {
                                                pendingEmergencyDays += lr.getTotalDays();
                                            }
                                        }
                                    }
                                }

                                if (LeavePolicyValidator.hasDateOverlap(request.getStartDate(), request.getEndDate(), existingLeaves)) {
                                    callback.onError("Overlap detected: You already have a pending or approved leave covering these dates.");
                                    return;
                                }

                                LeaveType leaveType = request.getType();
                                int days = Math.max(1, request.getTotalDays());
                                int effectiveEmerg = Math.max(0, finalEmergBal - pendingEmergencyDays);

                                if (!LeavePolicyValidator.hasSufficientBalance(leaveType, days, 0, effectiveEmerg)) {
                                    callback.onError("Insufficient emergency leave balance (Available: "
                                            + effectiveEmerg + " day(s)). Try Unpaid Leave instead.");
                                    return;
                                }

                                String reqId = UUID.randomUUID().toString();
                                request.setRequestId(reqId);
                                request.setDepartmentName(finalDept);
                                request.setStatus(LeaveStatus.PENDING.name());
                                request.setCreatedAt(Timestamp.now());
                                request.setTotalDays(days);

                                firestore.collection(Constants.COLLECTION_LEAVE_REQUESTS).document(reqId)
                                        .set(request)
                                        .addOnSuccessListener(aVoid -> callback.onSuccess(request))
                                        .addOnFailureListener(e -> callback.onError("Failed to submit leave: " + e.getMessage()));
                            })
                            .addOnFailureListener(e -> callback.onError("Failed to check existing leaves: " + e.getMessage()));
                })
                .addOnFailureListener(e -> callback.onError("Failed to verify leave quota: " + e.getMessage()));
    }

    /**
     * Fetches all leave requests filed by an intern ordered by creation time descending.
     */
    public void getInternLeaves(@NonNull String internId, @NonNull LeaveCallback<List<LeaveRequest>> callback) {
        firestore.collection(Constants.COLLECTION_LEAVE_REQUESTS)
                .whereEqualTo("internId", internId)
                .get()
                .addOnSuccessListener(querySnapshot -> {
                    List<LeaveRequest> list = new ArrayList<>();
                    if (querySnapshot != null) {
                        for (DocumentSnapshot doc : querySnapshot.getDocuments()) {
                            LeaveRequest req = doc.toObject(LeaveRequest.class);
                            if (req != null) {
                                req.setRequestId(doc.getId());
                                list.add(req);
                            }
                        }
                    }
                    list.sort((a, b) -> {
                        if (a.getCreatedAt() == null && b.getCreatedAt() == null) return 0;
                        if (a.getCreatedAt() == null) return 1;
                        if (b.getCreatedAt() == null) return -1;
                        return b.getCreatedAt().compareTo(a.getCreatedAt());
                    });
                    callback.onSuccess(list);
                })
                .addOnFailureListener(e -> callback.onError("Failed to fetch leaves: " + e.getMessage()));
    }

    /**
     * Real-time listener for an intern's leave requests (auto-updates status, remarks, & balances across devices).
     */
    public ListenerRegistration listenToInternLeaves(@NonNull String internId, @NonNull LeaveCallback<List<LeaveRequest>> callback) {
        return firestore.collection(Constants.COLLECTION_LEAVE_REQUESTS)
                .whereEqualTo("internId", internId)
                .addSnapshotListener((querySnapshot, error) -> {
                    if (error != null) {
                        callback.onError("Failed to sync leaves: " + error.getMessage());
                        return;
                    }
                    List<LeaveRequest> list = new ArrayList<>();
                    if (querySnapshot != null) {
                        for (DocumentSnapshot doc : querySnapshot.getDocuments()) {
                            LeaveRequest req = doc.toObject(LeaveRequest.class);
                            if (req != null) {
                                req.setRequestId(doc.getId());
                                list.add(req);
                            }
                        }
                    }
                    list.sort((a, b) -> {
                        if (a.getCreatedAt() == null && b.getCreatedAt() == null) return 0;
                        if (a.getCreatedAt() == null) return 1;
                        if (b.getCreatedAt() == null) return -1;
                        return b.getCreatedAt().compareTo(a.getCreatedAt());
                    });
                    callback.onSuccess(list);
                });
    }

    /**
     * Cancels an eligible pending leave application directly in Firestore.
     */
    public void cancelLeaveRequest(@NonNull String requestId, @NonNull LeaveCallback<Void> callback) {
        directCancelLeave(requestId, callback);
    }

    private void directCancelLeave(@NonNull String requestId, @NonNull LeaveCallback<Void> callback) {
        Map<String, Object> update = new HashMap<>();
        update.put("status", LeaveStatus.CANCELLED.name());
        update.put("cancelledAt", FieldValue.serverTimestamp());
        firestore.collection(Constants.COLLECTION_LEAVE_REQUESTS).document(requestId)
                .update(update)
                .addOnSuccessListener(aVoid -> callback.onSuccess(null))
                .addOnFailureListener(e -> callback.onError("Failed to cancel leave: " + e.getMessage()));
    }

    /**
     * Retrieves all pending leave requests for administrator review.
     */
    public void getPendingLeavesForAdmin(@NonNull LeaveCallback<List<LeaveRequest>> callback) {
        firestore.collection(Constants.COLLECTION_LEAVE_REQUESTS)
                .whereEqualTo("status", LeaveStatus.PENDING.name())
                .get()
                .addOnSuccessListener(querySnapshot -> {
                    List<LeaveRequest> list = new ArrayList<>();
                    if (querySnapshot != null) {
                        for (DocumentSnapshot doc : querySnapshot.getDocuments()) {
                            LeaveRequest req = doc.toObject(LeaveRequest.class);
                            if (req != null) {
                                req.setRequestId(doc.getId());
                                list.add(req);
                            }
                        }
                    }
                    list.sort((a, b) -> {
                        if (a.getCreatedAt() == null && b.getCreatedAt() == null) return 0;
                        if (a.getCreatedAt() == null) return 1;
                        if (b.getCreatedAt() == null) return -1;
                        return a.getCreatedAt().compareTo(b.getCreatedAt());
                    });
                    callback.onSuccess(list);
                })
                .addOnFailureListener(e -> callback.onError("Failed to load pending leaves: " + e.getMessage()));
    }

    /**
     * Real-time listener for all leave requests for Admin (supports live Pending + Reviewed history tabs).
     */
    public ListenerRegistration listenToAllLeavesForAdmin(@NonNull LeaveCallback<List<LeaveRequest>> callback) {
        return firestore.collection(Constants.COLLECTION_LEAVE_REQUESTS)
                .addSnapshotListener((querySnapshot, error) -> {
                    if (error != null) {
                        callback.onError("Failed to sync leave approvals: " + error.getMessage());
                        return;
                    }
                    List<LeaveRequest> list = new ArrayList<>();
                    if (querySnapshot != null) {
                        for (DocumentSnapshot doc : querySnapshot.getDocuments()) {
                            LeaveRequest req = doc.toObject(LeaveRequest.class);
                            if (req != null) {
                                req.setRequestId(doc.getId());
                                list.add(req);
                            }
                        }
                    }
                    list.sort((a, b) -> {
                        if (a.getCreatedAt() == null && b.getCreatedAt() == null) return 0;
                        if (a.getCreatedAt() == null) return 1;
                        if (b.getCreatedAt() == null) return -1;
                        return b.getCreatedAt().compareTo(a.getCreatedAt());
                    });
                    callback.onSuccess(list);
                });
    }

    /**
     * Atomically approves or rejects a leave request directly in Firestore.
     */
    public void reviewLeaveRequest(@NonNull String requestId,
                                   @NonNull LeaveStatus newStatus,
                                   String remarks,
                                   @NonNull String adminUid,
                                   @NonNull LeaveCallback<Void> callback) {
        directReviewLeave(requestId, newStatus, remarks, adminUid, callback);
    }

    private void directReviewLeave(@NonNull String requestId, @NonNull LeaveStatus newStatus, String remarks, @NonNull String adminUid, @NonNull LeaveCallback<Void> callback) {
        DocumentReference leaveRef = firestore.collection(Constants.COLLECTION_LEAVE_REQUESTS).document(requestId);
        firestore.runTransaction(transaction -> {
            DocumentSnapshot leaveSnap = transaction.get(leaveRef);
            if (!leaveSnap.exists()) {
                throw new FirebaseFirestoreException("Leave request not found.", FirebaseFirestoreException.Code.NOT_FOUND);
            }
            String currentStatus = leaveSnap.getString("status");
            if (!LeaveStatus.PENDING.name().equalsIgnoreCase(currentStatus)) {
                throw new FirebaseFirestoreException("This leave request has already been reviewed (" + currentStatus + ").",
                        FirebaseFirestoreException.Code.ABORTED);
            }

            if (newStatus == LeaveStatus.APPROVED) {
                LeaveRequest req = leaveSnap.toObject(LeaveRequest.class);
                if (req != null && req.getInternId() != null) {
                    LeaveType type = req.getType();
                    if (type == LeaveType.EMERGENCY) {
                        DocumentReference internRef = firestore.collection(Constants.COLLECTION_INTERNS).document(req.getInternId());
                        DocumentSnapshot internSnap = transaction.get(internRef);
                        if (internSnap.exists()) {
                            Long curBalObj = internSnap.getLong("emergencyLeaveBalance");
                            int curBal = curBalObj != null ? curBalObj.intValue() : 0;
                            if (curBal < req.getTotalDays()) {
                                throw new FirebaseFirestoreException(
                                        "Cannot approve: student only has " + curBal + " emergency leave day(s) remaining.",
                                        FirebaseFirestoreException.Code.ABORTED);
                            }
                            transaction.update(internRef, "emergencyLeaveBalance", curBal - req.getTotalDays());
                        }
                    }
                }
            }

            Map<String, Object> update = new HashMap<>();
            update.put("status", newStatus.name());
            update.put("adminRemarks", remarks != null ? remarks.trim() : "");
            update.put("reviewedBy", adminUid);
            update.put("reviewedAt", FieldValue.serverTimestamp());
            transaction.update(leaveRef, update);
            return null;
        }).addOnSuccessListener(unused -> {
            com.example.worksync.utils.AuditLogger.logAdminAction(
                    adminUid,
                    newStatus == LeaveStatus.APPROVED ? "LEAVE_APPROVED" : "LEAVE_REJECTED",
                    "LEAVE",
                    requestId,
                    newStatus.name() + " leave request. Remarks: " + (remarks != null && !remarks.trim().isEmpty() ? remarks.trim() : "None"));
            callback.onSuccess(null);
        }).addOnFailureListener(e -> callback.onError(e.getMessage() != null ? e.getMessage() : "Failed to update leave status."));
    }
}
