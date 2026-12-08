package com.example.worksync.data.repository;

import android.content.Context;
import androidx.annotation.NonNull;
import com.example.worksync.data.model.Intern;
import com.example.worksync.data.model.InternStatus;
import com.example.worksync.data.model.User;
import com.example.worksync.data.model.UserRole;
import com.example.worksync.utils.Constants;
import com.example.worksync.utils.PreferenceManager;
import com.google.firebase.auth.AuthCredential;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseAuthException;
import com.google.firebase.auth.FirebaseAuthUserCollisionException;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.auth.GoogleAuthProvider;
import com.google.firebase.auth.UserInfo;
import com.google.firebase.auth.UserProfileChangeRequest;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FieldValue;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.QuerySnapshot;
import com.google.firebase.firestore.SetOptions;
import java.util.HashMap;
import java.util.Map;

/**
 * Authentication repository managing Google Sign-In, Firebase Auth,
 * role verification, and administrative provisioning checks.
 */
public class AuthRepository {

    public interface AuthCallback {
        void onSuccess(User user);
        void onError(String errorMessage);
    }

    public interface ResetCallback {
        void onSuccess(String message);
        void onError(String errorMessage);
    }

    private final FirebaseAuth firebaseAuth;
    private final FirebaseFirestore firestore;
    private final PreferenceManager preferenceManager;

    public AuthRepository(@NonNull Context context) {
        this.firebaseAuth = FirebaseAuth.getInstance();
        this.firestore = FirebaseFirestore.getInstance();
        this.preferenceManager = new PreferenceManager(context);
    }

    // Constructor for testing / dependency injection
    public AuthRepository(FirebaseAuth auth, FirebaseFirestore firestore, PreferenceManager prefs) {
        this.firebaseAuth = auth;
        this.firestore = firestore;
        this.preferenceManager = prefs;
    }

    public boolean isUserLoggedIn() {
        return firebaseAuth.getCurrentUser() != null && preferenceManager.isLoggedIn();
    }

    public UserRole getCachedUserRole() {
        return preferenceManager.getUserRole();
    }

    public void signInWithEmailAndPassword(String username,
                                           @NonNull String email,
                                           @NonNull String password,
                                           @NonNull AuthCallback callback) {
        final String cleanName = username != null ? username.trim() : "";
        final String cleanEmail = email.trim().toLowerCase();

        if (cleanEmail.isEmpty()) {
            callback.onError("Please enter your email address.");
            return;
        }
        if (password == null || password.length() < 6) {
            callback.onError("Password must be at least 6 characters.");
            return;
        }

        firebaseAuth.signInWithEmailAndPassword(cleanEmail, password)
                .addOnSuccessListener(authResult -> {
                    FirebaseUser firebaseUser = authResult.getUser();
                    if (firebaseUser == null) {
                        callback.onError("Authentication failed: User profile not found.");
                        return;
                    }
                    updateFirebaseDisplayNameIfNeeded(firebaseUser, cleanName);
                    verifyAndProvisionUser(firebaseUser, cleanName, false, callback);
                })
                .addOnFailureListener(signInError -> {
                    String errorCode = (signInError instanceof FirebaseAuthException)
                            ? ((FirebaseAuthException) signInError).getErrorCode()
                            : "";
                    String rawMsg = signInError.getMessage() != null ? signInError.getMessage() : "";

                    if ("ERROR_OPERATION_NOT_ALLOWED".equals(errorCode) || rawMsg.contains("OPERATION_NOT_ALLOWED")) {
                        callback.onError("Email & Password login is not enabled in Firebase Console yet.\n\nPlease open Firebase Console -> Authentication -> Sign-in method -> Enable 'Email/Password'.");
                        return;
                    }

                    if ("ERROR_WRONG_PASSWORD".equals(errorCode)) {
                        callback.onError("Incorrect password for " + cleanEmail + ". Please try again or tap 'Forgot Password?'.");
                        return;
                    }

                    // Newer Firebase SDKs return ERROR_INVALID_CREDENTIAL for both missing accounts and wrong passwords.
                    // Try creating the account for first-time activation; Firebase rejects existing emails with EMAIL_ALREADY_IN_USE.
                    if ("ERROR_USER_NOT_FOUND".equals(errorCode)
                            || "ERROR_INVALID_CREDENTIAL".equals(errorCode)
                            || rawMsg.contains("INVALID_LOGIN_CREDENTIALS")) {
                        firebaseAuth.createUserWithEmailAndPassword(cleanEmail, password)
                                .addOnSuccessListener(createResult -> {
                                    FirebaseUser createdUser = createResult.getUser();
                                    if (createdUser == null) {
                                        callback.onError("Account setup failed. Please try again.");
                                        return;
                                    }
                                    updateFirebaseDisplayNameIfNeeded(createdUser, cleanName);
                                    verifyAndProvisionUser(createdUser, cleanName, true, callback);
                                })
                                .addOnFailureListener(createError -> {
                                    String createCode = (createError instanceof FirebaseAuthException)
                                            ? ((FirebaseAuthException) createError).getErrorCode()
                                            : "";
                                    if (createError instanceof FirebaseAuthUserCollisionException
                                            || "ERROR_EMAIL_ALREADY_IN_USE".equals(createCode)) {
                                        callback.onError("Incorrect password for " + cleanEmail + ". Please verify your password or tap 'Forgot Password?'.");
                                    } else if ("ERROR_OPERATION_NOT_ALLOWED".equals(createCode)) {
                                        callback.onError("Email & Password login is not enabled in Firebase Console yet.\n\nPlease open Firebase Console -> Authentication -> Sign-in method -> Enable 'Email/Password'.");
                                    } else {
                                        callback.onError(createError.getMessage() != null
                                                ? createError.getMessage()
                                                : "Authentication failed.");
                                    }
                                });
                        return;
                    }

                    callback.onError(!rawMsg.isEmpty() ? rawMsg : "Email & Password authentication failed.");
                });
    }

