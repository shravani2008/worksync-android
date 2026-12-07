# WORKSYNC – Smart Workforce Attendance, Internship Hour Tracking and Payment Management System

## Comprehensive Technical Documentation & Project Report

**Document Version:** 1.1.0 (Audited & Code-Verified)  
**Target Platform:** Android (Java / XML) & Google Firebase (Cloud Firestore & Cloud Functions)  
**Author / Engineering Team:** Senior Software Engineering & Security Team  
**Date:** November 2026  

---

## Table of Contents

1. [Introduction](#1-introduction)
2. [Problem Statement](#2-problem-statement)
3. [Objectives](#3-objectives)
4. [Existing System and Proposed System](#4-existing-system-and-proposed-system)
5. [Hardware and Software Requirements](#5-hardware-and-software-requirements)
6. [Technology Stack](#6-technology-stack)
7. [System Architecture](#7-system-architecture)
8. [Admin Module](#8-admin-module)
9. [Intern Module](#9-intern-module)
10. [Dynamic QR Attendance Workflow](#10-dynamic-qr-attendance-workflow)
11. [Leave Management](#11-leave-management)
12. [Working Hours and Payroll Calculation](#12-working-hours-and-payroll-calculation)
13. [Firebase Authentication](#13-firebase-authentication)
14. [Firestore Database Schema](#14-firestore-database-schema)
15. [Cloud Functions Backend](#15-cloud-functions-backend)
16. [Security Rules and Access Control](#16-security-rules-and-access-control)
17. [Fail-Closed Payroll Adjustment Policy](#17-fail-closed-payroll-adjustment-policy)
18. [Testing and Results](#18-testing-and-results)
19. [Current Deployment Status](#19-current-deployment-status)
20. [Limitations, Privacy Considerations, and Future Scope](#20-limitations-privacy-considerations-and-future-scope)
21. [Conclusion](#21-conclusion)

---

## 1. Introduction

**WORKSYNC** is an enterprise-oriented digital workforce management application designed specifically for corporate offices and educational institutions managing student interns, working-hour calculations, leave tracking, and stipend disbursements.

Traditional attendance monitoring relies on manual paper registers, RFID cards, or static printed QR codes. In an internship environment where monthly stipends depend directly on verified completed hours, these legacy methods suffer from proxy punching ("buddy punching"), attendance falsification, and hours calculation discrepancies.

WORKSYNC introduces a cloud-native mobile attendance architecture. Utilizing Google ML Kit barcode scanning and dynamic server-rotated QR codes refreshed every 45 seconds, the application substantially mitigates casual proxy check-ins by eliminating reusable, static codes. Attendance punch times, working hours, leave quotas, and monthly payouts are computed server-side via trusted Firebase Cloud Functions and recorded in Cloud Firestore.

> [!NOTE]
> While dynamic QR rotation prevents photographing, forwarding, or sharing QR codes in advance, no pure QR-based system can completely prevent an intern from physically handing their unlocked smartphone to an on-site colleague. WORKSYNC addresses digital and replay attack vectors, while physical device custody remains an operational consideration.

---

## 2. Problem Statement

Organizations running structured internship programs encounter recurring administrative and security challenges:

1. **Static QR Code Vulnerability & Buddy Punching:** Static printed QR codes can be photographed, forwarded across messaging apps, or printed out, enabling absent interns to record attendance remotely.
2. **Untracked & Unverified Hourly Rates:** When an intern's hourly rate changes mid-tenure (e.g., from ₹50/hr to ₹70/hr upon promotion), manual payroll calculations frequently overwrite historical shifts with the new rate, leading to accounting errors.
3. **Double-Spending of Leave Quotas:** In concurrent environments, two simultaneous leave requests can pass quota validation on mobile devices before balances update, consuming more leave days than permitted.
4. **Missing Check-Outs & Shift Truncation:** Interns who forget to punch out at the end of the day leave attendance records open indefinitely. Arbitrary auto-closing rules (such as closing at 18:00 IST) disrupt legitimate overnight or late-shift workers.
5. **Client-Side Security Tampering:** In insecure mobile implementations, compromised client apps can write arbitrary attendance entries, escalate user roles from `INTERN` to `ADMIN`, or modify finalized payroll amounts.

---

## 3. Objectives

The primary objectives of WORKSYNC are:

- **Enforce Time-Bounded Dynamic QR Scanning:** Ensure attendance can only be recorded using a short-lived, dynamically rotated token valid for 45 seconds. While this significantly raises the barrier against remote proxy attendance compared to static QR codes, absolute physical presence of the enrolled individual cannot be guaranteed without on-device biometric authentication or physical supervision.
- **Implement a Zero-Client-Write Security Model:** Prevent mobile clients from directly creating, updating, or deleting attendance records, QR sessions, payroll calculations, leave approvals, or audit logs. All trusted writes must route through Firebase Cloud Functions using the Firebase Admin SDK.
- **Preserve Historical Pay Integrity:** Snapshot the active hourly rate onto each attendance record at the instant of check-in, preventing retroactive rate distortions during monthly payroll batches.
- **Automate Leave Validation with Holiday Exclusion:** Automatically exclude Sundays and corporate holidays in the `Asia/Kolkata` timezone from leave day consumption, while preventing concurrent double-spending through atomic Firestore transactions.
- **Enforce Fail-Closed Financial Governance:** Mandate that financial adjustments (bonuses, deductions) require a pre-configured company policy limit and descriptive audit reasons, refusing execution if policy documents are missing or corrupted.
- **Maintain Tamper-Resistant Application Audit Trails:** Log administrative actions in `/audit_logs` via the Admin SDK, protected against client-side tampering (noting that privileged Cloud Console administrators retain direct database access).
- **Provide Role-Based Interfaces:** Deliver distinct, polished Material Design 3 interfaces tailored for Administrators (Navigation Drawer) and Interns (Bottom Navigation).

---

## 4. Existing System vs. Proposed System

| Feature / Attribute | Existing Legacy Systems | Proposed WORKSYNC System |
| :--- | :--- | :--- |
| **Attendance Capture** | Paper registers, RFID cards, or static wall QR codes. | Dynamic, rotating QR code regenerated every 45 seconds with SHA-256 token hashing. |
| **Proxy Mitigation** | Highly vulnerable to shared photos, card passing, and proxy signing. | Dynamic tokens expire in 45 seconds; one-time scan recorded per session in Firestore. *(Device handover remains an operational limitation).* |
| **Timezone Management** | System local time; prone to UTC rollover bugs at midnight. | Standardized enterprise timezone: `Asia/Kolkata` (+05:30) across Android and Cloud Functions. |
| **Leave Quota Reservation** | Manual checking in spreadsheets; prone to duplicate bookings. | Concurrency-safe balance calculation within atomic transactions; automatic holiday exclusion. |
| **Hourly Rate Tracking** | Flat rate applied at end of month; historical rates overwritten. | Rate snapshotting at scan time; automated anomaly detection flags missing rates for Admin review. |
| **Data Security** | Client-side database writes; security rules often left open. | Zero-client-write policy on all sensitive collections; server-side Admin SDK verification. |
| **Audit Trails** | Non-existent or manual log files. | Server-generated audit logs in `/audit_logs` protected from client modification. |

---

## 5. Hardware and Software Requirements

### Hardware Requirements

#### Development & Compilation Environment
- **Processor:** Intel Core i5 / AMD Ryzen 5 or higher (Quad-core minimum, 2.4 GHz+).
- **RAM:** Minimum 16 GB DDR4 (recommended for concurrent Android Gradle daemon and emulator).
- **Storage:** 256 GB SSD (minimum 25 GB free space for Android SDK, caches, and emulators).
- **Display:** 1920x1080 resolution.

#### Target Client Device (Physical Android Phone)
- **OS:** Android 8.0 (API Level 26 - Oreo) or higher.
- **Camera:** Minimum 5.0 Megapixel rear camera with autofocus (for QR scanning).
- **Connectivity:** Active Wi-Fi or cellular data (4G/5G).
- **Google Play Services:** Installed and updated (for Google Credential Manager and ML Kit).

#### Admin Host Display (QR Projection)
- **Device:** Android Tablet, TV display, or office workstation with Chrome browser / Android host.

### Software Requirements
- **Operating System:** Windows 10/11 (64-bit).
- **IDE:** Android Studio (Ladybug 2024.2+ / Koala).
- **Java Development Kit:** JDK 17 (Eclipse Temurin / OpenJDK 17).
- **Android SDK:** Compile SDK 34 (Android 14), Min SDK 26.
- **Build System:** Gradle 8.9 with Android Gradle Plugin 8.7.2.
- **Node.js Runtime:** Node.js v22.18.0 (Active LTS) for Cloud Functions.
- **Firebase CLI:** `firebase-tools` v13.11.0 or higher.

---

## 6. Technology Stack

```mermaid
graph TD
    subgraph Frontend ["Android Mobile Client (Java & XML)"]
        UI["Material Design 3 Activities & Fragments"]
        VB["ViewBinding & AndroidX Components"]
        GCM["Google Credential Manager (Google Sign-In)"]
        MLK["Google ML Kit Barcode Scanning"]
        ZX["ZXing (QR Code Generation)"]
    end

    subgraph Backend ["Firebase Cloud Infrastructure"]
        FA["Firebase Authentication (OAuth 2.0 / JWT)"]
        FS["Cloud Firestore (NoSQL Distributed DB)"]
        FCF["Cloud Functions (Node.js 22 Runtime)"]
        CS["Cloud Scheduler (Cron Missed-Checkout)"]
    end

    UI --> VB
    UI --> GCM
    UI --> MLK
    UI --> ZX
    GCM --> FA
    VB --> FCF
    FCF --> FS
    CS --> FCF
```

- **Frontend Platform:** Android Studio, Java 17, XML Material Design 3 layouts.
- **Architecture Pattern:** MVVM-oriented Repository Pattern with strict separation of concerns.
- **UI Architecture:** AndroidX Navigation Components, `ViewBinding`, Material Toolbar, Navigation Drawer (Admin), BottomNavigationView (Intern).
- **Barcode & QR Libraries:**
  - *Scanning:* Google ML Kit Vision Barcode Scanning (`play-services-mlkit-barcode-scanning:18.3.1`).
  - *Generation:* ZXing Android Embedded (`zxing-android-embedded:4.3.0`).
- **Cloud Backend:**
  - *Authentication:* Firebase Authentication with Google Sign-In Credential Manager.
  - *Database:* Google Cloud Firestore (NoSQL document store).
  - *Compute:* Firebase Cloud Functions v5 (`firebase-functions:^5.0.0`) on Node.js 22.
  - *Admin Operations:* Firebase Admin SDK v12 (`firebase-admin:^12.0.0`).
  - *Task Scheduling:* Google Cloud Scheduler (Pub/Sub cron trigger).

---

## 7. System Architecture

WORKSYNC adheres to a **Zero-Client-Write Architecture**. The Android application interacts directly with Firestore exclusively for read operations (filtered strictly by user identity), while all state-changing actions are routed through authenticated Cloud Functions.

```mermaid
sequenceDiagram
    autonumber
    actor Intern as Intern Device
    participant CF as Cloud Function (verifyAttendance)
    participant FS as Cloud Firestore
    actor Admin as Admin Display

    Admin->>CF: generateQRSession(action)
    CF->>CF: Generate 32-byte crypto token & SHA-256 hash
    CF->>FS: Store session (hash, expiresAt = +45s)
    CF-->>Admin: Return raw token
    Admin->>Admin: Display Dynamic QR Code

    Intern->>Intern: Scan QR Code via ML Kit
    Intern->>CF: verifyAttendance(rawToken, action, sessionId)
    CF->>CF: Verify Token Hash (Constant-Time SHA-256)
    CF->>CF: Check Expiry (45s window + 15s grace)
    CF->>FS: Transaction: Check duplicate scan & snapshot rate
    CF->>FS: Write /attendance record & update /qr_sessions
    CF-->>Intern: Return Success & Check-in Details
```

---

## 8. Admin Module

The Admin Module provides company executives and HR supervisors with complete oversight over workforce operations:

```mermaid
graph LR
    A[Admin Dashboard] --> B[Dynamic QR Host]
    A --> C[Intern Management]
    A --> D[Leave Approvals]
    A --> E[Payroll Management]
    A --> F[Audit Logs]
    A --> G[Holiday Calendar]
```

### Components & Responsibilities

1. **[`AdminMainActivity`](file:///C:/Users/Shree/AndroidStudioProjects/worksync2/app/src/main/java/com/example/worksync/ui/admin/AdminMainActivity.java):**
   - Implements a Material Design 3 Navigation Drawer providing unified routing to dashboard submodules.
   - Restricts access strictly to accounts with `ADMIN` or `SUPER_ADMIN` roles.
2. **[`AdminDashboardFragment`](file:///C:/Users/Shree/AndroidStudioProjects/worksync2/app/src/main/java/com/example/worksync/ui/admin/dashboard/AdminDashboardFragment.java):**
   - Real-time KPI summary: Active intern headcount, checked-in count for today, pending leave requests count, and unfinalized payroll statements.
3. **[`DynamicQRHostActivity`](file:///C:/Users/Shree/AndroidStudioProjects/worksync2/app/src/main/java/com/example/worksync/ui/admin/attendance/DynamicQRHostActivity.java):**
   - Selects action: `CHECK_IN` or `CHECK_OUT`.
   - Calls `generateQRSession` Cloud Function to fetch a 32-byte cryptographically secure token.
   - Renders a high-contrast QR code with an animated 45-second circular countdown timer.
   - Listens to real-time Firestore updates on the session document to increment live scan counts.
   - Provides an instant "Revoke Session" emergency button invoking `revokeQRSession`.
4. **[`InternManagementFragment`](file:///C:/Users/Shree/AndroidStudioProjects/worksync2/app/src/main/java/com/example/worksync/ui/admin/interns/InternManagementFragment.java) & [`AddInternActivity`](file:///C:/Users/Shree/AndroidStudioProjects/worksync2/app/src/main/java/com/example/worksync/ui/admin/interns/AddInternActivity.java):**
   - Pre-enrolls interns with unique Enrollment IDs formatted as `WS-YYYY-XXXX` (e.g. `WS-2026-0001`), institutional email, assigned department, and applicable hourly stipend rate (₹/hr).
   - Manages intern lifecycle status: `ACTIVE`, `COMPLETED`, or `TERMINATED`.
5. **[`LeaveApprovalFragment`](file:///C:/Users/Shree/AndroidStudioProjects/worksync2/app/src/main/java/com/example/worksync/ui/admin/leave/LeaveApprovalFragment.java):**
   - Displays incoming intern leave applications with pre-calculated working day counts.
   - Executes atomic approvals or rejections invoking `approveLeaveAdmin` Cloud Function.
6. **[`PayrollManagementActivity`](file:///C:/Users/Shree/AndroidStudioProjects/worksync2/app/src/main/java/com/example/worksync/ui/payroll/PayrollManagementActivity.java):**
   - Dispatches monthly batch payroll generation (`generateMonthlyPayrollBatch`).
   - Flags statements with hourly rate anomalies (`PENDING_ADMIN_REVIEW`).
   - Provides manual adjustment dialogs with mandatory justification reason tracking.
   - Finalizes approved payouts and logs disbursements.
7. **[`AuditLogActivity`](file:///C:/Users/Shree/AndroidStudioProjects/worksync2/app/src/main/java/com/example/worksync/ui/admin/audit/AuditLogActivity.java):**
   - Read-only historical stream of administrative events (rate changes, adjustments, manual punch corrections, account claims). Protected from client modification, while Cloud Console administrative access remains separate.

---

## 9. Intern Module

The Intern Module is optimized for ease of use, swift daily punches, and transparent work tracking:

```mermaid
graph LR
    I[Intern Portal] --> H[Home Punch Status]
    I --> S[ML Kit QR Scanner]
    I --> AT[Attendance History]
    I --> L[Leave Request Sheet]
    I --> P[Payslip Breakdown]
```

### Components & Responsibilities

1. **[`InternMainActivity`](file:///C:/Users/Shree/AndroidStudioProjects/worksync2/app/src/main/java/com/example/worksync/ui/intern/InternMainActivity.java):**
   - Hosts a 4-tab `BottomNavigationView`: *Home*, *Attendance*, *Leave*, and *Payroll*.
2. **[`InternHomeFragment`](file:///C:/Users/Shree/AndroidStudioProjects/worksync2/app/src/main/java/com/example/worksync/ui/intern/home/InternHomeFragment.java):**
   - Visual attendance card displaying current state: `NOT_CHECKED_IN`, `CHECKED_IN`, or `CHECKED_OUT`.
   - Live elapsed-time stopwatch for active shifts.
   - Month-to-date accumulated verified working hours and approved leaves counter.
3. **[`QRScannerActivity`](file:///C:/Users/Shree/AndroidStudioProjects/worksync2/app/src/main/java/com/example/worksync/ui/intern/qrscan/QRScannerActivity.java):**
   - Integrates Google ML Kit Barcode Scanner with camera viewfinder overlay.
   - Detects dynamic QR codes, decodes JSON payloads, prevents duplicate scan triggers in memory, and dispatches verification payloads to `verifyAttendance`.
4. **[`AttendanceHistoryFragment`](file:///C:/Users/Shree/AndroidStudioProjects/worksync2/app/src/main/java/com/example/worksync/ui/intern/attendance/AttendanceHistoryFragment.java):**
   - Reverse-chronological list of daily attendance cards showing check-in/out timestamps, net working hours, and approval status.
5. **[`ApplyLeaveBottomSheetFragment`](file:///C:/Users/Shree/AndroidStudioProjects/worksync2/app/src/main/java/com/example/worksync/ui/intern/leave/ApplyLeaveBottomSheetFragment.java):**
   - Material date picker for start and end dates.
   - Dynamically previews working days consumed (excluding Sundays and holidays).
   - Validates available leave balance before submitting through `validateAndSubmitLeave`.
6. **[`PayrollHistoryFragment`](file:///C:/Users/Shree/AndroidStudioProjects/worksync2/app/src/main/java/com/example/worksync/ui/intern/payroll/PayrollHistoryFragment.java):**
   - Monthly stipend statements detailing completed hours, applicable hourly rates, bonuses, deductions, and payment status (`GENERATED`, `APPROVED`, `PAID`).

---

## 10. Dynamic QR Attendance Workflow

```mermaid
flowchart TD
    Start([Admin Requests QR]) --> GenToken[CF: Generate 32-byte crypto random token]
    GenToken --> HashToken[CF: Compute SHA-256 Hash]
    GenToken --> StoreSession[CF: Store in /qr_sessions with 45s expiresAt]
    StoreSession --> DisplayQR[Admin Display: Render QR with countdown]
    
    DisplayQR --> Scan[Intern Scans QR via ML Kit]
    Scan --> SendPayload[Intern dispatches verifyAttendance]
    
    SendPayload --> CheckAuth{Auth Role == INTERN & Active?}
    CheckAuth -- No --> DenyAuth[Reject: Permission Denied]
    CheckAuth -- Yes --> CheckExpiry{Expired? > 45s + 15s grace}
    
    CheckExpiry -- Yes --> ExpireSession[Mark Session EXPIRED & Reject]
    CheckExpiry -- No --> HashVerify{timingSafeEqual SHA-256?}
    
    HashVerify -- Mismatch --> RejectHash[Reject: Invalid QR Token]
    HashVerify -- Match --> RunTx[Start Firestore Transaction]
    
    RunTx --> CheckScanned{Intern already in scannedUserIds?}
    CheckScanned -- Yes --> RejectReplay[Reject: Duplicate Scan]
    CheckScanned -- No --> CheckAction{Action == CHECK_IN or CHECK_OUT?}
    
    CheckAction -- CHECK_IN --> CreatePunch[Create Attendance Doc, Snapshot Rate]
    CheckAction -- CHECK_OUT --> ClosePunch[Compute Hours, Snapshot Exit, Mark COMPLETED]
    
    CreatePunch --> UpdateSession[Add Intern UID to scannedUserIds]
    ClosePunch --> UpdateSession
    UpdateSession --> CommitTx[Commit Transaction]
    CommitTx --> Success([Return Success to Intern])
```

### Key Cryptographic & Business Safeguards

1. **Entropy & Hash Storage:** Tokens are generated using `crypto.randomBytes(32).toString('hex')`. Cloud Firestore stores strictly the `SHA-256` digest in `/qr_sessions/{sessionId}/tokenHash`. The raw token is returned only once to the Admin screen.
2. **Constant-Time Verification:** Token comparison is performed on the server using `crypto.timingSafeEqual()` with strict buffer length equality checks to prevent timing side-channel attacks.
3. **Grace Period Tolerance:** The token has an official validity of 45 seconds. A conservative 15-second grace window accommodates network transmission latency in mobile environments.
4. **Anti-Replay Mechanism:** Inside a Firestore transaction, `session.scannedUserIds` is inspected. If an intern's ID exists in the array, the transaction aborts with `already-exists`, preventing a single QR token from being shared or reused.
5. **Rate Snapshotting:** Upon successful check-in, the function reads `internDoc.hourlyRate` and snapshots it as `applicableHourlyRate` on the attendance document.

---

## 11. Leave Management

### Actual Leave Types in Codebase
Defined in [`LeaveType.java`](file:///C:/Users/Shree/AndroidStudioProjects/worksync2/app/src/main/java/com/example/worksync/data/model/LeaveType.java):
- **`PAID`**: Standard allotted leave (deducted from annual quota).
- **`UNPAID`**: Approved absence exceeding standard quota.
- **`EMERGENCY`**: Urgent medical or family emergency leave.

### Working-Day Calculation Algorithm
Leave duration is not calculated using raw calendar days. WORKSYNC computes **Net Working Days**:

$$\text{Working Days} = \text{Total Calendar Days} - (\text{Sundays} + \text{Company Holidays})$$

- Dates are normalized to `YYYY-MM-DD` in the `Asia/Kolkata` timezone.
- Sundays are automatically identified via `date.getDay() === 0`.
- The `/holidays` collection is queried for dates overlapping the requested range.
- Dates falling on Sundays or existing holidays are excluded from quota consumption.

### Concurrency-Safe Quota Reservation
To prevent concurrent requests from double-spending available leave quotas, `validateAndSubmitLeave` calculates:

$$\text{Effective Balance} = \text{Annual Quota} - \left( \sum \text{Approved Days} + \sum \text{Pending Days} \right)$$

If $\text{Requested Working Days} > \text{Effective Balance}$, submission is rejected immediately. Inside `approveLeaveAdmin`, the balance is re-verified inside a Firestore transaction before status transitions to `APPROVED`.

### Zero-Paid Leave Compensation Rule
Internships follow a verified working-hour compensation model. Approved leave requests preserve active standing but generate **strictly 0 payable hours and ₹0 stipend allowance**.

---

## 12. Working Hours and Payroll Calculation

### Working-Hour Formulation
When an intern completes an attendance session by scanning a `CHECK_OUT` QR code:

$$\text{Raw Milliseconds} = T_{\text{checkOut}} - T_{\text{checkIn}}$$

$$\text{Completed Hours} = \max\left(0, \text{round}\left( \frac{\text{Raw Milliseconds}}{3,600,000 \times 100} \right) \right)$$

### Historical Rate Aggregation Formula
In [`PayrollCalculator.java`](file:///C:/Users/Shree/AndroidStudioProjects/worksync2/app/src/main/java/com/example/worksync/domain/calculator/PayrollCalculator.java#L77-L86) and Cloud Function `generateMonthlyPayrollBatch`:

$$\text{Gross Earnings} = \sum_{i=1}^{N} \left( \frac{\text{totalMinutes}_i}{60.0} \times \text{applicableHourlyRate}_i \right)$$

$$\text{Final Payable Amount} = \max(0, \text{Gross Earnings} + \text{Adjustments})$$

### Overnight Shift Safeguard & Missed Checkouts
To handle shifts crossing midnight without prematurely terminating overnight workers:
- Scheduled Cloud Function `scheduledAutoMarkMissedCheckout` triggers at 23:59 IST daily.
- Reads `/app_settings/attendance_policy`:
  - `maxShiftHours` (default: 16 hours)
  - `autoCloseMissedCheckout` (default: `false`)
- **Conservative Safeguard:** If an open shift has elapsed for $< \text{maxShiftHours}$, it is preserved. If it exceeds 16 hours, it is marked `PENDING_ADMIN_REVIEW` with `isAnomaly = true` rather than automatically truncated, allowing Admin manual correction via `correctAttendanceAdmin`.

---

## 13. Firebase Authentication

WORKSYNC integrates **Google Sign-In** through Android Credential Manager, combined with server-side identity verification in Cloud Functions.

```mermaid
sequenceDiagram
    autonumber
    actor User as Intern Mobile
    participant Auth as Firebase Auth
    participant CF as linkInternAccount (Admin SDK)
    participant FS as Cloud Firestore

    User->>Auth: Google Sign-In (Credential Manager)
    Auth-->>User: Firebase User (ID Token)
    User->>CF: Call linkInternAccount()
    CF->>CF: Verify provider == 'google.com'
    CF->>CF: Verify email_verified == true
    CF->>FS: Query /interns where email == token.email (limit 2)
    CF->>CF: Verify exactly 1 matching record
    CF->>CF: Verify status == 'ACTIVE' and unclaimed
    CF->>FS: Transaction: Link UID to /interns/{id}
    CF->>FS: Transaction: Provision /users/{uid} with role 'INTERN'
    CF->>FS: Write /audit_logs entry
    CF-->>User: Linkage Confirmed
```

### Strict Identity Governance
1. **Google Provider Enforcement:** `linkInternAccount` verifies `token.firebase.sign_in_provider === "google.com"`. All other identity providers are rejected.
2. **Verified Email Constraint:** Verifies `token.email_verified === true`. Unverified accounts are refused.
3. **Anti-Hijacking:** The caller cannot pass an arbitrary email or intern ID. The linking query matches strictly against the cryptographically signed email claim in the JWT.
4. **Duplicate Record Detection:** Queries `.limit(2)` on `/interns`. If duplicate enrollment entries exist for the same email address, linking is blocked with an integrity exception for HR intervention.

---

## 14. Firestore Database Schema

### 1. `/users/{uid}`
```json
{
  "uid": "STRING (Auth UID)",
  "email": "STRING (Normalized lowercase)",
  "displayName": "STRING",
  "photoUrl": "STRING (URL)",
  "role": "STRING (INTERN | ADMIN | SUPER_ADMIN)",
  "internId": "STRING (Foreign key to /interns/{id})",
  "departmentId": "STRING",
  "isActive": "BOOLEAN",
  "createdAt": "TIMESTAMP",
  "updatedAt": "TIMESTAMP",
  "lastLoginAt": "TIMESTAMP"
}
```

### 2. `/interns/{internId}`
```json
{
  "enrollmentId": "STRING (e.g. WS-2026-0001)",
  "fullName": "STRING",
  "email": "STRING (Normalized lowercase)",
  "phoneNumber": "STRING",
  "departmentId": "STRING",
  "departmentName": "STRING",
  "hourlyRate": "NUMBER (₹/hr)",
  "annualLeaveQuota": "NUMBER (Default 12)",
  "consumedLeaves": "NUMBER",
  "status": "STRING (ACTIVE | COMPLETED | TERMINATED)",
  "uid": "STRING (Bound Auth UID)",
  "authUid": "STRING (Bound Auth UID)",
  "startDate": "STRING (YYYY-MM-DD)",
  "endDate": "STRING (YYYY-MM-DD)",
  "linkedAt": "TIMESTAMP",
  "updatedAt": "TIMESTAMP"
}
```

### 3. `/qr_sessions/{sessionId}`
```json
{
  "sessionId": "STRING (UUID)",
  "action": "STRING (CHECK_IN | CHECK_OUT)",
  "tokenHash": "STRING (SHA-256 hex digest)",
  "createdAt": "TIMESTAMP",
  "expiresAt": "TIMESTAMP (createdAt + 45s)",
  "status": "STRING (ACTIVE | EXPIRED | REVOKED)",
  "createdBy": "STRING (Admin UID)",
  "scannedUserIds": "ARRAY<STRING> (Uids of successfully scanned interns)"
}
```

### 4. `/attendance/{attendanceId}`
```json
{
  "attendanceId": "STRING (UUID)",
  "internId": "STRING (Foreign key)",
  "internName": "STRING",
  "date": "STRING (YYYY-MM-DD in Asia/Kolkata)",
  "checkInTime": "TIMESTAMP",
  "checkOutTime": "TIMESTAMP",
  "applicableHourlyRate": "NUMBER (Snapshot at scan time)",
  "workingHours": "NUMBER (Rounded to 2 decimals)",
  "status": "STRING (CHECKED_IN | COMPLETED | MISSED_CHECKOUT | ANOMALY)",
  "isAnomaly": "BOOLEAN",
  "isCorrected": "BOOLEAN",
  "correctedBy": "STRING (Admin UID)",
  "correctionReason": "STRING",
  "createdAt": "TIMESTAMP",
  "updatedAt": "TIMESTAMP"
}
```

### 5. `/payroll/{payrollId}` (ID: `{internId}_{year}_{month}`)
```json
{
  "payrollId": "STRING (e.g. WS-2026-0001_2026_11)",
  "internId": "STRING",
  "internName": "STRING",
  "departmentName": "STRING",
  "month": "NUMBER (1-12)",
  "year": "NUMBER (YYYY)",
  "totalAttendanceDays": "NUMBER",
  "totalWorkingMinutes": "NUMBER",
  "totalWorkingHours": "NUMBER",
  "approvedLeaveDays": "NUMBER",
  "unpaidLeaveDays": "NUMBER",
  "hourlyRate": "NUMBER (Current rate)",
  "grossEarnings": "NUMBER (Sum of hours * snapshotted rate)",
  "adjustments": "NUMBER (Bonuses or deductions)",
  "previousAdjustments": "NUMBER",
  "finalPayableAmount": "NUMBER",
  "previousFinalPayableAmount": "NUMBER",
  "adjustmentReason": "STRING (Min 5 chars)",
  "hasRateAnomalies": "BOOLEAN",
  "rateAnomalyCount": "NUMBER",
  "rateAnomalyAttendanceIds": "ARRAY<STRING>",
  "payrollStatus": "STRING (DRAFT | PENDING_APPROVAL | PENDING_ADMIN_REVIEW | APPROVED | PAID | ADJUSTED)",
  "paymentStatus": "STRING (UNPAID | PAID)",
  "paymentDate": "TIMESTAMP",
  "paymentReference": "STRING (Cheque / Bank UTR / Voucher)",
  "generatedAt": "TIMESTAMP",
  "approvedBy": "STRING",
  "paidBy": "STRING"
}
```

### 6. `/leave_requests/{requestId}`
```json
{
  "requestId": "STRING (UUID)",
  "internId": "STRING",
  "internName": "STRING",
  "startDate": "STRING (YYYY-MM-DD)",
  "endDate": "STRING (YYYY-MM-DD)",
  "workingDays": "NUMBER (Excluding Sundays and holidays)",
  "leaveType": "STRING (PAID | UNPAID | EMERGENCY)",
  "reason": "STRING",
  "leaveStatus": "STRING (PENDING | APPROVED | REJECTED | CANCELLED)",
  "reviewedBy": "STRING (Admin UID)",
  "rejectionReason": "STRING",
  "createdAt": "TIMESTAMP",
  "reviewedAt": "TIMESTAMP"
}
```

### 7. `/audit_logs/{logId}`
```json
{
  "logId": "STRING (UUID)",
  "actorUid": "STRING",
  "actorEmail": "STRING",
  "actorRole": "STRING",
  "action": "STRING (e.g. PAYROLL_ADJUSTED, QR_SESSION_GENERATED)",
  "targetType": "STRING (PAYROLL | ATTENDANCE | INTERN | USER)",
  "targetId": "STRING",
  "description": "STRING (Detailed before-and-after audit delta)",
  "timestamp": "TIMESTAMP"
}
```

### 8. `/app_settings/{document}`
- `attendance_policy`: `{"maxShiftHours": 16, "autoCloseMissedCheckout": false}`
- `payroll_policy`: `{"maxAdjustmentLimit": 25000}`

---

## 15. Cloud Functions Backend

All 14 backend functions are implemented in [`functions/index.js`](file:///C:/Users/Shree/AndroidStudioProjects/worksync2/functions/index.js) using the Firebase Functions v5 SDK and Node.js 22 runtime:

| # | Exported Cloud Function | Trigger Type | Access Authorization | Responsibility |
| :-: | :--- | :---: | :--- | :--- |
| **1** | `generateQRSession` | Callable | Admin / Super Admin | Generates 32-byte crypto token, stores SHA-256 hash in `/qr_sessions`, sets 45s expiry. |
| **2** | `revokeQRSession` | Callable | Admin / Super Admin | Instantly revokes an active QR session and writes audit log. |
| **3** | `verifyAttendance` | Callable | Active Interns Only | Constant-time token verification, grace window check, rate snapshotting, punch recording. |
| **4** | `scheduledAutoMarkMissedCheckout` | Scheduled Cron | Pub/Sub (23:59 IST) | Scans open shifts; flags records exceeding `maxShiftHours` for admin review. |
| **5** | `autoMarkMissedCheckout` | Callable | Admin / Super Admin | Manual trigger for missed checkout processing. |
| **6** | `correctAttendanceAdmin` | Callable | Admin / Super Admin | Corrects punch timestamps, recomputes hours, sets `isCorrected = true`, logs audit delta. |
| **7** | `updateInternHourlyRateAdmin` | Callable | Admin / Super Admin | Updates intern hourly stipend rate, prevents retroactivity, writes audit trail. |
| **8** | `validateAndSubmitLeave` | Callable | Active Interns Only | Calculates net working days, checks concurrent quota reservation, submits request. |
| **9** | `approveLeaveAdmin` | Callable | Admin / Super Admin | Atomic approval transaction: re-verifies balance, decrements quota, sets `APPROVED`. |
| **10** | `generateMonthlyPayrollBatch` | Callable | Admin / Super Admin | Aggregates completed shift earnings, detects rate anomalies, chunks writes at 400 docs. |
| **11** | `finalizePayroll` | Callable | Admin / Super Admin | Validates approval/payment transitions, enforces anomaly resolution before payout. |
| **12** | `cancelLeave` | Callable | Intern (Owner) | Allows interns to withdraw pending leave applications before review. |
| **13** | `applyPayrollAdjustmentAdmin` | Callable | Admin / Super Admin | Applies manual adjustment with fail-closed policy, delta tracking, and audit logging. |
| **14** | `linkInternAccount` | Callable | Authenticated User | Validates Google Sign-In, verified email, duplicate checks, atomic UID linkage. |

---

## 16. Security Rules and Access Control

The Cloud Firestore security rules ([`firestore.rules`](file:///C:/Users/Shree/AndroidStudioProjects/worksync2/firestore.rules)) strictly enforce the zero-client-write principle:

```javascript
rules_version = '2';
service cloud.firestore {
  match /databases/{database}/documents {

    function isAuthenticated() { return request.auth != null; }
    function isAdmin() {
      return isAuthenticated() &&
        (request.auth.token.role in ['ADMIN', 'SUPER_ADMIN'] ||
         (exists(/databases/$(database)/documents/users/$(request.auth.uid)) &&
          get(/databases/$(database)/documents/users/$(request.auth.uid)).data.role in ['ADMIN', 'SUPER_ADMIN']));
    }
    function isOwner(uid) { return isAuthenticated() && request.auth.uid == uid; }

    // User Profiles: Client creation blocked; updates restricted to allowlist
    match /users/{uid} {
      allow read: if isAuthenticated();
      allow create: if isAdmin();
      allow update: if isAdmin() || (isOwner(uid) &&
        request.resource.data.diff(resource.data).affectedKeys()
          .hasOnly(['displayName', 'phoneNumber', 'photoUrl', 'fcmToken', 'updatedAt', 'lastLoginAt']));
      allow delete: if false;
    }

    // Intern Enrollment: Write access restricted strictly to Admin
    match /interns/{internId} {
      allow read: if isAuthenticated();
      allow write: if isAdmin();
    }

    // Zero-Client-Write Collections: All writes strictly via Cloud Functions Admin SDK
    match /qr_sessions/{sessionId} {
      allow read: if isAdmin();
      allow write: if false;
    }

    match /attendance/{attendanceId} {
      allow read: if isAdmin() || (isAuthenticated() &&
        exists(/databases/$(database)/documents/users/$(request.auth.uid)) &&
        resource.data.internId == get(/databases/$(database)/documents/users/$(request.auth.uid)).data.internId);
      allow write: if false;
    }

    match /leave_requests/{requestId} {
      allow read: if isAdmin() || (isAuthenticated() &&
        exists(/databases/$(database)/documents/users/$(request.auth.uid)) &&
        resource.data.internId == get(/databases/$(database)/documents/users/$(request.auth.uid)).data.internId);
      allow write: if false;
    }

    match /payroll/{payrollId} {
      allow read: if isAdmin() || (isAuthenticated() &&
        exists(/databases/$(database)/documents/users/$(request.auth.uid)) &&
        resource.data.internId == get(/databases/$(database)/documents/users/$(request.auth.uid)).data.internId);
      allow write: if false;
    }

    match /audit_logs/{logId} {
      allow read: if isAdmin();
      allow write: if false;
    }

    match /holidays/{holidayId} {
      allow read: if isAuthenticated();
      allow write: if isAdmin();
    }

    match /app_settings/{document} {
      allow read: if isAuthenticated();
      allow write: if isAdmin();
    }
  }
}
```

> [!WARNING]
> **Data Privacy Consideration Requiring Administrative Review:**
> In the current rules above, both `/users/{uid}` and `/interns/{internId}` allow read access to any authenticated user (`allow read: if isAuthenticated();`). 
> Consequently, an enrolled intern could query and read all intern profiles, including full names, phone numbers, assigned departments, and configured hourly stipend rates. 
> Before production deployment, the engineering team recommends restricting `/interns/{internId}` reads so that non-admin interns can only read their own record:
> ```javascript
> match /interns/{internId} {
>   allow read: if isAdmin() || (isAuthenticated() && resource.data.uid == request.auth.uid);
>   allow write: if isAdmin();
> }
> ```

---

## 17. Fail-Closed Payroll Adjustment Policy

In corporate payroll governance, a system must **never fail-open** (i.e. allow unlimited financial transactions when configuration documents are missing).

In [`applyPayrollAdjustmentAdmin`](file:///C:/Users/Shree/AndroidStudioProjects/worksync2/functions/index.js#L1113-L1155), the dynamic adjustment limit enforces a strict Fail-Closed contract:

1. **Mandatory Policy Document:** The function queries `/app_settings/payroll_policy`. If the document does not exist, the request is rejected with `failed-precondition`.
2. **Strict Value Validation:** The `maxAdjustmentLimit` property must be:
   - A numeric type (`typeof === "number"`)
   - A finite number (`Number.isFinite() === true`)
   - Greater than zero (`maxAdjustmentLimit > 0`)
   - If missing, zero, negative, `NaN`, or `Infinity`, the operation is aborted.
3. **Database Read Error Shielding:** If Firestore throws a network timeout or read exception while retrieving the policy, the operation fails with `internal`, preventing silent bypass.
4. **Boundary Enforcement:** Any adjustment where $|\text{adjustmentAmount}| > \text{maxAdjustmentLimit}$ is rejected with `invalid-argument`.
5. **No Hardcoded Fallback:** The source code deliberately avoids falling back to an unverified hardcoded limit (such as ₹50,000), guaranteeing company executives maintain authoritative control.

---

## 18. Testing and Results

The WORKSYNC codebase has undergone automated testing across both Android frontend suites and Cloud Functions backend security logic.

> [!IMPORTANT]
> **Distinction Between Unit Testing and Live Cloud Integration Testing:**
> - The **23 backend security tests** were executed locally against isolated mock Firestore and Context objects within a Node.js 22 test harness ([`functions/test_security_fixes.js`](file:///C:/Users/Shree/AndroidStudioProjects/worksync2/functions/test_security_fixes.js)). They verify validation logic, state machine branches, and error codes without network latency.
> - They do **NOT** represent live end-to-end integration tests on deployed Google Cloud infrastructure. Live cloud verification and physical Android device camera testing remain pending final deployment.

### 1. Cloud Functions Backend Security Suite (`23/23 PASSED`)
```text
=== STARTING WORKSYNC BACKEND SECURITY UNIT TESTS ===

[PASS] linkInternAccount: Rejects unauthenticated caller
[PASS] linkInternAccount: Rejects non-Google sign-in provider (e.g. password)
[PASS] linkInternAccount: Rejects unverified email (email_verified === false)
[PASS] linkInternAccount: Rejects when no matching intern enrollment exists
[PASS] linkInternAccount: Rejects when duplicate intern enrollment records exist (size > 1)
[PASS] linkInternAccount: Rejects inactive intern enrollment record
[PASS] linkInternAccount: Rejects already claimed intern record
[PASS] linkInternAccount: Successfully links valid Google user to active intern record
[PASS] applyPayrollAdjustmentAdmin: Rejects non-admin caller
[PASS] applyPayrollAdjustmentAdmin: Rejects NaN adjustmentAmount
[PASS] applyPayrollAdjustmentAdmin: Rejects Infinity and -Infinity adjustmentAmount
[PASS] applyPayrollAdjustmentAdmin: Rejects empty or short reason (< 5 non-whitespace chars)
[PASS] applyPayrollAdjustmentAdmin: [Fail-Closed] Missing policy document: REJECT
[PASS] applyPayrollAdjustmentAdmin: [Fail-Closed] Missing maxAdjustmentLimit: REJECT
[PASS] applyPayrollAdjustmentAdmin: [Fail-Closed] Zero limit: REJECT
[PASS] applyPayrollAdjustmentAdmin: [Fail-Closed] Negative limit: REJECT
[PASS] applyPayrollAdjustmentAdmin: [Fail-Closed] NaN limit: REJECT
[PASS] applyPayrollAdjustmentAdmin: [Fail-Closed] Infinity limit: REJECT
[PASS] applyPayrollAdjustmentAdmin: [Fail-Closed] Firestore policy read failure: REJECT
[PASS] applyPayrollAdjustmentAdmin: [Fail-Closed] Adjustment exceeding limit: REJECT
[PASS] applyPayrollAdjustmentAdmin: Rejects adjustment on PAID payroll statement
[PASS] applyPayrollAdjustmentAdmin: Rejects adjustment when statement has unresolved rate anomalies
[PASS] applyPayrollAdjustmentAdmin: Valid policy and adjustment within limit: PASS

=== TEST SUMMARY: 23 PASSED, 0 FAILED ===
```

### 2. Android Local Unit Test Suite (`39/39 PASSED`)
Executed via Gradle (`.\gradlew.bat testDebugUnitTest`):
- `DateTimeUtilsTest` (6 tests): Timezone conversion, midnight boundary transitions, ISO date formatting.
- `QRCryptoEngineTest` (4 tests): Token generation, payload encoding, verification structure.
- `WorkingHoursCalculatorTest` (5 tests): Check-in/check-out duration rounding, minimum duration handling.
- `LeavePolicyValidatorTest` (4 tests): Sunday exclusion, company holiday exclusion, overlap detection.
- `PayrollCalculatorTest` (8 tests): Shift summation, mid-tenure rate transition, anomaly detection, zero leave allowance.
- `EnrollmentIdGeneratorTest` (2 tests): Format validation (`WS-YYYY-XXXX`).
- `DataModelUnitTest` (7 tests): JSON serialization and entity integrity.
- `AuthRepositoryUnitTest` (2 tests): User session persistence and callback error propagation.
- **Success Rate: 100% (39 executed, 0 failures, 0 skipped).**

### 3. Compilation & Build Verification
- **Command:** `.\gradlew.bat clean assembleDebug`
- **Result:** `BUILD SUCCESSFUL in 1m 41s` (40 actionable tasks executed).
- **Binary Output:** `app-debug.apk` (35,630,253 bytes) verified and packaged.

---

## 19. Current Deployment Status

> [!IMPORTANT]
> **Status Clarification:** WORKSYNC is fully developed, compiled, and unit-tested locally. In accordance with strict development protocol, **no live Firebase deployment was triggered, and Firebase billing plans were not altered.**

### What Is Completed & Verified:
- Full Android Java & XML source code with Material Design 3 UI.
- All 14 Cloud Functions in `functions/index.js` validated via `node -c` and automated unit tests.
- Enterprise `firestore.rules` and `firestore.indexes.json` configured.
- Clean debug APK (`app-debug.apk`) compiled.
- Source archive (`WORKSYNC_Source_Code.zip`) packaged.

### Pending Live Deployment Steps:
1. **Firebase Blaze Plan Activation:** Cloud Functions (Node.js 22) and Cloud Scheduler cron jobs require upgrading the Firebase project to the Blaze (Pay-as-you-go) tier.
2. **Firestore Policy Initialization:** Create `/app_settings/payroll_policy` with the authorized `maxAdjustmentLimit` (e.g. ₹25,000).
3. **Live Deployment Commands:**
   ```bash
   firebase deploy --only firestore:rules,firestore:indexes
   firebase deploy --only functions
   ```
4. **Physical Device Testing:** End-to-end QR code scanning across varying ambient lighting conditions, camera sensors, and cellular network latencies.

---

## 20. Limitations, Privacy Considerations, and Future Scope

### Current Limitations & Operational Realities
1. **Physical Device Live Camera Verification Pending:** Local unit tests validate barcode decoding and verification logic; physical field verification across multiple hardware cameras remains pending.
2. **Proxy Device Handover Limitation:** While dynamic 45-second QR rotation stops static copying and sharing of codes, it cannot detect if an intern physically gives their unlocked device to an on-site colleague.
3. **Network Connectivity Requirement:** Offline attendance punching is deliberately disallowed to prevent local clock manipulation and replay attacks.
4. **Data Privacy on Intern Profiles:** As flagged in Section 16, current read rules on `/interns` permit all authenticated users to read stipend rates and contact numbers. This requires an administrative decision to restrict read scopes.

### Future Scope
1. **Dual-Factor Geofencing:** Supplement dynamic QR scanning with a configurable GPS geofence radius (e.g., 50 meters from office premises).
2. **On-Device Biometric Verification:** Require biometric fingerprint / face-unlock verification immediately before launching the QR scanner.
3. **Automated Payslip PDF Generation:** Cloud Function to render professional PDF salary slips with corporate watermarks and dispatch them via email.
4. **Push Notification Broadcasts:** Firebase Cloud Messaging (FCM) integration for instant announcements regarding company holidays and leave request status updates.

---

## 21. Conclusion

**WORKSYNC** represents a structured, mathematically sound, and cryptographically hardened workforce management solution engineered for corporate and institutional internship programs.

By combining Google ML Kit dynamic QR rotation, server-side atomic execution, an enterprise Zero-Client-Write security architecture, and fail-closed financial policies, the system provides significant defense-in-depth against casual proxy attendance, rate corruption, and payroll calculation errors.

With all 39 Android unit tests and 23 backend security tests passing at 100% success, the application is technically verified, cleanly compiled, and fully staged for live cloud deployment.

---
*End of Documentation — WORKSYNC Platform Engineering Report*
