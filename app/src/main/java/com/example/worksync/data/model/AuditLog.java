package com.example.worksync.data.model;

import com.google.firebase.Timestamp;
import com.google.firebase.firestore.ServerTimestamp;
import java.io.Serializable;
import java.util.Map;

/**
 * Immutable audit log entity stored in Firestore 'audit_logs/{logId}' collection.
 */
public class AuditLog implements Serializable {

    private String logId;
    private String actorUid;
    private String actorEmail;
    private String actorRole;
    private String action; // e.g. INTERN_ENROLLED, ATTENDANCE_CORRECTED, PAYROLL_APPROVED
    private String targetEntity; // INTERN, ATTENDANCE, PAYROLL, LEAVE, SETTINGS
    private String targetId;
    private String description;
    private Map<String, Object> oldValues;
    private Map<String, Object> newValues;

    @ServerTimestamp
    private Timestamp timestamp;

    public AuditLog() {}

    public AuditLog(String logId, String actorUid, String actorEmail, String actorRole,
                    String action, String targetEntity, String targetId, String description) {
        this.logId = logId;
        this.actorUid = actorUid;
        this.actorEmail = actorEmail;
        this.actorRole = actorRole;
        this.action = action;
        this.targetEntity = targetEntity;
        this.targetId = targetId;
        this.description = description;
    }

    public String getLogId() {
        return logId;
    }

    public void setLogId(String logId) {
        this.logId = logId;
    }

    public String getActorUid() {
        return actorUid;
    }

    public void setActorUid(String actorUid) {
        this.actorUid = actorUid;
    }

    public String getActorEmail() {
        return actorEmail;
    }

    public void setActorEmail(String actorEmail) {
        this.actorEmail = actorEmail;
    }

    public String getActorRole() {
        return actorRole;
    }

    public void setActorRole(String actorRole) {
        this.actorRole = actorRole;
    }

    public String getAction() {
        return action;
    }

    public void setAction(String action) {
        this.action = action;
    }

    public String getTargetEntity() {
        return targetEntity;
    }

    public void setTargetEntity(String targetEntity) {
        this.targetEntity = targetEntity;
    }

    public String getTargetId() {
        return targetId;
    }

    public void setTargetId(String targetId) {
        this.targetId = targetId;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    public Map<String, Object> getOldValues() {
        return oldValues;
    }

    public void setOldValues(Map<String, Object> oldValues) {
        this.oldValues = oldValues;
    }

    public Map<String, Object> getNewValues() {
        return newValues;
    }

    public void setNewValues(Map<String, Object> newValues) {
        this.newValues = newValues;
    }

    public Timestamp getTimestamp() {
        return timestamp;
    }

    public void setTimestamp(Timestamp timestamp) {
        this.timestamp = timestamp;
    }
}
