package com.example.worksync.data.model;

/**
 * System roles for WorkSync role-based access control.
 */
public enum UserRole {
    SUPER_ADMIN,
    ADMIN,
    INTERN;

    public static UserRole fromString(String roleStr) {
        if (roleStr == null) return INTERN;
        try {
            return UserRole.valueOf(roleStr.toUpperCase().trim());
        } catch (IllegalArgumentException e) {
            return INTERN;
        }
    }
}
