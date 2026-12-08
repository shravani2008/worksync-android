package com.example.worksync.utils;

/**
 * Global Constants for WorkSync Application.
 */
public final class Constants {

    private Constants() {}

    // Firestore Collection Names
    public static final String COLLECTION_USERS = "users";
    public static final String COLLECTION_INTERNS = "interns";
    public static final String COLLECTION_DEPARTMENTS = "departments";
    public static final String COLLECTION_QR_SESSIONS = "qr_sessions";
    public static final String COLLECTION_ATTENDANCE = "attendance";
    public static final String COLLECTION_LEAVE_REQUESTS = "leave_requests";
    public static final String COLLECTION_PAYROLL = "payroll";
    public static final String COLLECTION_HOLIDAYS = "holidays";
    public static final String COLLECTION_AUDIT_LOGS = "audit_logs";
    public static final String COLLECTION_SETTINGS = "app_settings";
    public static final String DOC_GLOBAL_SETTINGS = "global";

    // Intent & Bundle Keys
    public static final String EXTRA_INTERN_ID = "extra_intern_id";
    public static final String EXTRA_USER_ROLE = "extra_user_role";
    public static final String EXTRA_QR_ACTION = "extra_qr_action";
    public static final String EXTRA_PAYROLL_ID = "extra_payroll_id";
    public static final String EXTRA_LEAVE_REQUEST_ID = "extra_leave_request_id";
    public static final String EXTRA_DATE = "extra_date";

    // Authorized Executive / Administrator Emails
    // PRIMARY_ADMIN_EMAIL is Admin on both Android App and Web Portal.
    // SECONDARY_ADMIN_EMAIL acts as Admin on Web Portal & Firestore rules, and signs in as Student on Android App.
    public static final String PRIMARY_ADMIN_EMAIL = "coo@samiti.org";
    public static final String SECONDARY_ADMIN_EMAIL = "08shravanipatil@gmail.com";

    // Default System Values
    public static final double DEFAULT_HOURLY_RATE = 70.0;
    public static final String DEFAULT_CURRENCY = "₹";
    public static final int QR_SESSION_VALIDITY_SECONDS = 45;
    public static final int DEFAULT_PAID_LEAVES_PER_MONTH = 0;
    public static final int DEFAULT_EMERGENCY_LEAVES_PER_MONTH = 1;
}
