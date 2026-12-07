package com.example.worksync.data.model;

public enum PaymentStatus {
    UNPAID,
    PAID;

    public static PaymentStatus fromString(String statusStr) {
        if (statusStr == null) return UNPAID;
        try {
            return PaymentStatus.valueOf(statusStr.toUpperCase().trim());
        } catch (IllegalArgumentException e) {
            return UNPAID;
        }
    }
}
