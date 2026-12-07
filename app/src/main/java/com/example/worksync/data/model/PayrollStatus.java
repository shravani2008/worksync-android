package com.example.worksync.data.model;

public enum PayrollStatus {
    DRAFT,
    PENDING_APPROVAL,
    PENDING_ADMIN_REVIEW,
    APPROVED,
    PAID,
    ADJUSTED;

    public static PayrollStatus fromString(String statusStr) {
        if (statusStr == null) return DRAFT;
        try {
            return PayrollStatus.valueOf(statusStr.toUpperCase().trim());
        } catch (IllegalArgumentException e) {
            return DRAFT;
        }
    }
}
