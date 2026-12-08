package com.example.worksync.ui.admin;

import android.content.Intent;
import android.os.Bundle;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.widget.TextView;
import androidx.activity.OnBackPressedCallback;
import androidx.annotation.NonNull;
import androidx.appcompat.app.ActionBarDrawerToggle;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.view.GravityCompat;
import androidx.fragment.app.Fragment;
import com.example.worksync.R;
import com.example.worksync.data.model.QRSessionAction;
import com.example.worksync.databinding.ActivityAdminMainBinding;
import com.example.worksync.ui.admin.audit.AuditLogActivity;
import com.example.worksync.ui.admin.holidays.HolidayManagementActivity;
import com.example.worksync.ui.admin.payroll.PayrollManagementActivity;
import com.example.worksync.ui.admin.reports.ReportsActivity;
import com.example.worksync.ui.auth.LoginActivity;
import com.example.worksync.utils.Constants;
import com.example.worksync.utils.PreferenceManager;
import com.example.worksync.utils.ThemeHelper;
import com.google.android.material.chip.Chip;
import com.google.android.material.navigation.NavigationView;
import com.google.firebase.auth.FirebaseAuth;

public class AdminMainActivity extends AppCompatActivity implements NavigationView.OnNavigationItemSelectedListener {

    private ActivityAdminMainBinding binding;
    private PreferenceManager preferenceManager;
    private ActionBarDrawerToggle drawerToggle;
    private final java.util.List<com.google.firebase.firestore.ListenerRegistration> adminAlertListeners = new java.util.ArrayList<>();
    private final java.util.Set<String> knownPendingLeaveIds = new java.util.HashSet<>();
    private boolean pendingLeavesSeeded = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityAdminMainBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        preferenceManager = new PreferenceManager(this);

        com.google.firebase.auth.FirebaseUser activeUser = FirebaseAuth.getInstance().getCurrentUser();
        String activeEmail = (activeUser != null && activeUser.getEmail() != null)
                ? activeUser.getEmail() : preferenceManager.getEmail();
        if (!com.example.worksync.data.repository.AuthRepository.isAuthorizedAdminEmail(activeEmail)) {
            FirebaseAuth.getInstance().signOut();
            preferenceManager.clearSession();
            Intent intent = new Intent(this, LoginActivity.class);
            intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
            startActivity(intent);
            finish();
            return;
        }

        setSupportActionBar(binding.toolbarAdmin);

        setupDrawer();
        setupBackPressedHandler();
        requestNotificationPermissionIfNeeded();
        attachRealtimeAdminAlertWatchers();