    public void sendPasswordReset(@NonNull String email, @NonNull ResetCallback callback) {
        String cleanEmail = email != null ? email.trim().toLowerCase() : "";
        if (cleanEmail.isEmpty()) {
            callback.onError("Enter your email address first to receive a password reset link.");
            return;
        }
        firebaseAuth.sendPasswordResetEmail(cleanEmail)
                .addOnSuccessListener(unused ->
                        callback.onSuccess("Password reset link sent to " + cleanEmail + ". Check your inbox or spam folder."))
                .addOnFailureListener(e ->
                        callback.onError(e.getMessage() != null ? e.getMessage() : "Unable to send password reset email."));
    }

    private void updateFirebaseDisplayNameIfNeeded(@NonNull FirebaseUser firebaseUser, String preferredDisplayName) {
        if (preferredDisplayName == null || preferredDisplayName.trim().isEmpty()) return;
        try {
            UserProfileChangeRequest profileUpdates = new UserProfileChangeRequest.Builder()
                    .setDisplayName(preferredDisplayName.trim())
                    .build();
            firebaseUser.updateProfile(profileUpdates);
        } catch (Exception ignored) {}
    }

    public void signInWithGoogleIdToken(@NonNull String idToken, @NonNull AuthCallback callback) {
        signInWithGoogleIdToken(idToken, null, callback);
    }

    public void signInWithGoogleIdToken(@NonNull String idToken, String preferredDisplayName, @NonNull AuthCallback callback) {
        AuthCredential credential = GoogleAuthProvider.getCredential(idToken, null);
        firebaseAuth.signInWithCredential(credential)
                .addOnSuccessListener(authResult -> {
                    FirebaseUser firebaseUser = authResult.getUser();
                    if (firebaseUser == null) {
                        callback.onError("Authentication failed: User profile not found.");
                        return;
                    }
                    verifyAndProvisionUser(firebaseUser, preferredDisplayName, false, callback);
                })
                .addOnFailureListener(e -> callback.onError(e.getMessage() != null ? e.getMessage() : "Google Sign-In failed."));
    }

