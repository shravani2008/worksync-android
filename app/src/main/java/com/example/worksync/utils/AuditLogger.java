package com.example.worksync.utils;

import com.example.worksync.data.model.AuditLog;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.FirebaseFirestore;
import java.util.UUID;

/**
 * Append-only Admin Activity / Audit logger for Spark & Blaze Firebase plans.
 */
public final class AuditLogger {

    private AuditLogger() {}

    public static void logAdminAction(String actorUid, String action, String targetEntity, String targetId, String description) {
        try {
            FirebaseUser currentUser = FirebaseAuth.getInstance().getCurrentUser();
            String resolvedUid = (currentUser != null && currentUser.getUid() != null)
                    ? currentUser.getUid()
                    : (actorUid != null ? actorUid : "ADMIN");
            String resolvedEmail = (currentUser != null && currentUser.getEmail() != null)
                    ? currentUser.getEmail()
                    : Constants.PRIMARY_ADMIN_EMAIL;

            String logId = UUID.randomUUID().toString();
            AuditLog log = new AuditLog(
                    logId,
                    resolvedUid,
                    resolvedEmail,
                    "ADMIN",
                    action,
                    targetEntity,
                    targetId,
                    description
            );
            FirebaseFirestore.getInstance()
                    .collection(Constants.COLLECTION_AUDIT_LOGS)
                    .document(logId)
                    .set(log);
        } catch (Exception ignored) {
            // Non-blocking audit logging
        }
    }
}
