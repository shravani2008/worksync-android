package com.example.worksync.data.model;

import com.google.firebase.Timestamp;
import com.google.firebase.firestore.ServerTimestamp;
import java.io.Serializable;
import java.util.ArrayList;
import java.util.List;

/**
 * Dynamic QR Session entity stored in Firestore 'qr_sessions/{sessionId}' collection.
 */
public class QRSession implements Serializable {

    private String sessionId;
    private String action; // ENTRY or EXIT
    private String tokenHash; // SHA-256 hash of raw cryptographic token

    @ServerTimestamp
    private Timestamp createdAt;
    private Timestamp expiresAt;
    private String status; // ACTIVE, EXPIRED, REVOKED
    private String createdBy; // Admin UID
    private List<String> scannedUserIds;
    private String workType;
    private String workTypeLabel;
    private Double applicableHourlyRate;
    private String projectName;

    public QRSession() {
        this.scannedUserIds = new ArrayList<>();
        this.status = QRSessionStatus.ACTIVE.name();
    }

    public String getSessionId() {
        return sessionId;
    }

    public void setSessionId(String sessionId) {
        this.sessionId = sessionId;
    }

    public String getAction() {
        return action;
    }

    public void setAction(String action) {
        this.action = action;
    }

    public QRSessionAction getSessionAction() {
        return QRSessionAction.fromString(action);
    }

    public String getTokenHash() {
        return tokenHash;
    }

    public void setTokenHash(String tokenHash) {
        this.tokenHash = tokenHash;
    }

    public Timestamp getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(Timestamp createdAt) {
        this.createdAt = createdAt;
    }

    public Timestamp getExpiresAt() {
        return expiresAt;
    }

    public void setExpiresAt(Timestamp expiresAt) {
        this.expiresAt = expiresAt;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    public QRSessionStatus getSessionStatus() {
        return QRSessionStatus.fromString(status);
    }

    public String getCreatedBy() {
        return createdBy;
    }

    public void setCreatedBy(String createdBy) {
        this.createdBy = createdBy;
    }

    public List<String> getScannedUserIds() {
        return scannedUserIds != null ? scannedUserIds : new ArrayList<>();
    }

    public void setScannedUserIds(List<String> scannedUserIds) {
        this.scannedUserIds = scannedUserIds;
    }

    public String getWorkType() {
        return workType;
    }

    public void setWorkType(String workType) {
        this.workType = workType;
    }

    public String getWorkTypeLabel() {
        return workTypeLabel;
    }

    public void setWorkTypeLabel(String workTypeLabel) {
        this.workTypeLabel = workTypeLabel;
    }

    public Double getApplicableHourlyRate() {
        return applicableHourlyRate;
    }

    public void setApplicableHourlyRate(Double applicableHourlyRate) {
        this.applicableHourlyRate = applicableHourlyRate;
    }

    public String getProjectName() {
        return projectName;
    }

    public void setProjectName(String projectName) {
        this.projectName = projectName;
    }

    public boolean isExpired() {
        if (QRSessionStatus.EXPIRED.name().equalsIgnoreCase(status) ||
            QRSessionStatus.REVOKED.name().equalsIgnoreCase(status)) {
            return true;
        }
        if (expiresAt != null) {
            return Timestamp.now().compareTo(expiresAt) > 0;
        }
        return false;
    }
}