    /**
     * Checks whether the given email belongs to an authorized Android Administrator account.
     * Note: {@link Constants#SECONDARY_ADMIN_EMAIL} is Admin on the Web Portal & Firestore rules,
     * and signs in as an enrolled Student on the Android mobile app.
     */
    public static boolean isAuthorizedAdminEmail(String email) {
        if (email == null) return false;
        String normalized = email.trim().toLowerCase();
        return Constants.PRIMARY_ADMIN_EMAIL.equalsIgnoreCase(normalized);
    }

    /**
     * Checks whether the given email belongs to the Web-only Admin account that operates as a Student on Android.
     */
    public static boolean isWebPortalAdminEmail(String email) {
        if (email == null) return false;
        String normalized = email.trim().toLowerCase();
        return Constants.SECONDARY_ADMIN_EMAIL.equalsIgnoreCase(normalized);
    }

    public void verifyAndProvisionUser(@NonNull FirebaseUser firebaseUser, @NonNull AuthCallback callback) {
        verifyAndProvisionUser(firebaseUser, null, false, callback);
    }

    public void verifyAndProvisionUser(@NonNull FirebaseUser firebaseUser,
                                       String preferredDisplayName,
                                       boolean deleteAuthIfDenied,
                                       @NonNull AuthCallback callback) {
        String uid = firebaseUser.getUid();
        String email = firebaseUser.getEmail();

        if (email == null || email.trim().isEmpty()) {
            rejectUnauthorized(firebaseUser, deleteAuthIfDenied,
                    "Access Denied: Account has no associated email address.", callback);
            return;
        }

        final String normalizedEmail = email.trim().toLowerCase();
        final String cleanPreferredName = (preferredDisplayName != null && !preferredDisplayName.trim().isEmpty())
                ? preferredDisplayName.trim() : null;

        // On Android, coo@samiti.org is authorized for ADMIN privileges; 08shravanipatil@gmail.com signs in as a Student.
        if (isAuthorizedAdminEmail(normalizedEmail)) {
            provisionOrRefreshAdminUser(firebaseUser, normalizedEmail, cleanPreferredName, callback);
            return;
        }

        final boolean isDualWebAdminStudent = isWebPortalAdminEmail(normalizedEmail);

        firestore.collection(Constants.COLLECTION_USERS).document(uid).get()
                .addOnSuccessListener(documentSnapshot -> {
                    if (documentSnapshot.exists()) {
                        User user = documentSnapshot.toObject(User.class);
                        if (user != null) {
                            user.setUid(uid);
                            // Hard block: never honor stale ADMIN / SUPER_ADMIN records for unauthorized emails,
                            // except the Web-Admin account that operates as a Student on the mobile app.
                            if (user.isAdmin() && !isDualWebAdminStudent) {
                                rejectUnauthorized(firebaseUser, deleteAuthIfDenied,
                                        "Access Denied: Mobile Administrator access is strictly restricted to " +
                                        Constants.PRIMARY_ADMIN_EMAIL +
                                        ". Admin privileges for '" + normalizedEmail + "' have been revoked.",
                                        callback);
                                return;
                            }
                            if (isDualWebAdminStudent) {
                                // Enforce Student session role inside the Android app while preserving Web Admin access.
                                user.setRole(UserRole.INTERN.name());
                            }
                            if (user.getEmail() == null || user.getEmail().isEmpty()) {
                                user.setEmail(normalizedEmail);
                            }
                            if (cleanPreferredName != null) {
                                user.setDisplayName(cleanPreferredName);
                            } else if (user.getDisplayName() == null || user.getDisplayName().isEmpty()) {
                                user.setDisplayName(firebaseUser.getDisplayName());
                            }
                            if ("REVOKED".equalsIgnoreCase(user.getRole())) {
                                rejectUnauthorized(firebaseUser, deleteAuthIfDenied,
                                        "Access Denied: Your student access was removed by Administrator.",
                                        callback);
                                return;
                            }
                            if (!user.isActive()) {
                                rejectUnauthorized(firebaseUser, deleteAuthIfDenied,
                                        "Account Deactivated: Your access has been suspended. Please contact HR or Administrator.",
                                        callback);
                                return;
                            }
                            if (user.getInternId() == null || user.getInternId().trim().isEmpty()) {
                                checkInternEnrollmentAndProvision(firebaseUser, cleanPreferredName, deleteAuthIfDenied, callback);
                                return;
                            }
                            final String linkedInternId = user.getInternId().trim();
                            firestore.collection(Constants.COLLECTION_INTERNS).document(linkedInternId).get()
                                    .addOnSuccessListener(internSnap -> {
                                        if (!internSnap.exists()) {
                                            rejectUnauthorized(firebaseUser, deleteAuthIfDenied,
                                                    "Access Denied: Your intern profile has been removed from Team Intern.",
                                                    callback);
                                            return;
                                        }
                                        String internStatus = internSnap.getString("status");
                                        if (internStatus != null && !InternStatus.ACTIVE.name().equalsIgnoreCase(internStatus)) {
                                            rejectUnauthorized(firebaseUser, deleteAuthIfDenied,
                                                    "Access Denied: Your intern account status is " + internStatus + ". Please contact Administrator.",
                                                    callback);
                                            return;
                                        }
                                        Map<String, Object> updates = new HashMap<>();
                                        updates.put("lastLoginAt", FieldValue.serverTimestamp());
                                        if (cleanPreferredName != null) {
                                            updates.put("displayName", cleanPreferredName);
                                        }
                                        firestore.collection(Constants.COLLECTION_USERS).document(uid).update(updates);

                                        if (isDualWebAdminStudent) {
                                            user.setRole(UserRole.INTERN.name());
                                        }
                                        preferenceManager.saveUserSession(user);
                                        callback.onSuccess(user);
                                    })
                                    .addOnFailureListener(e -> rejectUnauthorized(firebaseUser, deleteAuthIfDenied,
                                            "Access Denied: Unable to verify active team enrollment (" + e.getMessage() + ").",
                                            callback));
                            return;
                        }
                    }

                    // User does not exist in users collection. Check interns collection for enrollment.
                    checkInternEnrollmentAndProvision(firebaseUser, cleanPreferredName, deleteAuthIfDenied, callback);
                })
                .addOnFailureListener(e -> {
                    rejectUnauthorized(firebaseUser, deleteAuthIfDenied,
                            "Failed to verify user profile: " + e.getMessage(), callback);
                });
    }

