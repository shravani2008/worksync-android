package com.example.worksync.data.model;

public enum QRSessionStatus {
    ACTIVE,
    EXPIRED,
    REVOKED;

    public static QRSessionStatus fromString(String statusStr) {
        if (statusStr == null) return ACTIVE;
        try {
            return QRSessionStatus.valueOf(statusStr.toUpperCase().trim());
        } catch (IllegalArgumentException e) {
            return ACTIVE;
        }
    }
}
