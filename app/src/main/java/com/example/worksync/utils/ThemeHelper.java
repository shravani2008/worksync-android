package com.example.worksync.utils;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatDelegate;

/**
 * Shared Light/Dark theme controller matching Website themeUtils.js.
 */
public final class ThemeHelper {

    private ThemeHelper() {}

    public static boolean toggleDarkMode(@NonNull PreferenceManager preferenceManager) {
        boolean nextDark = !preferenceManager.isDarkMode();
        preferenceManager.setDarkMode(nextDark);
        AppCompatDelegate.setDefaultNightMode(
                nextDark ? AppCompatDelegate.MODE_NIGHT_YES : AppCompatDelegate.MODE_NIGHT_NO);
        return nextDark;
    }

    @NonNull
    public static String getToggleButtonLabel(@NonNull PreferenceManager preferenceManager) {
        return preferenceManager.isDarkMode() ? "Light" : "Dark";
    }
}