    private void rejectUnauthorized(@NonNull FirebaseUser firebaseUser,
                                    boolean deleteAuthIfDenied,
                                    @NonNull String errorMessage,
                                    @NonNull AuthCallback callback) {
        if (deleteAuthIfDenied && !isWebPortalAdminEmail(firebaseUser.getEmail())) {
            try {
                firebaseUser.delete()
                        .addOnCompleteListener(task -> {
                            signOut();
                            callback.onError(errorMessage);
                        });
                return;
            } catch (Exception ignored) {}
        }
        signOut();
        callback.onError(errorMessage);
    }

    private void provisionOrRefreshAdminUser(@NonNull FirebaseUser firebaseUser,
                                             @NonNull String normalizedEmail,
                                             String preferredDisplayName,
                                             @NonNull AuthCallback callback) {
        String uid = firebaseUser.getUid();
        String displayName = (preferredDisplayName != null && !preferredDisplayName.isEmpty())
                ? preferredDisplayName
                : firebaseUser.getDisplayName();
        if (displayName == null || displayName.trim().isEmpty()) {
            displayName = "COO Administrator";
        }
        final String finalDisplayName = displayName;
        String photoUrl = firebaseUser.getPhotoUrl() != null ? firebaseUser.getPhotoUrl().toString() : "";

        Map<String, Object> adminData = new HashMap<>();
        adminData.put("uid", uid);
        adminData.put("email", normalizedEmail);
        adminData.put("displayName", finalDisplayName);
        adminData.put("photoUrl", photoUrl);
        adminData.put("role", UserRole.ADMIN.name());
        adminData.put("isActive", true);
        adminData.put("updatedAt", FieldValue.serverTimestamp());
        adminData.put("lastLoginAt", FieldValue.serverTimestamp());

        firestore.collection(Constants.COLLECTION_USERS).document(uid)
                .set(adminData, SetOptions.merge())
                .addOnSuccessListener(aVoid -> {
                    User adminUser = new User(uid, normalizedEmail, finalDisplayName, UserRole.ADMIN.name());
                    adminUser.setPhotoUrl(photoUrl);
                    adminUser.setActive(true);
                    preferenceManager.saveUserSession(adminUser);
                    callback.onSuccess(adminUser);
                })
                .addOnFailureListener(e -> {
                    // Fallback check in case /users/{uid} already exists as ADMIN
                    firestore.collection(Constants.COLLECTION_USERS).document(uid).get()
                            .addOnSuccessListener(snap -> {
                                if (snap.exists()) {
                                    User existing = snap.toObject(User.class);
                                    if (existing != null && existing.isAdmin() && existing.isActive()) {
                                        existing.setUid(uid);
                                        preferenceManager.saveUserSession(existing);
                                        callback.onSuccess(existing);
                                        return;
                                    }
                                }
                                signOut();
                                callback.onError("Admin profile provisioning failed: " + e.getMessage());
                            })
                            .addOnFailureListener(err -> {
                                signOut();
                                callback.onError("Failed to verify admin account: " + err.getMessage());
                            });
                });
    }

