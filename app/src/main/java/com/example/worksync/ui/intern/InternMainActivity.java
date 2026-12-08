package com.example.worksync.ui.intern;

import android.content.Intent;
import android.os.Bundle;
import android.view.Menu;
import android.view.MenuItem;
import android.widget.Toast;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.fragment.app.Fragment;
import com.example.worksync.R;
import com.example.worksync.databinding.ActivityInternMainBinding;
import com.example.worksync.ui.auth.LoginActivity;
import com.example.worksync.utils.PreferenceManager;
import com.example.worksync.utils.ThemeHelper;
import com.example.worksync.utils.WindowInsetsHelper;
import com.google.firebase.auth.FirebaseAuth;

public class InternMainActivity extends AppCompatActivity {

    public static final int TAB_HOME = 0;
    public static final int TAB_ATTENDANCE = 1;
    public static final int TAB_LEAVE = 2;
    public static final int TAB_PAYROLL = 3;

    private ActivityInternMainBinding binding;
    private PreferenceManager preferenceManager;
    private final java.util.List<com.google.firebase.firestore.ListenerRegistration> liveAlertListeners = new java.util.ArrayList<>();
    private final java.util.Map<String, String> knownLeaveStatuses = new java.util.HashMap<>();
    private boolean leavesSeeded = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityInternMainBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());
        WindowInsetsHelper.applySystemBarInsets(binding.getRoot(), binding.toolbarIntern);

        preferenceManager = new PreferenceManager(this);

        setSupportActionBar(binding.toolbarIntern);
        if (getSupportActionBar() != null) {
            String name = preferenceManager.getDisplayName();
            getSupportActionBar().setTitle("Workplace 360");
            getSupportActionBar().setSubtitle(name != null ? name : "Student Workspace");
        }

        requestNotificationPermissionIfNeeded();
        initNavigation();
        attachRealtimeAlertWatchers();

        if (savedInstanceState == null) {
            loadFragment(new InternHomeFragment());
        }
    }

    private void requestNotificationPermissionIfNeeded() {
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
            if (androidx.core.content.ContextCompat.checkSelfPermission(
                    this, android.Manifest.permission.POST_NOTIFICATIONS)
                    != android.content.pm.PackageManager.PERMISSION_GRANTED) {
                requestPermissions(new String[]{android.Manifest.permission.POST_NOTIFICATIONS}, 501);
            }
        }
    }

    private void attachRealtimeAlertWatchers() {
        String internId = preferenceManager.getInternId();
        String uid = preferenceManager.getUid();
        com.google.firebase.firestore.FirebaseFirestore db =
                com.google.firebase.firestore.FirebaseFirestore.getInstance();

        if (uid != null && !uid.isEmpty()) {
            liveAlertListeners.add(db.collection(com.example.worksync.utils.Constants.COLLECTION_USERS)
                    .document(uid)
                    .addSnapshotListener((doc, e) -> {
                        if (isFinishing() || isDestroyed() || doc == null) return;
                        if (!doc.exists()) {
                            forceRevokeSession("Access Denied: Your account has been removed.");
                            return;
                        }
                        Boolean active = doc.getBoolean("isActive");
                        String role = doc.getString("role");
                        String linkedIntern = doc.getString("internId");
                        if (Boolean.FALSE.equals(active) || "REVOKED".equalsIgnoreCase(role)
                                || linkedIntern == null || linkedIntern.trim().isEmpty()) {
                            forceRevokeSession("Access Denied: Your student access was revoked by Administrator.");
                        }
                    }));
        }

        if (internId == null || internId.isEmpty()) {
            forceRevokeSession("Access Denied: No active student enrollment found.");
            return;
        }

        liveAlertListeners.add(db.collection(com.example.worksync.utils.Constants.COLLECTION_INTERNS)
                .document(internId)
                .addSnapshotListener((doc, e) -> {
                    if (isFinishing() || isDestroyed()) return;
                    if (e != null && e.getCode() == com.google.firebase.firestore.FirebaseFirestoreException.Code.PERMISSION_DENIED) {
                        forceRevokeSession("Access Denied: Your intern profile is no longer authorized.");
                        return;
                    }
                    if (doc != null) {
                        if (!doc.exists()) {
                            forceRevokeSession("Access Denied: Your profile was deleted from Team Intern.");
                            return;
                        }
                        String status = doc.getString("status");
                        if (status != null && !"ACTIVE".equalsIgnoreCase(status)) {
                            forceRevokeSession("Access Denied: Your intern status is " + status + ".");
                            return;
                        }
                        String latestName = doc.getString("fullName");
                        if (latestName != null && !latestName.trim().isEmpty() && getSupportActionBar() != null) {
                            getSupportActionBar().setSubtitle(latestName.trim());
                        }
                    }
                }));

        // Watch Leave Approvals / Rejections in real time across all tabs
        liveAlertListeners.add(db.collection(com.example.worksync.utils.Constants.COLLECTION_LEAVE_REQUESTS)
                .whereEqualTo("internId", internId)
                .addSnapshotListener((snapshots, e) -> {
                    if (snapshots == null) return;
                    if (!leavesSeeded) {
                        for (com.google.firebase.firestore.DocumentSnapshot doc : snapshots.getDocuments()) {
                            knownLeaveStatuses.put(doc.getId(), doc.getString("status"));
                        }
                        leavesSeeded = true;
                        return;
                    }
                    for (com.google.firebase.firestore.DocumentSnapshot doc : snapshots.getDocuments()) {
                        String id = doc.getId();
                        String newStatus = doc.getString("status");
                        String oldStatus = knownLeaveStatuses.get(id);
                        knownLeaveStatuses.put(id, newStatus);

                        if (newStatus != null && !newStatus.equals(oldStatus)
                                && ("APPROVED".equalsIgnoreCase(newStatus) || "REJECTED".equalsIgnoreCase(newStatus))) {
                            String remarks = doc.getString("adminRemarks");
                            boolean approved = "APPROVED".equalsIgnoreCase(newStatus);
                            String title = approved ? "Leave Request Accepted ✓" : "Leave Request Declined";
                            String msg = (remarks != null && !remarks.trim().isEmpty())
                                    ? (approved ? "Approved: " : "Declined: ") + remarks.trim()
                                    : (approved ? "Your leave request was approved by Admin." : "Your leave request was declined by Admin.");

                            com.example.worksync.utils.NotificationHelper.showNotification(
                                    this, com.example.worksync.WorkSyncApp.CHANNEL_LEAVE_ID,
                                    id.hashCode(), title, msg, InternMainActivity.class);

                            com.google.android.material.snackbar.Snackbar.make(binding.internCoordinatorLayout, title + " — " + msg,
                                    com.google.android.material.snackbar.Snackbar.LENGTH_LONG)
                                    .setAction("View", v -> navigateToTab(TAB_LEAVE))
                                    .show();
                        }
                    }
                }));
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        for (com.google.firebase.firestore.ListenerRegistration reg : liveAlertListeners) {
            if (reg != null) reg.remove();
        }
        liveAlertListeners.clear();
    }

    private void initNavigation() {
        binding.bottomNavIntern.setOnItemSelectedListener(item -> {
            int itemId = item.getItemId();
            if (itemId == R.id.nav_intern_home) {
                loadFragment(new InternHomeFragment());
                return true;
            } else if (itemId == R.id.nav_intern_attendance) {
                loadFragment(new AttendanceHistoryFragment());
                return true;
            } else if (itemId == R.id.nav_intern_leave) {
                loadFragment(new LeaveManagementFragment());
                return true;
            } else if (itemId == R.id.nav_intern_payroll) {
                loadFragment(new PayrollHistoryFragment());
                return true;
            }
            return false;
        });
    }

    public void navigateToTab(int tabIndex) {
        if (tabIndex == TAB_HOME) {
            binding.bottomNavIntern.setSelectedItemId(R.id.nav_intern_home);
        } else if (tabIndex == TAB_ATTENDANCE) {
            binding.bottomNavIntern.setSelectedItemId(R.id.nav_intern_attendance);
        } else if (tabIndex == TAB_LEAVE) {
            binding.bottomNavIntern.setSelectedItemId(R.id.nav_intern_leave);
        } else if (tabIndex == TAB_PAYROLL) {
            binding.bottomNavIntern.setSelectedItemId(R.id.nav_intern_payroll);
        }
    }

    public void openQRScanner() {
        startActivity(new Intent(this, com.example.worksync.ui.intern.qrscan.QRScannerActivity.class));
    }

    private void loadFragment(Fragment fragment) {
        getSupportFragmentManager()
                .beginTransaction()
                .replace(R.id.fragmentContainerIntern, fragment)
                .commit();
    }

    @Override
    public boolean onCreateOptionsMenu(Menu menu) {
        MenuItem themeItem = menu.add(Menu.NONE, 102, Menu.NONE,
                ThemeHelper.getToggleButtonLabel(preferenceManager));
        android.graphics.drawable.Drawable themeIcon =
                androidx.core.content.ContextCompat.getDrawable(this, R.drawable.ic_theme_mode);
        if (themeIcon != null) {
            themeIcon = themeIcon.mutate();
            themeIcon.setTint(android.graphics.Color.WHITE);
            themeItem.setIcon(themeIcon);
        }
        themeItem.setShowAsAction(MenuItem.SHOW_AS_ACTION_ALWAYS);

        MenuItem signOutItem = menu.add(Menu.NONE, 101, Menu.NONE, "Sign Out");
        android.graphics.drawable.Drawable icon = androidx.core.content.ContextCompat.getDrawable(this, R.drawable.ic_logout);
        if (icon != null) {
            icon = icon.mutate();
            icon.setTint(android.graphics.Color.WHITE);
            signOutItem.setIcon(icon);
        }
        signOutItem.setShowAsAction(MenuItem.SHOW_AS_ACTION_ALWAYS);
        return true;
    }

    @Override
    public boolean onOptionsItemSelected(@NonNull MenuItem item) {
        if (item.getItemId() == 102) {
            ThemeHelper.toggleDarkMode(preferenceManager);
            invalidateOptionsMenu();
            return true;
        }
        if (item.getItemId() == 101) {
            confirmSignOut();
            return true;
        }
        return super.onOptionsItemSelected(item);
    }

    private boolean sessionRevoked = false;

    private void forceRevokeSession(String message) {
        if (sessionRevoked || isFinishing() || isDestroyed()) return;
        sessionRevoked = true;
        for (com.google.firebase.firestore.ListenerRegistration reg : liveAlertListeners) {
            if (reg != null) reg.remove();
        }
        liveAlertListeners.clear();
        FirebaseAuth.getInstance().signOut();
        preferenceManager.clearSession();
        Toast.makeText(this, message, Toast.LENGTH_LONG).show();
        Intent intent = new Intent(this, LoginActivity.class);
        intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        startActivity(intent);
        finish();
    }

    private void confirmSignOut() {
        new AlertDialog.Builder(this)
                .setTitle("Sign Out")
                .setMessage("Are you sure you want to sign out of Workplace 360?")
                .setPositiveButton("Sign Out", (dialog, which) -> {
                    FirebaseAuth.getInstance().signOut();
                    preferenceManager.clearSession();
                    Intent intent = new Intent(this, LoginActivity.class);
                    intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
                    startActivity(intent);
                    finish();
                })
                .setNegativeButton("Cancel", null)
                .show();
    }
}
