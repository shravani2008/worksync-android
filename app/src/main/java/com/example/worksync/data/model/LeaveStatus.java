package com.example.worksync.data.model;

public enum LeaveStatus {
    PENDING,
    APPROVED,
    REJECTED,
    CANCELLED;

    public static LeaveStatus fromString(String statusStr) {
        if (statusStr == null) return PENDING;
        try {
            return LeaveStatus.valueOf(statusStr.toUpperCase().trim());
        } catch (IllegalArgumentException e) {
            return PENDING;
        }
    }
}