    private boolean isGoogleProvider(@NonNull FirebaseUser firebaseUser) {
        for (UserInfo info : firebaseUser.getProviderData()) {
            if ("google.com".equals(info.getProviderId())) {
                return true;
            }
        }
        return false;
    }

    private void checkInternEnrollmentAndProvision(@NonNull FirebaseUser firebaseUser,
                                                   String preferredDisplayName,
                                                   boolean deleteAuthIfDenied,
                                                   @NonNull AuthCallback callback) {
        if (!isGoogleProvider(firebaseUser)) {
            linkInternDirectly(firebaseUser, preferredDisplayName, deleteAuthIfDenied, callback);
            return;
        }
        try {
            com.google.firebase.functions.FirebaseFunctions functions =
                    com.google.firebase.functions.FirebaseFunctions.getInstance();

            functions.getHttpsCallable("linkInternAccount")
                    .call(new HashMap<>())
                    .addOnSuccessListener(result -> fetchLinkedUserProfile(firebaseUser, callback))
                    .addOnFailureListener(e -> {
                        // Cloud Function is not deployed (Spark free plan) or unavailable.
                        // Seamlessly fall back to client-side linking directly through secure Firestore rules.
                        linkInternDirectly(firebaseUser, preferredDisplayName, deleteAuthIfDenied, callback);
                    });
        } catch (Exception ex) {
            linkInternDirectly(firebaseUser, preferredDisplayName, deleteAuthIfDenied, callback);
        }
    }

    private void fetchLinkedUserProfile(@NonNull FirebaseUser firebaseUser, @NonNull AuthCallback callback) {
        firestore.collection(Constants.COLLECTION_USERS).document(firebaseUser.getUid()).get()
                .addOnSuccessListener(documentSnapshot -> {
                    User user = documentSnapshot.toObject(User.class);
                    if (user != null) {
                        user.setUid(firebaseUser.getUid());
                        if (isWebPortalAdminEmail(firebaseUser.getEmail())) {
                            user.setRole(UserRole.INTERN.name());
                        }
                        preferenceManager.saveUserSession(user);
                        callback.onSuccess(user);
                    } else {
                        User u = new User(firebaseUser.getUid(), firebaseUser.getEmail(),
                                firebaseUser.getDisplayName(), UserRole.INTERN.name());
                        preferenceManager.saveUserSession(u);
                        callback.onSuccess(u);
                    }
                })
                .addOnFailureListener(e -> {
                    User u = new User(firebaseUser.getUid(), firebaseUser.getEmail(),
                            firebaseUser.getDisplayName(), UserRole.INTERN.name());
                    preferenceManager.saveUserSession(u);
                    callback.onSuccess(u);
                });
    }

