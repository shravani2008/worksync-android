package com.example.worksync.utils;

import com.google.firebase.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.Period;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

/**
 * Enterprise date and time utility using modern java.time APIs.
 */
public final class DateTimeUtils {

    public static final ZoneId DEFAULT_ZONE = ZoneId.of("Asia/Kolkata");
    private static final DateTimeFormatter DATE_FORMATTER = DateTimeFormatter.ofPattern("dd MMM yyyy", Locale.ENGLISH);
    private static final DateTimeFormatter TIME_FORMATTER = DateTimeFormatter.ofPattern("hh:mm a", Locale.ENGLISH);
    private static final DateTimeFormatter DATE_TIME_FORMATTER = DateTimeFormatter.ofPattern("dd MMM yyyy, hh:mm a", Locale.ENGLISH);
    private static final DateTimeFormatter ISO_DATE_FORMATTER = DateTimeFormatter.ofPattern("yyyy-MM-dd", Locale.ENGLISH);

    private DateTimeUtils() {}

    public static String getTodayDateString() {
        return LocalDate.now(DEFAULT_ZONE).format(ISO_DATE_FORMATTER);
    }

    public static String formatDateString(Timestamp timestamp) {
        if (timestamp == null) return "N/A";
        LocalDate date = toLocalDate(timestamp);
        return date.format(ISO_DATE_FORMATTER);
    }

    public static String formatDate(Timestamp timestamp) {
        if (timestamp == null) return "N/A";
        LocalDate date = toLocalDate(timestamp);
        return date.format(DATE_FORMATTER);
    }

    public static String formatTime(Timestamp timestamp) {
        if (timestamp == null) return "--:--";
        LocalDateTime dateTime = toLocalDateTime(timestamp);
        return dateTime.format(TIME_FORMATTER);
    }

    public static String formatDateTime(Timestamp timestamp) {
        if (timestamp == null) return "N/A";
        LocalDateTime dateTime = toLocalDateTime(timestamp);
        return dateTime.format(DATE_TIME_FORMATTER);
    }

    public static long calculateMinutesBetween(Timestamp start, Timestamp end) {
        if (start == null || end == null) return 0;
        Instant startInstant = Instant.ofEpochSecond(start.getSeconds(), start.getNanoseconds());
        Instant endInstant = Instant.ofEpochSecond(end.getSeconds(), end.getNanoseconds());
        long minutes = Duration.between(startInstant, endInstant).toMinutes();
        return Math.max(0, minutes);
    }

    public static String formatDuration(long minutes) {
        if (minutes <= 0) return "0 min";
        long hours = minutes / 60;
        long remainingMinutes = minutes % 60;
        if (hours == 0) {
            return remainingMinutes + " min";
        } else if (remainingMinutes == 0) {
            return hours + "h";
        } else {
            return hours + "h " + remainingMinutes + "m";
        }
    }

    public static int calculateMonthsBetween(Timestamp start, Timestamp end) {
        if (start == null || end == null) return 0;
        LocalDate startDate = toLocalDate(start);
        LocalDate endDate = toLocalDate(end);
        Period period = Period.between(startDate, endDate);
        return (period.getYears() * 12) + period.getMonths();
    }

    public static boolean isSameDay(Timestamp t1, Timestamp t2) {
        if (t1 == null || t2 == null) return false;
        LocalDate d1 = toLocalDate(t1);
        LocalDate d2 = toLocalDate(t2);
        return d1.isEqual(d2);
    }

    public static String getMonthName(int month) {
        if (month < 1 || month > 12) return "";
        return java.time.Month.of(month).name();
    }

    public static LocalDate toLocalDate(Timestamp timestamp) {
        Instant instant = Instant.ofEpochSecond(timestamp.getSeconds(), timestamp.getNanoseconds());
        return instant.atZone(DEFAULT_ZONE).toLocalDate();
    }

    public static LocalDateTime toLocalDateTime(Timestamp timestamp) {
        Instant instant = Instant.ofEpochSecond(timestamp.getSeconds(), timestamp.getNanoseconds());
        return instant.atZone(DEFAULT_ZONE).toLocalDateTime();
    }

    public static Timestamp fromLocalDate(LocalDate date) {
        Instant instant = date.atStartOfDay(DEFAULT_ZONE).toInstant();
        return new Timestamp(instant.getEpochSecond(), instant.getNano());
    }

    public static final class IstClockDisplay {
        public final String dateLabel;
        public final String shortDateLabel;
        public final String timeLabel;

        public IstClockDisplay(String dateLabel, String shortDateLabel, String timeLabel) {
            this.dateLabel = dateLabel;
            this.shortDateLabel = shortDateLabel;
            this.timeLabel = timeLabel;
        }
    }

    /**
     * Formats an instant into Indian Standard Time (Asia/Kolkata) strings
     * matching Website formatIstLiveClock.
     */
    public static IstClockDisplay formatIstLiveClock(Instant instant) {
        Instant target = instant != null ? instant : Instant.now();
        java.time.ZonedDateTime ist = target.atZone(DEFAULT_ZONE);
        String dateLabel = ist.format(DateTimeFormatter.ofPattern("EEEE, dd MMMM yyyy", Locale.ENGLISH));
        String shortDateLabel = ist.format(DateTimeFormatter.ofPattern("dd MMM yyyy", Locale.ENGLISH));
        String timeLabel = ist.format(DateTimeFormatter.ofPattern("hh:mm:ss a", Locale.ENGLISH)).toUpperCase(Locale.ENGLISH) + " IST";
        return new IstClockDisplay(dateLabel, shortDateLabel, timeLabel);
    }
}
