package com.example.worksync.data.model;

import com.google.firebase.Timestamp;
import com.google.firebase.firestore.ServerTimestamp;
import java.io.Serializable;

/**
 * User entity stored in Firestore 'users/{uid}' collection.
 */
public class User implements Serializable {

    private String uid;
    private String email;
    private String displayName;
    private String photoUrl;
    private String role; // SUPER_ADMIN, ADMIN, INTERN
    private String internId; // Reference to intern record (e.g. WS-2026-0001)
    private boolean isActive;

    @ServerTimestamp
    private Timestamp createdAt;
    private Timestamp lastLoginAt;

    public User() {
        // Required for Firestore deserialization
        this.isActive = true;
    }

    public User(String uid, String email, String displayName, String role) {
        this.uid = uid;
        this.email = email;
        this.displayName = displayName;
        this.role = role;
        this.isActive = true;
    }

    public String getUid() {
        return uid;
    }

    public void setUid(String uid) {
        this.uid = uid;
    }

    public String getEmail() {
        return email;
    }

    public void setEmail(String email) {
        this.email = email;
    }

    public String getDisplayName() {
        return displayName;
    }

    public void setDisplayName(String displayName) {
        this.displayName = displayName;
    }

    public String getPhotoUrl() {
        return photoUrl;
    }

    public void setPhotoUrl(String photoUrl) {
        this.photoUrl = photoUrl;
    }

    public String getRole() {
        return role;
    }

    public void setRole(String role) {
        this.role = role;
    }

    public UserRole getUserRole() {
        return UserRole.fromString(role);
    }

    public String getInternId() {
        return internId;
    }

    public void setInternId(String internId) {
        this.internId = internId;
    }

    public boolean isActive() {
        return isActive;
    }

    public void setActive(boolean active) {
        isActive = active;
    }

    public Timestamp getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(Timestamp createdAt) {
        this.createdAt = createdAt;
    }

    public Timestamp getLastLoginAt() {
        return lastLoginAt;
    }

    public void setLastLoginAt(Timestamp lastLoginAt) {
        this.lastLoginAt = lastLoginAt;
    }

    public boolean isSuperAdmin() {
        return UserRole.SUPER_ADMIN.name().equalsIgnoreCase(role);
    }

    public boolean isAdmin() {
        return UserRole.ADMIN.name().equalsIgnoreCase(role) || isSuperAdmin();
    }

    public boolean isIntern() {
        return UserRole.INTERN.name().equalsIgnoreCase(role);
    }
}