    private void linkInternDirectly(@NonNull FirebaseUser firebaseUser,
                                    String preferredDisplayName,
                                    boolean deleteAuthIfDenied,
                                    @NonNull AuthCallback callback) {
        String rawEmail = firebaseUser.getEmail();
        if (rawEmail == null || rawEmail.trim().isEmpty()) {
            rejectUnauthorized(firebaseUser, deleteAuthIfDenied,
                    "Account must have a valid email address.", callback);
            return;
        }

        final String normalizedEmail = rawEmail.trim().toLowerCase();

        firestore.collection(Constants.COLLECTION_INTERNS)
                .whereEqualTo("email", normalizedEmail)
                .limit(2)
                .get()
                .addOnSuccessListener(querySnapshot -> {
                    if (querySnapshot != null && !querySnapshot.isEmpty()) {
                        processInternEnrollmentRecord(querySnapshot, firebaseUser, normalizedEmail, preferredDisplayName, deleteAuthIfDenied, callback);
                        return;
                    }
                    // Check optional alternate (+1) email address
                    firestore.collection(Constants.COLLECTION_INTERNS)
                            .whereEqualTo("secondaryEmail", normalizedEmail)
                            .limit(2)
                            .get()
                            .addOnSuccessListener(secSnapshot -> {
                                if (secSnapshot != null && !secSnapshot.isEmpty()) {
                                    processInternEnrollmentRecord(secSnapshot, firebaseUser, normalizedEmail, preferredDisplayName, deleteAuthIfDenied, callback);
                                    return;
                                }
                                // In case email was saved with original casing in Firestore
                                if (!rawEmail.equals(normalizedEmail)) {
                                    firestore.collection(Constants.COLLECTION_INTERNS)
                                            .whereEqualTo("email", rawEmail)
                                            .limit(2)
                                            .get()
                                            .addOnSuccessListener(rawSnapshot -> {
                                                if (rawSnapshot != null && !rawSnapshot.isEmpty()) {
                                                    processInternEnrollmentRecord(rawSnapshot, firebaseUser, normalizedEmail, preferredDisplayName, deleteAuthIfDenied, callback);
                                                } else {
                                                    firestore.collection(Constants.COLLECTION_INTERNS)
                                                            .whereEqualTo("secondaryEmail", rawEmail)
                                                            .limit(2)
                                                            .get()
                                                            .addOnSuccessListener(rawSecSnapshot -> {
                                                                if (rawSecSnapshot == null || rawSecSnapshot.isEmpty()) {
                                                                    rejectUnauthorized(firebaseUser, deleteAuthIfDenied,
                                                                            "Access Denied: '" + rawEmail + "' is not authorized as an Admin or enrolled student. Please contact Admin.",
                                                                            callback);
                                                                } else {
                                                                    processInternEnrollmentRecord(rawSecSnapshot, firebaseUser, normalizedEmail, preferredDisplayName, deleteAuthIfDenied, callback);
                                                                }
                                                            })
                                                            .addOnFailureListener(e -> rejectUnauthorized(firebaseUser, deleteAuthIfDenied,
                                                                    "Failed to check intern enrollment records: " + e.getMessage(),
                                                                    callback));
                                                }
                                            })
                                            .addOnFailureListener(e -> rejectUnauthorized(firebaseUser, deleteAuthIfDenied,
                                                    "Failed to check intern enrollment records: " + e.getMessage(),
                                                    callback));
                                    return;
                                }

                                rejectUnauthorized(firebaseUser, deleteAuthIfDenied,
                                        "Access Denied: '" + rawEmail + "' is not authorized as an Admin or enrolled student. Please contact Admin.",
                                        callback);
                            })
                            .addOnFailureListener(e -> rejectUnauthorized(firebaseUser, deleteAuthIfDenied,
                                    "Failed to check intern enrollment records: " + e.getMessage(),
                                    callback));
                })
                .addOnFailureListener(e -> {
                    rejectUnauthorized(firebaseUser, deleteAuthIfDenied,
                            "Failed to check intern enrollment records: " + e.getMessage(), callback);
                });
    }

