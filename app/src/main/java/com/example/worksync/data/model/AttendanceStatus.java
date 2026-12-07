package com.example.worksync.data.model;

public enum AttendanceStatus {
    NOT_CHECKED_IN,
    CHECKED_IN,
    COMPLETED,
    INCOMPLETE,
    CORRECTION_PENDING;

    public static AttendanceStatus fromString(String statusStr) {
        if (statusStr == null) return NOT_CHECKED_IN;
        try {
            return AttendanceStatus.valueOf(statusStr.toUpperCase().trim());
        } catch (IllegalArgumentException e) {
            return NOT_CHECKED_IN;
        }
    }
}