        if (savedInstanceState == null) {
            loadFragment(new AdminDashboardFragment(), "Dashboard Overview");
            binding.navigationViewAdmin.setCheckedItem(R.id.nav_admin_dashboard);
        }
    }

    private void requestNotificationPermissionIfNeeded() {
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
            if (androidx.core.content.ContextCompat.checkSelfPermission(
                    this, android.Manifest.permission.POST_NOTIFICATIONS)
                    != android.content.pm.PackageManager.PERMISSION_GRANTED) {
                requestPermissions(new String[]{android.Manifest.permission.POST_NOTIFICATIONS}, 502);
            }
        }
    }

    private void attachRealtimeAdminAlertWatchers() {
        com.google.firebase.firestore.FirebaseFirestore db =
                com.google.firebase.firestore.FirebaseFirestore.getInstance();

        adminAlertListeners.add(db.collection(Constants.COLLECTION_LEAVE_REQUESTS)
                .whereEqualTo("status", "PENDING")
                .addSnapshotListener((snapshots, e) -> {
                    if (snapshots == null) return;
                    if (!pendingLeavesSeeded) {
                        for (com.google.firebase.firestore.DocumentSnapshot doc : snapshots.getDocuments()) {
                            knownPendingLeaveIds.add(doc.getId());
                        }
                        pendingLeavesSeeded = true;
                        return;
                    }
                    for (com.google.firebase.firestore.DocumentSnapshot doc : snapshots.getDocuments()) {
                        if (!knownPendingLeaveIds.contains(doc.getId())) {
                            knownPendingLeaveIds.add(doc.getId());
                            String internName = doc.getString("internName");
                            String reason = doc.getString("reason");
                            String title = "New Leave Request: " + (internName != null ? internName : "Student");
                            String msg = reason != null ? reason : "Tap to review leave request.";

                            com.example.worksync.utils.NotificationHelper.showNotification(
                                    this, com.example.worksync.WorkSyncApp.CHANNEL_LEAVE_ID,
                                    doc.getId().hashCode(), title, msg, AdminMainActivity.class);

                            com.google.android.material.snackbar.Snackbar.make(binding.adminCoordinatorLayout, title,
                                    com.google.android.material.snackbar.Snackbar.LENGTH_LONG)
                                    .setAction("Review", v -> loadFragment(new LeaveApprovalFragment(), "Leave Approvals"))
                                    .show();
                        }
                    }
                }));
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        for (com.google.firebase.firestore.ListenerRegistration reg : adminAlertListeners) {
            if (reg != null) reg.remove();
        }
        adminAlertListeners.clear();
    }

    private void setupDrawer() {
        drawerToggle = new ActionBarDrawerToggle(
                this,
                binding.adminDrawerLayout,
                binding.toolbarAdmin,
                R.string.navigation_drawer_open,
                R.string.navigation_drawer_close
        );
        binding.adminDrawerLayout.addDrawerListener(drawerToggle);
        drawerToggle.getDrawerArrowDrawable().setColor(android.graphics.Color.WHITE);
        drawerToggle.syncState();

        binding.navigationViewAdmin.setNavigationItemSelectedListener(this);

        // Bind header information
        View headerView = binding.navigationViewAdmin.getHeaderView(0);
        if (headerView != null) {
            TextView tvName = headerView.findViewById(R.id.tvAdminDrawerName);
            TextView tvEmail = headerView.findViewById(R.id.tvAdminDrawerEmail);
            Chip chipRole = headerView.findViewById(R.id.chipAdminDrawerRole);

            String name = preferenceManager.getDisplayName();
            String email = preferenceManager.getEmail();
            com.example.worksync.data.model.UserRole role = preferenceManager.getUserRole();

            if (tvName != null) tvName.setText(name != null ? name : "COO Administrator");
            if (tvEmail != null) tvEmail.setText(email != null ? email : Constants.PRIMARY_ADMIN_EMAIL);
            if (chipRole != null) chipRole.setText(role.name().replace("_", " "));
        }
    }

    private void setupBackPressedHandler() {
        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override
            public void handleOnBackPressed() {
                if (binding.adminDrawerLayout.isDrawerOpen(GravityCompat.START)) {
                    binding.adminDrawerLayout.closeDrawer(GravityCompat.START);
                } else {
                    setEnabled(false);
                    getOnBackPressedDispatcher().onBackPressed();
                }
            }
        });
    }

    @Override
    public boolean onNavigationItemSelected(@NonNull MenuItem item) {
        int id = item.getItemId();

        if (id == R.id.nav_admin_dashboard) {
            loadFragment(new AdminDashboardFragment(), "Dashboard Overview");
        } else if (id == R.id.nav_admin_interns) {
            loadFragment(new InternManagementFragment(), "Team Intern");
        } else if (id == R.id.nav_admin_add_intern) {
            openAddIntern();
        } else if (id == R.id.nav_admin_qr_host) {
            launchDynamicQR(QRSessionAction.ENTRY);
        } else if (id == R.id.nav_admin_live_attendance) {
            loadFragment(LiveAttendanceFragment.newInstance(false), "Live Attendance");
        } else if (id == R.id.nav_admin_attendance_history) {
            loadFragment(LiveAttendanceFragment.newInstance(true), "Attendance History");
        } else if (id == R.id.nav_admin_leaves) {
            loadFragment(new LeaveApprovalFragment(), "Leave Approvals");
        } else if (id == R.id.nav_admin_payroll) {
            startActivity(new Intent(this, PayrollManagementActivity.class));
        } else if (id == R.id.nav_admin_holidays) {
            startActivity(new Intent(this, HolidayManagementActivity.class));
        } else if (id == R.id.nav_admin_reports) {
            startActivity(new Intent(this, ReportsActivity.class));
        } else if (id == R.id.nav_admin_audit) {
            startActivity(new Intent(this, AuditLogActivity.class));
        } else if (id == R.id.nav_admin_settings) {
            showSystemSettingsDialog();
        } else if (id == R.id.nav_admin_signout) {
            confirmSignOut();
        }

        binding.adminDrawerLayout.closeDrawer(GravityCompat.START);
        return true;
    }

    private void showSystemSettingsDialog() {
        com.google.firebase.auth.FirebaseUser currentUser = FirebaseAuth.getInstance().getCurrentUser();
        String signedInEmail = (currentUser != null && currentUser.getEmail() != null)
                ? currentUser.getEmail() : preferenceManager.getEmail();

        new AlertDialog.Builder(this)
                .setTitle("Student Welfare Association • Settings")
                .setMessage("Workplace 360 Digital Team Portal v1.0\n" +
                        "Signed-in Admin: " + (signedInEmail != null ? signedInEmail : "Not verified") + "\n\n" +
                        "Security & System Status:\n" +
                        "• App Check: ACTIVE\n" +
                        "• Dynamic QR Tokens: 32-byte SHA-256 (45s window)\n" +
                        "• Daily Work-Type Rates: ₹50 / ₹70 / ₹80 / ₹90 / ₹100 / Custom\n" +
                        "• Sunday & Holiday Exclusion: Enabled\n" +
                        "• Activity Audit Trail: Append-Only Enabled\n\n" +
                        "Tap 'Test DB Connection' below to verify live Firebase Firestore connectivity.")
                .setPositiveButton("OK", null)
                .setNeutralButton("Test DB Connection", (d, w) -> runDatabaseHealthCheck())
                .show();
    }

    private void runDatabaseHealthCheck() {
        com.google.firebase.firestore.FirebaseFirestore db =
                com.google.firebase.firestore.FirebaseFirestore.getInstance();
        com.google.firebase.auth.FirebaseUser authUser = FirebaseAuth.getInstance().getCurrentUser();
        if (authUser == null) {
            new AlertDialog.Builder(this)
                    .setTitle("Database Health Check")
                    .setMessage("Firebase Auth session is not active. Please sign in again.")
                    .setPositiveButton("OK", null)
                    .show();
            return;
        }

        StringBuilder report = new StringBuilder();
        report.append("Firebase Project: worksync-429ab\n");
        report.append("Auth User: ").append(authUser.getEmail()).append("\n");
        report.append("UID: ").append(authUser.getUid()).append("\n\n");

        com.google.android.gms.tasks.Task<com.google.firebase.firestore.QuerySnapshot> tInterns =
                db.collection(Constants.COLLECTION_INTERNS).get();
        com.google.android.gms.tasks.Task<com.google.firebase.firestore.QuerySnapshot> tAtt =
                db.collection(Constants.COLLECTION_ATTENDANCE).get();
        com.google.android.gms.tasks.Task<com.google.firebase.firestore.QuerySnapshot> tLeaves =
                db.collection(Constants.COLLECTION_LEAVE_REQUESTS).get();
        com.google.android.gms.tasks.Task<com.google.firebase.firestore.QuerySnapshot> tPayroll =
                db.collection(Constants.COLLECTION_PAYROLL).get();
        com.google.android.gms.tasks.Task<com.google.firebase.firestore.QuerySnapshot> tHolidays =
                db.collection(Constants.COLLECTION_HOLIDAYS).get();

        com.google.android.gms.tasks.Tasks.whenAllComplete(tInterns, tAtt, tLeaves, tPayroll, tHolidays)
                .addOnSuccessListener(tasks -> {
                    report.append("Database Collection Status:\n");
                    appendCollectionStatus(report, "Team Students (interns)", tInterns);
                    appendCollectionStatus(report, "Attendance (attendance)", tAtt);
                    appendCollectionStatus(report, "Leave Requests (leave_requests)", tLeaves);
                    appendCollectionStatus(report, "Payroll Slips (payroll)", tPayroll);
                    appendCollectionStatus(report, "Holidays (holidays)", tHolidays);

                    new AlertDialog.Builder(this)
                            .setTitle("Database Health Check")
                            .setMessage(report.toString())
                            .setPositiveButton("OK", null)
                            .show();
                });
    }

    private void appendCollectionStatus(StringBuilder sb, String label,
                                        com.google.android.gms.tasks.Task<com.google.firebase.firestore.QuerySnapshot> task) {
        if (task.isSuccessful() && task.getResult() != null) {
            sb.append("✓ ").append(label).append(": CONNECTED (")
              .append(task.getResult().size()).append(" docs)\n");
        } else {
            String err = task.getException() != null ? task.getException().getMessage() : "Error";
            sb.append("✗ ").append(label).append(": ").append(err).append("\n");
        }
    }

    public void launchDynamicQR(QRSessionAction action) {
        Intent intent = new Intent(this, com.example.worksync.ui.admin.qrmanagement.DynamicQRHostActivity.class);
        intent.putExtra(Constants.EXTRA_QR_ACTION, action.name());
        startActivity(intent);
    }

    public void openAddIntern() {
        startActivity(new Intent(this, com.example.worksync.ui.admin.interns.AddInternActivity.class));
    }

    public void loadFragment(Fragment fragment, String title) {
        if (getSupportActionBar() != null) {
            getSupportActionBar().setTitle(title);
        }
        getSupportFragmentManager()
                .beginTransaction()
                .replace(R.id.fragmentContainerAdmin, fragment)
                .commit();
    }

    @Override
    public boolean onCreateOptionsMenu(Menu menu) {
        MenuItem themeItem = menu.add(Menu.NONE, 901, Menu.NONE,
                ThemeHelper.getToggleButtonLabel(preferenceManager));
        android.graphics.drawable.Drawable themeIcon =
                androidx.core.content.ContextCompat.getDrawable(this, R.drawable.ic_theme_mode);
        if (themeIcon != null) {
            themeIcon = themeIcon.mutate();
            themeIcon.setTint(android.graphics.Color.WHITE);
            themeItem.setIcon(themeIcon);
        }
        themeItem.setShowAsAction(MenuItem.SHOW_AS_ACTION_ALWAYS);
        return true;
    }

    @Override
    public boolean onOptionsItemSelected(@NonNull MenuItem item) {
        if (item.getItemId() == 901) {
            ThemeHelper.toggleDarkMode(preferenceManager);
            invalidateOptionsMenu();
            return true;
        }
        return super.onOptionsItemSelected(item);
    }

    private void confirmSignOut() {
        new AlertDialog.Builder(this)
                .setTitle("Sign Out")
                .setMessage("Are you sure you want to sign out of the Workplace 360 Admin Portal?")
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
