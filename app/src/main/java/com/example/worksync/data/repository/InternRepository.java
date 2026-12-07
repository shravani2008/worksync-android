package com.example.worksync.data.repository;

import androidx.annotation.NonNull;
import com.example.worksync.data.model.AuditLog;
import com.example.worksync.data.model.Department;
import com.example.worksync.data.model.Intern;
import com.example.worksync.data.model.InternStatus;
import com.example.worksync.domain.calculator.EnrollmentIdGenerator;
import com.example.worksync.utils.Constants;
import com.google.firebase.Timestamp;
import com.google.firebase.firestore.DocumentReference;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FieldValue;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.Query;
import com.google.firebase.firestore.SetOptions;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Repository managing intern enrollment records, department catalogues,
 * unique sequential ID allocation, and activation/deactivation.
 */
public class InternRepository {

    public interface RepositoryCallback<T> {
        void onSuccess(T data);
        void onError(String errorMessage);
    }

    private final FirebaseFirestore firestore;

    public InternRepository() {
        this.firestore = FirebaseFirestore.getInstance();
    }

    public InternRepository(FirebaseFirestore firestore) {
        this.firestore = firestore;
    }

    /**
     * Retrieves all enrolled interns ordered by creation date descending (in-memory sort for index/missing-field resilience).
     */
    public void getAllInterns(@NonNull RepositoryCallback<List<Intern>> callback) {
        firestore.collection(Constants.COLLECTION_INTERNS)
                .get()
                .addOnSuccessListener(querySnapshot -> {
                    List<Intern> list = new ArrayList<>();
                    if (querySnapshot != null) {
                        for (DocumentSnapshot doc : querySnapshot.getDocuments()) {
                            Intern intern = doc.toObject(Intern.class);
                            if (intern != null) {
                                intern.setInternId(doc.getId());
                                list.add(intern);
                            }
                        }
                    }
                    list.sort((a, b) -> {
                        if (a.getCreatedAt() == null && b.getCreatedAt() == null) {
                            String idA = a.getInternId() != null ? a.getInternId() : "";
                            String idB = b.getInternId() != null ? b.getInternId() : "";
                            return idB.compareTo(idA);
                        }
                        if (a.getCreatedAt() == null) return 1;
                        if (b.getCreatedAt() == null) return -1;
                        return b.getCreatedAt().compareTo(a.getCreatedAt());
                    });
                    callback.onSuccess(list);
                })
                .addOnFailureListener(e -> callback.onError("Failed to fetch interns: " + e.getMessage()));
    }

    /**
     * Retrieves a single intern profile by ID.
     */
    public void getInternById(@NonNull String internId, @NonNull RepositoryCallback<Intern> callback) {
        firestore.collection(Constants.COLLECTION_INTERNS)
                .document(internId)
                .get()
                .addOnSuccessListener(doc -> {
                    if (doc.exists()) {
                        Intern intern = doc.toObject(Intern.class);
                        if (intern != null) {
                            intern.setInternId(doc.getId());
                            callback.onSuccess(intern);
                            return;
                        }
                    }
                    callback.onError("Intern record not found.");
                })
                .addOnFailureListener(e -> callback.onError("Error fetching intern: " + e.getMessage()));
    }

    /**
     * Computes the next clean DTE enrollment ID from the live 'interns' collection
     * (starts cleanly at DTE01 when 0 interns are enrolled and never burns numbers on form open).
     */
    public void getNextEnrollmentId(@NonNull RepositoryCallback<String> callback) {
        firestore.collection(Constants.COLLECTION_INTERNS).get()
                .addOnSuccessListener(internSnap -> {
                    long maxExistingSeq = 0;
                    if (internSnap != null) {
                        for (DocumentSnapshot doc : internSnap.getDocuments()) {
                            long seq = EnrollmentIdGenerator.extractDteSequenceNumber(doc.getId());
                            if (seq > maxExistingSeq) {
                                maxExistingSeq = seq;
                            }
                        }
                    }
                    if (maxExistingSeq == 0) {
                        Map<String, Object> reset = new HashMap<>();
                        reset.put("currentEnrollmentSequence", 0L);
                        firestore.collection(Constants.COLLECTION_SETTINGS)
                                .document(Constants.DOC_GLOBAL_SETTINGS)
                                .set(reset, SetOptions.merge());
                    }
                    callback.onSuccess(EnrollmentIdGenerator.formatEnrollmentId(maxExistingSeq + 1));
                })
                .addOnFailureListener(e -> callback.onSuccess(EnrollmentIdGenerator.formatEnrollmentId(1)));
    }

