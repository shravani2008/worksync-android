package com.example.worksync;

import static org.junit.Assert.*;

import com.example.worksync.domain.calculator.EnrollmentIdGenerator;
import org.junit.Test;

public class EnrollmentIdGeneratorTest {

    @Test
    public void testEnrollmentIdFormatting() {
        assertEquals("DTE01", EnrollmentIdGenerator.formatEnrollmentId(1, 2026));
        assertEquals("DTE09", EnrollmentIdGenerator.formatEnrollmentId(9, 2026));
        assertEquals("DTE42", EnrollmentIdGenerator.formatEnrollmentId(42, 2026));
        assertEquals("DTE100", EnrollmentIdGenerator.formatEnrollmentId(100, 2026));
        assertEquals("DTE1500", EnrollmentIdGenerator.formatEnrollmentId(1500, 2026));
        assertEquals("DTE01", EnrollmentIdGenerator.formatEnrollmentId(0));
    }

    @Test
    public void testEnrollmentIdValidation() {
        assertTrue(EnrollmentIdGenerator.isValidEnrollmentId("DTE01"));
        assertTrue(EnrollmentIdGenerator.isValidEnrollmentId("DTE99"));
        assertTrue(EnrollmentIdGenerator.isValidEnrollmentId("DTE100"));

        assertFalse(EnrollmentIdGenerator.isValidEnrollmentId("DTE1"));
        assertFalse(EnrollmentIdGenerator.isValidEnrollmentId("WS-2026-0001"));
        assertFalse(EnrollmentIdGenerator.isValidEnrollmentId("INTERN-001"));
        assertFalse(EnrollmentIdGenerator.isValidEnrollmentId(null));
        assertFalse(EnrollmentIdGenerator.isValidEnrollmentId(""));

        assertEquals(1L, EnrollmentIdGenerator.extractDteSequenceNumber("DTE01"));
        assertEquals(15L, EnrollmentIdGenerator.extractDteSequenceNumber("dte15"));
        assertEquals(0L, EnrollmentIdGenerator.extractDteSequenceNumber("WS-2026-0001"));
    }
}
