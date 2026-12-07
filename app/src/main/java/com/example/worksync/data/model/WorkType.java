package com.example.worksync.data.model;

import java.util.Locale;

/**
 * Daily work-type tiers selected by students upon QR attendance check-in
 * (and adjustable by Admin during attendance correction).
 */
public enum WorkType {
    NO_WORK_TODAY(
            "No Work Today — ₹50/hr",
            "No Work Today",
            50.0,
            false,
            false
    ),
    SAMITI_WORK(
            "Samiti Work (Regular) — ₹70/hr",
            "Samiti Work",
            70.0,
            false,
            false
    ),
    OUTSIDE_SAMITI_80(
            "Outside Samiti Project — ₹80/hr",
            "Outside Samiti (₹80/hr)",
            80.0,
            true,
            false
    ),
    OUTSIDE_SAMITI_90(
            "Outside Samiti Project — ₹90/hr",
            "Outside Samiti (₹90/hr)",
            90.0,
            true,
            false
    ),
    OUTSIDE_SAMITI_100(
            "Outside Samiti Project — ₹100/hr",
            "Outside Samiti (₹100/hr)",
            100.0,
            true,
            false
    ),
    OUTSIDE_SAMITI_CUSTOM(
            "Outside Samiti Project — Other (Custom Price ₹/hr)",
            "Outside Samiti Project",
            0.0,
            true,
            true
    );

    private final String displayLabel;
    private final String shortLabel;
    private final double hourlyRate;
    private final boolean externalProject;
    private final boolean customRate;

    WorkType(String displayLabel, String shortLabel, double hourlyRate, boolean externalProject, boolean customRate) {
        this.displayLabel = displayLabel;
        this.shortLabel = shortLabel;
        this.hourlyRate = hourlyRate;
        this.externalProject = externalProject;
        this.customRate = customRate;
    }

    public String getDisplayLabel() {
        return displayLabel;
    }

    public String getShortLabel() {
        return shortLabel;
    }

    public double getHourlyRate() {
        return hourlyRate;
    }

    public boolean isExternalProject() {
        return externalProject;
    }

    public boolean isCustomRate() {
        return customRate;
    }

    public static boolean isAllowedTierRate(double rate) {
        for (WorkType wt : values()) {
            if (!wt.customRate && Math.abs(wt.hourlyRate - rate) < 0.01) {
                return true;
            }
        }
        return false;
    }

    public static WorkType fromKeyOrRate(String key, double rate) {
        if (key != null && !key.trim().isEmpty()) {
            for (WorkType wt : values()) {
                if (wt.name().equalsIgnoreCase(key.trim())) {
                    return wt;
                }
            }
        }
        for (WorkType wt : values()) {
            if (!wt.customRate && Math.abs(wt.hourlyRate - rate) < 0.01) {
                return wt;
            }
        }
        if (rate > 0) {
            return OUTSIDE_SAMITI_CUSTOM;
        }
        return SAMITI_WORK;
    }

    public static String formatSummary(String workTypeKey, String workTypeLabel, double rate, String projectName) {
        WorkType wt = fromKeyOrRate(workTypeKey, rate);
        String label = (workTypeLabel != null && !workTypeLabel.trim().isEmpty())
                ? workTypeLabel.trim()
                : wt.getShortLabel();
        double effectiveRate = rate > 0 ? rate : (wt.getHourlyRate() > 0 ? wt.getHourlyRate() : 70.0);
        String base = label.contains("₹")
                ? label
                : String.format(Locale.ENGLISH, "%s (₹%.0f/hr)", label, effectiveRate);
        if (projectName != null && !projectName.trim().isEmpty()) {
            return base + " • " + projectName.trim();
        }
        return base;
    }
}
