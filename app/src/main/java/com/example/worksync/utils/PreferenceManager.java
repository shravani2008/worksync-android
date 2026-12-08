package com.example.worksync.utils;

import android.content.Context;
import android.content.SharedPreferences;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import com.example.worksync.data.model.User;
import com.example.worksync.data.model.UserRole;

/**
 * Session and Preferences manager for caching authenticated user and role details.
 */
public class PreferenceManager {

    private static final String PREF_NAME = "worksync_prefs";
    private static final String KEY_UID = "user_uid";
    private static final String KEY_EMAIL = "user_email";
    private static final String KEY_DISPLAY_NAME = "user_display_name";
    private static final String KEY_ROLE = "user_role";
    private static final String KEY_INTERN_ID = "user_intern_id";
    private static final String KEY_IS_LOGGED_IN = "is_logged_in";
    private static final String KEY_THEME_DARK = "ui_theme_dark";

    private final SharedPreferences prefs;

    public PreferenceManager(@NonNull Context context) {
        this.prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE);
    }

    public void saveUserSession(@NonNull User user) {
        prefs.edit()
                .putString(KEY_UID, user.getUid())
                .putString(KEY_EMAIL, user.getEmail())
                .putString(KEY_DISPLAY_NAME, user.getDisplayName())
                .putString(KEY_ROLE, user.getRole())
                .putString(KEY_INTERN_ID, user.getInternId())
                .putBoolean(KEY_IS_LOGGED_IN, true)
                .apply();
    }

    public boolean isLoggedIn() {
        return prefs.getBoolean(KEY_IS_LOGGED_IN, false);
    }

    @Nullable
    public String getUid() {
        return prefs.getString(KEY_UID, null);
    }

    @Nullable
    public String getEmail() {
        return prefs.getString(KEY_EMAIL, null);
    }

    @Nullable
    public String getDisplayName() {
        return prefs.getString(KEY_DISPLAY_NAME, "User");
    }

    @NonNull
    public UserRole getUserRole() {
        String roleStr = prefs.getString(KEY_ROLE, UserRole.INTERN.name());
        return UserRole.fromString(roleStr);
    }

    @Nullable
    public String getInternId() {
        return prefs.getString(KEY_INTERN_ID, null);
    }

    public boolean isDarkMode() {
        return prefs.getBoolean(KEY_THEME_DARK, false);
    }

    public void setDarkMode(boolean darkMode) {
        prefs.edit().putBoolean(KEY_THEME_DARK, darkMode).apply();
    }

    public void clearSession() {
        boolean darkMode = isDarkMode();
        prefs.edit().clear().putBoolean(KEY_THEME_DARK, darkMode).apply();
    }
}
