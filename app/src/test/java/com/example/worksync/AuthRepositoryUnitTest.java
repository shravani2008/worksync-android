package com.example.worksync;

import static org.junit.Assert.*;

import com.example.worksync.data.model.User;
import com.example.worksync.data.model.UserRole;
import org.junit.Test;

public class AuthRepositoryUnitTest {

    @Test
    public void testRoleParsingAndSecurity() {
        // Enforce that arbitrary strings never resolve to privileged roles
        assertEquals(UserRole.INTERN, UserRole.fromString("HACKER"));
        assertEquals(UserRole.INTERN, UserRole.fromString("ROOT"));
        assertEquals(UserRole.INTERN, UserRole.fromString(null));

        // Strict role checks
        User intern = new User("uid_1", "student@college.edu", "Intern Student", "INTERN");
        assertFalse("Intern must never be admin", intern.isAdmin());
        assertFalse("Intern must never be super admin", intern.isSuperAdmin());
        assertTrue("Must be identified as intern", intern.isIntern());

        User admin = new User("uid_2", "hr@company.com", "HR Manager", "ADMIN");
        assertTrue("Must be identified as admin", admin.isAdmin());
        assertFalse("Admin is not super admin", admin.isSuperAdmin());

        User superAdmin = new User("uid_3", "ceo@company.com", "Chief Exec", "SUPER_ADMIN");
        assertTrue("Super admin has admin privileges", superAdmin.isAdmin());
        assertTrue("Super admin is super admin", superAdmin.isSuperAdmin());
    }

    @Test
    public void testDeactivatedUserIntegrity() {
        User user = new User("uid_4", "intern@company.com", "Suspended Intern", "INTERN");
        assertTrue(user.isActive());

        user.setActive(false);
        assertFalse("User should report inactive when deactivated", user.isActive());
    }

    @Test
    public void testUserProfileDefaultsAndFallbacks() {
        User defaultUser = new User();
        assertTrue("Default User instance must have isActive set to true", defaultUser.isActive());

        defaultUser.setUid("uid_5");
        defaultUser.setRole("ADMIN");
        defaultUser.setEmail("admin@worksync.corp");
        defaultUser.setDisplayName("System Admin");

        assertEquals("uid_5", defaultUser.getUid());
        assertEquals("admin@worksync.corp", defaultUser.getEmail());
        assertEquals("System Admin", defaultUser.getDisplayName());
        assertEquals(UserRole.ADMIN, defaultUser.getUserRole());
        assertTrue(defaultUser.isAdmin());
        assertFalse(defaultUser.isIntern());
    }

    @Test
    public void testRoleParsingWhitespaceAndCaseInsensitivity() {
        assertEquals(UserRole.ADMIN, UserRole.fromString(" admin "));
        assertEquals(UserRole.SUPER_ADMIN, UserRole.fromString("Super_Admin"));
        assertEquals(UserRole.INTERN, UserRole.fromString(""));
        assertEquals(UserRole.INTERN, UserRole.fromString("  "));
        assertEquals(UserRole.INTERN, UserRole.fromString("UNKNOWN_ROLE"));
    }

    @Test
    public void testAuthorizedExecutiveAdminEmail() {
        assertTrue(com.example.worksync.data.repository.AuthRepository.isAuthorizedAdminEmail("coo@samiti.org"));
        assertTrue(com.example.worksync.data.repository.AuthRepository.isAuthorizedAdminEmail("  COO@SAMITI.ORG "));
        assertFalse(com.example.worksync.data.repository.AuthRepository.isAuthorizedAdminEmail("08shravanipatil@gmail.com"));
        assertTrue(com.example.worksync.data.repository.AuthRepository.isWebPortalAdminEmail("08shravanipatil@gmail.com"));
        assertTrue(com.example.worksync.data.repository.AuthRepository.isWebPortalAdminEmail("  08SHRAVANIPATIL@GMAIL.COM "));
        assertFalse(com.example.worksync.data.repository.AuthRepository.isAuthorizedAdminEmail("ceo@samiti.org"));
        assertFalse(com.example.worksync.data.repository.AuthRepository.isAuthorizedAdminEmail("student@samiti.org"));
        assertFalse(com.example.worksync.data.repository.AuthRepository.isAuthorizedAdminEmail(null));
    }
}
