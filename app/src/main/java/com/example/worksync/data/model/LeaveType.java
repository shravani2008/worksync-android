package com.example.worksync.data.model;

public enum LeaveType {
    UNPAID,
    EMERGENCY;

    public static LeaveType fromString(String typeStr) {
        if (typeStr == null) return UNPAID;
        try {
            return LeaveType.valueOf(typeStr.toUpperCase().trim());
        } catch (IllegalArgumentException e) {
            return UNPAID;
        }
    }
}
