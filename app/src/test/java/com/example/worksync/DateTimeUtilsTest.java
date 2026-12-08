package com.example.worksync;

import static org.junit.Assert.*;

import com.example.worksync.utils.DateTimeUtils;
import com.google.firebase.Timestamp;
import org.junit.Test;

public class DateTimeUtilsTest {

    @Test
    public void testDurationFormatting() {
        assertEquals("0 min", DateTimeUtils.formatDuration(0));
        assertEquals("45 min", DateTimeUtils.formatDuration(45));
        assertEquals("2h", DateTimeUtils.formatDuration(120));
        assertEquals("3h 15m", DateTimeUtils.formatDuration(195));
    }

    @Test
    public void testMinutesCalculation() {
        long baseSec = 1700000000L;
        Timestamp start = new Timestamp(baseSec, 0);
        Timestamp end = new Timestamp(baseSec + (90 * 60), 0); // 90 minutes later

        long diff = DateTimeUtils.calculateMinutesBetween(start, end);
        assertEquals(90, diff);

        // Negative duration should return 0
        long negDiff = DateTimeUtils.calculateMinutesBetween(end, start);
        assertEquals(0, negDiff);
    }

    @Test
    public void testMonthName() {
        assertEquals("JANUARY", DateTimeUtils.getMonthName(1));
        assertEquals("DECEMBER", DateTimeUtils.getMonthName(12));
        assertEquals("", DateTimeUtils.getMonthName(13));
    }

    @Test
    public void testSameDayCheck() {
        Timestamp morning = new Timestamp(1700000000L, 0);
        Timestamp afternoon = new Timestamp(1700000000L + 3600 * 4, 0);
        Timestamp nextDay = new Timestamp(1700000000L + 86400 * 2, 0);

        assertTrue(DateTimeUtils.isSameDay(morning, afternoon));
        assertFalse(DateTimeUtils.isSameDay(morning, nextDay));
    }

    @Test
    public void testDefaultEnterpriseTimezoneIsAsiaKolkata() {
        assertEquals("Asia/Kolkata", DateTimeUtils.DEFAULT_ZONE.getId());
    }

    @Test
    public void testKolkataMidnightBoundaryFormatting() {
        // Epoch second 1700000000 = 2023-11-14T22:13:20Z UTC
        // In Asia/Kolkata (UTC+05:30): 2023-11-15T03:43:20 IST (+1 day!)
        Timestamp utcTime = new Timestamp(1700000000L, 0);
        String formattedDate = DateTimeUtils.formatDateString(utcTime);
        assertEquals("2023-11-15", formattedDate);
    }

    @Test
    public void testIstLiveClockFormatting() {
        java.time.Instant utcInstant = java.time.Instant.parse("2026-12-07T11:00:25Z");
        DateTimeUtils.IstClockDisplay clock = DateTimeUtils.formatIstLiveClock(utcInstant);
        assertEquals("Monday, 07 December 2026", clock.dateLabel);
        assertEquals("07 Dec 2026", clock.shortDateLabel);
        assertEquals("04:30:25 PM IST", clock.timeLabel);

        java.time.Instant istMidnight = java.time.Instant.parse("2026-12-07T18:30:05Z");
        DateTimeUtils.IstClockDisplay midnightClock = DateTimeUtils.formatIstLiveClock(istMidnight);
        assertEquals("Tuesday, 08 December 2026", midnightClock.dateLabel);
        assertEquals("12:00:05 AM IST", midnightClock.timeLabel);
    }
}