    /**
     * Saves a new or existing intern with duplicate checks and audit logging.
     */
    public void saveIntern(@NonNull Intern intern, boolean isNew, String adminUid, @NonNull RepositoryCallback<Intern> callback) {
        if (intern.getEmail() != null) {
            intern.setEmail(intern.getEmail().trim().toLowerCase(java.util.Locale.ENGLISH));
        }
        if (intern.getSecondaryEmail() != null) {
            intern.setSecondaryEmail(intern.getSecondaryEmail().trim().toLowerCase(java.util.Locale.ENGLISH));
        } else {
            intern.setSecondaryEmail("");
        }

        final String primary = intern.getEmail() != null ? intern.getEmail() : "";
        final String secondary = intern.getSecondaryEmail() != null ? intern.getSecondaryEmail() : "";
        if (!secondary.isEmpty() && secondary.equalsIgnoreCase(primary)) {
            callback.onError("Alternate email cannot be the same as the primary email.");
            return;
        }

        String docId = intern.getInternId() != null ? intern.getInternId().trim() : "";
        if (docId.isEmpty()) {
            callback.onError("Enrollment ID cannot be empty.");
            return;
        }

        // Check duplicate primary or alternate email across existing interns
        firestore.collection(Constants.COLLECTION_INTERNS).get()
                .addOnSuccessListener(allSnapshot -> {
                    if (allSnapshot != null) {
                        for (DocumentSnapshot existingDoc : allSnapshot.getDocuments()) {
                            if (!isNew && docId.equals(existingDoc.getId())) {
                                continue;
                            }
                            String exPrimary = existingDoc.getString("email");
                            String exSecondary = existingDoc.getString("secondaryEmail");
                            String exP = exPrimary != null ? exPrimary.trim().toLowerCase(java.util.Locale.ENGLISH) : "";
                            String exS = exSecondary != null ? exSecondary.trim().toLowerCase(java.util.Locale.ENGLISH) : "";
                            if (!primary.isEmpty() && (primary.equals(exP) || primary.equals(exS))) {
                                callback.onError("Email '" + primary + "' is already assigned to another student (" + existingDoc.getId() + ").");
                                return;
                            }
                            if (!secondary.isEmpty() && (secondary.equals(exP) || secondary.equals(exS))) {
                                callback.onError("Alternate email '" + secondary + "' is already assigned to another student (" + existingDoc.getId() + ").");
                                return;
                            }
                        }
                    }

                    if (isNew) {
                        firestore.collection(Constants.COLLECTION_INTERNS).document(docId).get()
                                .addOnSuccessListener(existingIdDoc -> {
                                    if (existingIdDoc.exists()) {
                                        callback.onError("Enrollment ID '" + docId + "' already exists. Tap 'Generate' for a fresh ID.");
                                        return;
                                    }
                                    persistIntern(intern, true, adminUid, callback);
                                })
                                .addOnFailureListener(e -> callback.onError("Failed to verify enrollment ID: " + e.getMessage()));
                    } else {
                        persistIntern(intern, false, adminUid, callback);
                    }
                })
                .addOnFailureListener(e -> callback.onError("Failed to verify email uniqueness: " + e.getMessage()));
    }

