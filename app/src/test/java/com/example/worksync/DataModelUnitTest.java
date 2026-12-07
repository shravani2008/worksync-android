package com.example.worksync;

import static org.junit.Assert.*;

import com.example.worksync.data.model.AttendanceRecord;
import com.example.worksync.data.model.AttendanceStatus;
import com.example.worksync.data.model.Intern;
import com.example.worksync.data.model.InternStatus;
import com.example.worksync.data.model.LeaveRequest;
import com.example.worksync.data.model.LeaveStatus;
import com.example.worksync.data.model.LeaveType;
import com.example.worksync.data.model.PayrollRecord;
import com.example.worksync.data.model.PayrollStatus;
import com.example.worksync.data.model.QRSession;
import com.example.worksync.data.model.QRSessionAction;
import com.example.worksync.data.model.User;
import com.example.worksync.data.model.UserRole;
import com.google.firebase.Timestamp;
import org.junit.Test;

public class DataModelUnitTest {

    @Test
    public void testUserRoleEnums() {
        assertEquals(UserRole.SUPER_ADMIN, UserRole.fromString("SUPER_ADMIN"));
        assertEquals(UserRole.ADMIN, UserRole.fromString("admin"));
        assertEquals(UserRole.INTERN, UserRole.fromString("intern"));
        assertEquals(UserRole.INTERN, UserRole.fromString(null));
        assertEquals(UserRole.INTERN, UserRole.fromString("UNKNOWN"));
    }

    @Test
    public void testUserModelRoles() {
        User user = new User("u123", "admin@company.com", "Admin User", "ADMIN");
        assertTrue(user.isAdmin());
        assertFalse(user.isSuperAdmin());
        assertFalse(user.isIntern());

        User superUser = new User("s123", "super@company.com", "Super User", "SUPER_ADMIN");
        assertTrue(superUser.isSuperAdmin());
        assertTrue(superUser.isAdmin());

        User intern = new User("i123", "intern@company.com", "Intern User", "INTERN");
        assertTrue(intern.isIntern());
        assertFalse(intern.isAdmin());
    }

    @Test
    public void testInternModelDefaults() {
        Intern intern = new Intern();
        assertEquals(70.0, intern.getHourlyRate(), 0.001);
        assertEquals(InternStatus.ACTIVE, intern.getInternStatus());
        assertEquals(0, intern.getPaidLeaveBalance());
        assertEquals(1, intern.getEmergencyLeaveBalance());
        intern.setSecondaryEmail("alt@example.com");
        assertEquals("alt@example.com", intern.getSecondaryEmail());
    }

    @Test
    public void testAttendanceRecordHours() {
        AttendanceRecord record = new AttendanceRecord();
        record.setTotalMinutes(150); // 2.5 hours
        assertEquals(2.5, record.getTotalHours(), 0.001);
        assertEquals(AttendanceStatus.NOT_CHECKED_IN, record.getAttendanceStatus());
    }

    @Test
    public void testLeaveRequestStatus() {
        LeaveRequest request = new LeaveRequest();
        assertEquals(LeaveType.UNPAID, request.getType());
        assertEquals(LeaveStatus.PENDING, request.getLeaveStatus());
        assertEquals(LeaveType.UNPAID, LeaveType.fromString("PAID"));
    }

    @Test
    public void testPayrollRecordDefaults() {
        PayrollRecord payroll = new PayrollRecord();
        assertEquals(PayrollStatus.DRAFT, payroll.getStatus());
        assertEquals(0.0, payroll.getAdjustments(), 0.001);
    }

    @Test
    public void testQRSessionExpiry() {
        QRSession session = new QRSession();
        session.setAction("ENTRY");
        assertEquals(QRSessionAction.ENTRY, session.getSessionAction());

        // Session with past expiry
        Timestamp past = new Timestamp(Timestamp.now().getSeconds() - 100, 0);
        session.setExpiresAt(past);
        assertTrue(session.isExpired());

        // Session with future expiry
        Timestamp future = new Timestamp(Timestamp.now().getSeconds() + 100, 0);
        session.setExpiresAt(future);
        assertFalse(session.isExpired());
    }
}
