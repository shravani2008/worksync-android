package com.example.worksync.domain.calculator;

import java.time.LocalDate;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Pure domain logic for generating and validating unique WorkSync enrollment identifiers.
 * Format: DTEXX (e.g. DTE01, DTE02, ..., DTE99, DTE100)
 */
public final class EnrollmentIdGenerator {

    private static final String PREFIX = "DTE";
    private static final Pattern ENROLLMENT_ID_PATTERN = Pattern.compile("^DTE\\d{2,}$");
    private static final Pattern EXTRACT_SEQ_PATTERN = Pattern.compile("^DTE(\\d+)$", Pattern.CASE_INSENSITIVE);

    private EnrollmentIdGenerator() {}

    /**
     * Formats sequence number into a unique enrollment string.
     * @param sequence positive sequence integer (e.g. 1)
     * @param year 4-digit year (kept for signature compatibility)
     * @return formatted ID (e.g. "DTE01")
     */
    public static String formatEnrollmentId(long sequence, int year) {
        if (sequence < 1) {
            sequence = 1;
        }
        return String.format(Locale.US, "%s%02d", PREFIX, sequence);
    }

    /**
     * Overload using current system year.
     */
    public static String formatEnrollmentId(long sequence) {
        int currentYear = LocalDate.now().getYear();
        return formatEnrollmentId(sequence, currentYear);
    }

    /**
     * Validates whether a string adheres to the standard enrollment ID pattern.
     */
    public static boolean isValidEnrollmentId(String id) {
        if (id == null) return false;
        return ENROLLMENT_ID_PATTERN.matcher(id.trim()).matches();
    }

    /**
     * Extracts numeric sequence from a DTE enrollment ID (e.g. "DTE01" -> 1), or 0 if not matching.
     */
    public static long extractDteSequenceNumber(String id) {
        if (id == null) return 0L;
        java.util.regex.Matcher m = EXTRACT_SEQ_PATTERN.matcher(id.trim());
        if (!m.matches()) return 0L;
        try {
            return Long.parseLong(m.group(1));
        } catch (NumberFormatException e) {
            return 0L;
        }
    }
}
