package com.example.worksync;

import android.app.Application;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.os.Build;

/**
 * Custom Application class for WorkSync.
 * Initializes notification channels and global services.
 */
public class WorkSyncApp extends Application {

    public static final String CHANNEL_ATTENDANCE_ID = "attendance_channel";
    public static final String CHANNEL_LEAVE_ID = "leave_channel";
    public static final String CHANNEL_PAYROLL_ID = "payroll_channel";

    @Override
    public void onCreate() {
        super.onCreate();
        // Apply persisted Light / Dark theme preference (defaults to Crisp Light)
        boolean darkMode = new com.example.worksync.utils.PreferenceManager(this).isDarkMode();
        androidx.appcompat.app.AppCompatDelegate.setDefaultNightMode(
                darkMode
                        ? androidx.appcompat.app.AppCompatDelegate.MODE_NIGHT_YES
                        : androidx.appcompat.app.AppCompatDelegate.MODE_NIGHT_NO);
        createNotificationChannels();
        initFirebaseAppCheck();
    }

    private void initFirebaseAppCheck() {
        try {
            if (!com.google.firebase.FirebaseApp.getApps(this).isEmpty()) {
                com.google.firebase.appcheck.FirebaseAppCheck appCheck =
                        com.google.firebase.appcheck.FirebaseAppCheck.getInstance();
                if (BuildConfig.DEBUG) {
                    appCheck.installAppCheckProviderFactory(
                            com.google.firebase.appcheck.debug.DebugAppCheckProviderFactory.getInstance()
                    );
                } else {
                    appCheck.installAppCheckProviderFactory(
                            com.google.firebase.appcheck.playintegrity.PlayIntegrityAppCheckProviderFactory.getInstance()
                    );
                }
            }
        } catch (Exception ignored) {
            // Graceful fallback during pre-configuration testing
        }
    }

    private void createNotificationChannels() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationChannel attendanceChannel = new NotificationChannel(
                    CHANNEL_ATTENDANCE_ID,
                    "Attendance & QR Alerts",
                    NotificationManager.IMPORTANCE_HIGH
            );
            attendanceChannel.setDescription("Notifications for QR punch-in and punch-out events");

            NotificationChannel leaveChannel = new NotificationChannel(
                    CHANNEL_LEAVE_ID,
                    "Leave Request Alerts",
                    NotificationManager.IMPORTANCE_DEFAULT
            );
            leaveChannel.setDescription("Notifications for leave approvals and status updates");

            NotificationChannel payrollChannel = new NotificationChannel(
                    CHANNEL_PAYROLL_ID,
                    "Payroll & Payslip Alerts",
                    NotificationManager.IMPORTANCE_DEFAULT
            );
            payrollChannel.setDescription("Notifications for payslip generation and salary updates");

            NotificationManager manager = getSystemService(NotificationManager.class);
            if (manager != null) {
                manager.createNotificationChannel(attendanceChannel);
                manager.createNotificationChannel(leaveChannel);
                manager.createNotificationChannel(payrollChannel);
            }
        }
    }
}