    private void persistIntern(@NonNull Intern intern, boolean isNew, String adminUid, @NonNull RepositoryCallback<Intern> callback) {
        String docId = intern.getInternId();
        if (docId == null || docId.trim().isEmpty()) {
            callback.onError("Enrollment ID cannot be empty.");
            return;
        }

        DocumentReference internRef = firestore.collection(Constants.COLLECTION_INTERNS).document(docId);
        intern.setUpdatedAt(Timestamp.now());
        if (isNew) {
            intern.setCreatedBy(adminUid);
            intern.setCreatedAt(Timestamp.now());
        }

        internRef.set(intern, SetOptions.merge())
                .addOnSuccessListener(aVoid -> {
                    if (!isNew) {
                        String linkedUid = intern.getUid();
                        if (linkedUid != null && !linkedUid.trim().isEmpty()) {
                            Map<String, Object> userSync = new HashMap<>();
                            userSync.put("isActive", InternStatus.ACTIVE.name().equalsIgnoreCase(intern.getStatus()));
                            userSync.put("updatedAt", FieldValue.serverTimestamp());
                            if (intern.getFullName() != null) {
                                userSync.put("displayName", intern.getFullName());
                            }
                            if (intern.getDepartmentId() != null) {
                                userSync.put("departmentId", intern.getDepartmentId());
                            }
                            firestore.collection(Constants.COLLECTION_USERS).document(linkedUid.trim())
                                    .update(userSync);
                        }
                    }
                    // Record Audit Log & persist enrollment sequence counter only on successful save
                    if (isNew) {
                        long savedSeq = EnrollmentIdGenerator.extractDteSequenceNumber(docId);
                        if (savedSeq > 0) {
                            Map<String, Object> seqUpdate = new HashMap<>();
                            seqUpdate.put("currentEnrollmentSequence", savedSeq);
                            firestore.collection(Constants.COLLECTION_SETTINGS)
                                    .document(Constants.DOC_GLOBAL_SETTINGS)
                                    .set(seqUpdate, SetOptions.merge());
                        }
                    }
                    String action = isNew ? "INTERN_ENROLLED" : "INTERN_UPDATED";
                    String desc = (isNew ? "Enrolled new intern " : "Updated intern ") + intern.getFullName() + " (" + docId + ")";
                    recordAuditLog(adminUid, action, docId, desc);
                    callback.onSuccess(intern);
                })
                .addOnFailureListener(e -> callback.onError("Failed to save intern: " + e.getMessage()));
    }

    /**
     * Permanently removes an intern from Team Directory and immediately revokes app access
     * on any linked user account while preserving historical attendance/payroll records.
     */
    public void deleteIntern(@NonNull String internId, String adminUid, @NonNull RepositoryCallback<Void> callback) {
        DocumentReference internRef = firestore.collection(Constants.COLLECTION_INTERNS).document(internId);
        internRef.get().addOnSuccessListener(doc -> {
            if (!doc.exists()) {
                callback.onError("Intern record not found.");
                return;
            }
            String fullName = doc.getString("fullName");
            String linkedUid = doc.getString("uid");
            if (linkedUid == null || linkedUid.trim().isEmpty()) {
                linkedUid = doc.getString("authUid");
            }
            final String uidToRevoke = linkedUid != null ? linkedUid.trim() : "";

            internRef.delete()
                    .addOnSuccessListener(aVoid -> {
                        Map<String, Object> revokeData = new HashMap<>();
                        revokeData.put("isActive", false);
                        revokeData.put("internId", "");
                        revokeData.put("role", "REVOKED");
                        revokeData.put("deletedAt", FieldValue.serverTimestamp());
                        revokeData.put("updatedAt", FieldValue.serverTimestamp());

                        if (!uidToRevoke.isEmpty()) {
                            firestore.collection(Constants.COLLECTION_USERS).document(uidToRevoke)
                                    .update(revokeData);
                        }

                        // Also revoke any /users doc still pointing to this internId
                        firestore.collection(Constants.COLLECTION_USERS)
                                .whereEqualTo("internId", internId)
                                .get()
                                .addOnSuccessListener(userQuery -> {
                                    if (userQuery != null) {
                                        for (DocumentSnapshot uDoc : userQuery.getDocuments()) {
                                            uDoc.getReference().update(revokeData);
                                        }
                                    }
                                });

                        recordAuditLog(adminUid, "INTERN_DELETED", internId,
                                "Removed intern " + (fullName != null ? fullName : internId)
                                        + " (" + internId + ") from Team Directory and denied app access.");
                        callback.onSuccess(null);
                    })
                    .addOnFailureListener(e -> callback.onError("Failed to delete intern: " + e.getMessage()));
        }).addOnFailureListener(e -> callback.onError("Failed to look up intern record: " + e.getMessage()));
    }