    private void processInternEnrollmentRecord(@NonNull QuerySnapshot querySnapshot,
                                               @NonNull FirebaseUser firebaseUser,
                                               @NonNull String normalizedEmail,
                                               String preferredDisplayName,
                                               boolean deleteAuthIfDenied,
                                               @NonNull AuthCallback callback) {
        if (querySnapshot.size() > 1) {
            rejectUnauthorized(firebaseUser, deleteAuthIfDenied,
                    "Security/Data integrity error: Multiple enrollment records found for email '" + firebaseUser.getEmail() + "'. Please contact HR.",
                    callback);
            return;
        }

        DocumentSnapshot internDoc = querySnapshot.getDocuments().get(0);
        Intern intern = internDoc.toObject(Intern.class);
        String internId = internDoc.getId();
        String uid = firebaseUser.getUid();

        if (intern != null && intern.getStatus() != null && !InternStatus.ACTIVE.name().equalsIgnoreCase(intern.getStatus())) {
            rejectUnauthorized(firebaseUser, deleteAuthIfDenied,
                    "Enrollment record is inactive (" + intern.getStatus() + "). Account linking denied. Please contact HR.",
                    callback);
            return;
        }

        String existingLinkedUid = intern != null ? intern.getUid() : null;
        if (existingLinkedUid == null || existingLinkedUid.isEmpty()) {
            existingLinkedUid = internDoc.getString("authUid");
        }

        if (existingLinkedUid != null && !existingLinkedUid.isEmpty() && !existingLinkedUid.equals(uid)) {
            rejectUnauthorized(firebaseUser, deleteAuthIfDenied,
                    "Security violation: This intern enrollment record is already linked to another account. Please contact Administrator.",
                    callback);
            return;
        }

        // Determine display name
        String displayName = (preferredDisplayName != null && !preferredDisplayName.isEmpty())
                ? preferredDisplayName
                : firebaseUser.getDisplayName();
        if ((displayName == null || displayName.trim().isEmpty()) && intern != null && intern.getFullName() != null) {
            displayName = intern.getFullName();
        }
        if (displayName == null || displayName.trim().isEmpty()) {
            displayName = "Intern";
        }

        String deptId = (intern != null && intern.getDepartmentId() != null) ? intern.getDepartmentId() : "General";

        // Prepare User document (Role strictly forced to INTERN)
        Map<String, Object> userData = new HashMap<>();
        userData.put("uid", uid);
        userData.put("email", normalizedEmail);
        userData.put("displayName", displayName);
        userData.put("photoUrl", firebaseUser.getPhotoUrl() != null ? firebaseUser.getPhotoUrl().toString() : "");
        userData.put("role", UserRole.INTERN.name());
        userData.put("internId", internId);
        userData.put("departmentId", deptId);
        userData.put("isActive", true);
        userData.put("createdAt", FieldValue.serverTimestamp());
        userData.put("updatedAt", FieldValue.serverTimestamp());
        userData.put("lastLoginAt", FieldValue.serverTimestamp());

        // Prepare update for /interns/{internId} (Only allowed fields: uid, authUid, updatedAt)
        Map<String, Object> internUpdate = new HashMap<>();
        internUpdate.put("uid", uid);
        internUpdate.put("authUid", uid);
        internUpdate.put("updatedAt", FieldValue.serverTimestamp());

        final String finalDisplayName = displayName;
        firestore.collection(Constants.COLLECTION_USERS).document(uid)
                .set(userData, SetOptions.merge())
                .addOnSuccessListener(aVoid -> {
                    firestore.collection(Constants.COLLECTION_INTERNS).document(internId)
                            .update(internUpdate)
                            .addOnSuccessListener(unused -> {
                                User user = new User(uid, normalizedEmail, finalDisplayName, UserRole.INTERN.name());
                                user.setInternId(internId);
                                user.setActive(true);
                                preferenceManager.saveUserSession(user);
                                callback.onSuccess(user);
                            })
                            .addOnFailureListener(e -> {
                                User user = new User(uid, normalizedEmail, finalDisplayName, UserRole.INTERN.name());
                                user.setInternId(internId);
                                user.setActive(true);
                                preferenceManager.saveUserSession(user);
                                callback.onSuccess(user);
                            });
                })
                .addOnFailureListener(e -> {
                    signOut();
                    callback.onError("Failed to provision intern profile: " + e.getMessage());
                });
    }

    public void signOut() {
        try {
            firebaseAuth.signOut();
        } catch (Exception ignored) {}
        preferenceManager.clearSession();
    }
}
