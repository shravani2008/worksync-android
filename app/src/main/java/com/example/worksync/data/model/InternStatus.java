package com.example.worksync.data.model;

public enum InternStatus {
    ACTIVE,
    INACTIVE,
    COMPLETED,
    SUSPENDED;

    public static InternStatus fromString(String statusStr) {
        if (statusStr == null) return ACTIVE;
        try {
            return InternStatus.valueOf(statusStr.toUpperCase().trim());
        } catch (IllegalArgumentException e) {
            return ACTIVE;
        }
    }
}