    /**
     * Toggles an intern's active status and propagates the state to the user account if linked.
     */
    public void updateInternStatus(@NonNull String internId, @NonNull InternStatus newStatus,
                                   String adminUid, String reason, @NonNull RepositoryCallback<Void> callback) {
        DocumentReference internRef = firestore.collection(Constants.COLLECTION_INTERNS).document(internId);

        internRef.get().addOnSuccessListener(doc -> {
            if (!doc.exists()) {
                callback.onError("Intern not found.");
                return;
            }

            String linkedUid = doc.getString("uid");
            Map<String, Object> update = new HashMap<>();
            update.put("status", newStatus.name());
            update.put("updatedAt", FieldValue.serverTimestamp());

            internRef.update(update).addOnSuccessListener(aVoid -> {
                // If intern has logged in with an Auth UID, update their user record to enforce session block
                if (linkedUid != null && !linkedUid.trim().isEmpty()) {
                    boolean isActive = (newStatus == InternStatus.ACTIVE);
                    firestore.collection(Constants.COLLECTION_USERS).document(linkedUid)
                            .update("isActive", isActive);
                }

                // Record Audit Log
                String action = "INTERN_STATUS_CHANGED";
                String desc = "Changed intern " + internId + " status to " + newStatus.name() + ". Reason: " + (reason != null ? reason : "Administrative decision");
                recordAuditLog(adminUid, action, internId, desc);
                callback.onSuccess(null);
            }).addOnFailureListener(e -> callback.onError("Failed to update status: " + e.getMessage()));
        }).addOnFailureListener(e -> callback.onError("Failed to read intern record: " + e.getMessage()));
    }

    /**
     * Fetches departments, seeding default company departments if the collection is empty.
     */
    public void getDepartments(@NonNull RepositoryCallback<List<Department>> callback) {
        firestore.collection(Constants.COLLECTION_DEPARTMENTS).get()
                .addOnSuccessListener(querySnapshot -> {
                    if (querySnapshot.isEmpty()) {
                        seedDefaultDepartments(callback);
                    } else {
                        List<Department> list = new ArrayList<>();
                        for (DocumentSnapshot doc : querySnapshot.getDocuments()) {
                            Department dept = doc.toObject(Department.class);
                            if (dept != null) {
                                dept.setDepartmentId(doc.getId());
                                list.add(dept);
                            }
                        }
                        callback.onSuccess(list);
                    }
                })
                .addOnFailureListener(e -> callback.onError("Failed to load departments: " + e.getMessage()));
    }

    private void seedDefaultDepartments(RepositoryCallback<List<Department>> callback) {
        List<Department> defaults = new ArrayList<>();
        defaults.add(new Department("dept_dm", "Digital Marketing & Social Media", "DM"));
        defaults.add(new Department("dept_gd", "Graphic Design & Video Editing", "GD"));
        defaults.add(new Department("dept_cw", "Content Writing & Research", "CW"));
        defaults.add(new Department("dept_se", "Web & Software Development", "SE"));
        defaults.add(new Department("dept_pd", "Product & UI/UX Design", "PD"));
        defaults.add(new Department("dept_hr", "Operations & Coordination", "OP"));

        for (Department dept : defaults) {
            firestore.collection(Constants.COLLECTION_DEPARTMENTS).document(dept.getDepartmentId()).set(dept);
        }
        callback.onSuccess(defaults);
    }

    /**
     * Updates an intern's hourly rate via Cloud Function with direct Firestore fallback for Spark plan.
     * New rates apply only to future attendance sessions.
     */
    public void updateInternHourlyRate(@NonNull String internId, double newRate, String adminUid, String reason, @NonNull RepositoryCallback<Void> callback) {
        if (newRate <= 0) {
            callback.onError("Hourly rate must be greater than zero.");
            return;
        }
        if (reason == null || reason.trim().isEmpty()) {
            callback.onError("Mandatory reason is required for updating hourly rate.");
            return;
        }

        directUpdateInternHourlyRate(internId, newRate, adminUid, reason, callback);
    }

    private void directUpdateInternHourlyRate(@NonNull String internId, double newRate, String adminUid, String reason, @NonNull RepositoryCallback<Void> callback) {
        Map<String, Object> updates = new HashMap<>();
        updates.put("hourlyRate", newRate);
        updates.put("lastRateUpdateReason", reason.trim());
        updates.put("lastRateUpdatedBy", adminUid);
        updates.put("updatedAt", FieldValue.serverTimestamp());

        firestore.collection(Constants.COLLECTION_INTERNS).document(internId)
                .update(updates)
                .addOnSuccessListener(aVoid -> {
                    com.example.worksync.utils.AuditLogger.logAdminAction(
                            adminUid, "HOURLY_RATE_UPDATED", "INTERN", internId,
                            "Updated hourly rate to ₹" + newRate + "/hr. Reason: " + reason.trim());
                    callback.onSuccess(null);
                })
                .addOnFailureListener(e -> callback.onError("Failed to update hourly rate: " + e.getMessage()));
    }

    private void recordAuditLog(String actorUid, String action, String targetId, String description) {
        com.example.worksync.utils.AuditLogger.logAdminAction(actorUid, action, "INTERN", targetId, description);
    }
}
