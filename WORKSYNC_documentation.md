# WorkSync — Executive Overview & User Guide
**Organization:** Student Welfare Association (Vidyarthi Sahayyak Samiti) — Digital Team  
**Primary Admin Accounts:** `coo@samiti.org`, `08shravanipatil@gmail.com`  
**Platform:** Android (APK) + Google Firebase (Spark Free Plan)  
**Firebase Project ID:** `worksync-429ab` | **Package Name:** `com.example.worksync`  

---

## 1. What WorkSync Is & How It Was Built
WorkSync is a dedicated Android workforce, QR attendance, leave, and stipend payroll management app built for **Student Welfare Association's Digital Team students** and Admin leadership (`coo@samiti.org`, `08shravanipatil@gmail.com`). Every action saves directly to **Google Cloud Firestore** and syncs live across connected phones in real time.

### Complete Technology Stack
| Layer | Exact Technology / Library Used | Purpose |
| :--- | :--- | :--- |
| **Frontend (Mobile UI)** | Native Android (**Java 17**), XML Layouts, **ViewBinding**, **Material Design 3** (`Theme.Material3.Light`) | Role-based Admin Portal (Navigation Drawer) & Student Portal (4-Tab Bottom Navigation) |
| **Architecture** | **MVVM** (`AndroidViewModel`, `LiveData`, Repository pattern, `DiffUtil ListAdapter`) | Clean separation between UI screens, state management, and database logic |
| **Database** | **Google Firebase Cloud Firestore** (NoSQL Document Database) | Stores all records across 10 cloud collections with real-time `addSnapshotListener` sync |
| **Authentication** | **Firebase Authentication** (Email/Password + **Google Sign-In** via Android Credential Manager) | Sign in via Username, Email & Password (`coo@samiti.org`, `08shravanipatil@gmail.com`, or enrolled student) or verified Google Sign-In |
| **QR Generation & Scanning** | **ZXing Core** (QR bitmap generation) + **CameraX & Google ML Kit Barcode Scanning** (on-device ML vision) | Dynamic 45-second rotating QR display for Admin and fast camera QR scanning for students |
| **Reports & Exports** | Android `PdfDocument` API + `FileProvider` + custom `CsvExporter` | Generates printable PDF Stipend Slips, PDF Attendance Reports, and CSV spreadsheets |
| **Security Enforcement** | **Firestore Security Rules** (`firestore.rules`), `SHA-256` token hashing, **Firebase App Check**, `allowBackup="false"` | Prevents unauthorized reads/writes, fake QR scans, role spoofing, or data tampering |
| **Optional Server Layer** | **Firebase Cloud Functions (Node.js 22)** in `functions/index.js` | Built-in server endpoints ready if upgrading to Firebase Blaze plan later; Spark free-plan fallback is active now |

> **AI / Machine Learning Clarification:** WorkSync does **not** run generative AI/chatbots inside the app. It uses **Google ML Kit Vision (`mlkit-barcode-scanning`)**—an on-device computer-vision library—specifically to detect and decode attendance QR codes rapidly from the student's phone camera.

---

## 2. How Firebase Works & Where All Data Is Stored
1. **Authentication Flow:**
   - Users can sign in using **Username + Email + Password** (ideal for `coo@samiti.org` and enrolled students) or tap **Continue with Google** via **Firebase Auth**.
   - If the email is `coo@samiti.org` or `08shravanipatil@gmail.com`, WorkSync automatically verifies/provisions the user as `ADMIN` in `/users/{uid}` (locking Admin access away from all other emails).
   - If the email is a student email, WorkSync verifies that Admin already added that email in `/interns`. Unregistered accounts are rejected immediately.
2. **Real-Time Database Storage (`worksync-429ab` on Google Cloud Servers):**
   - Data is encrypted in transit (HTTPS/TLS) and encrypted at rest on Google Cloud servers inside **10 Cloud Firestore collections**:
     1. `users` — Authenticated login profiles (`uid`, `email`, `role`, `internId`, `isActive`)
     2. `interns` — Student roster (`WS-2026-XXXX`, name, Gmail, mobile, team/department, hourly rate, leave balances, status)
     3. `departments` — Team tracks (e.g., *Digital Marketing & Social Media*, *Graphic Design & Video Editing*, *Content Writing & Research*, *Web & Software Development*, etc.)
     4. `qr_sessions` — Dynamic 45-second QR sessions (`sessionId`, `action: ENTRY/EXIT`, `tokenHash`, `expiresAt`, `scannedUserIds`)
     5. `attendance` — Daily check-in/check-out records (`date`, `checkInTime`, `checkOutTime`, `totalMinutes`, `applicableHourlyRate`, `status`, manual correction notes)
     6. `leave_requests` — Leave applications (`leaveType`, dates, working days, `reason`, `status`, `adminRemarks`)
     7. `payroll` — Monthly calculated stipend slips (`totalWorkingHours`, `hourlyRate`, `grossEarnings`, `adjustments`, `finalPayableAmount`, `paymentStatus`, `paymentReference`)
     8. `holidays` — Official non-working holidays excluded from leave day counts
     9. `audit_logs` — Append-only security & activity history of important Admin actions
     10. `app_settings` — System counters such as `global.currentEnrollmentSequence`
3. **Live Multi-Phone Sync:** Screens listen using Firestore `addSnapshotListener`, so attendance punches, leave approvals/declines, and holiday updates refresh other connected phones automatically and trigger in-app banners & Android notifications while the app is open.

---

## 3. Admin Portal (`coo@samiti.org` & `08shravanipatil@gmail.com`) — Modules & Every Button Explained

### A. Dashboard Overview
- **4 Live Stat Cards (all clickable):**
  - **Team Students:** Total enrolled students → opens *Team Directory*.
  - **Checked In Now:** Students currently punched in today → opens *Live Attendance*.
  - **Pending Leaves:** Unreviewed leave applications → opens *Leave Approvals*.
  - **Total Hours:** Monthly logged hours across the team → opens *Attendance History*.
- **Attendance QR Session Control:**
  - **Entry QR:** Opens live 45-second rotating QR kiosk for student morning check-in.
  - **Exit QR:** Opens live 45-second rotating QR kiosk for student check-out.
- **Stipend Payroll & Reports:**
  - **Payroll Control:** Opens *Monthly Payroll Control*.
  - **Reports & Export:** Opens *Reports & Data Export*.

### B. QR Attendance Kiosk (`DynamicQRHostActivity`)
- Displays a dynamic QR code refreshing every **45 seconds** plus a live counter (`X Interns Scanned This Session`).
- **Refresh Now:** Forces an immediate new token/QR rotation.
- **Revoke Session:** Immediately cancels the active QR code so no further scans succeed.

### C. Live Attendance & Attendance History
- **Live Attendance:** Real-time feed of students checked in today. Tapping any card opens **Manual Attendance Correction** (edit Check-In/Out time with mandatory explanation reason).
- **Attendance History:** Adds **Pick Date**, **All Dates**, and **Search student by name or ID** to inspect or correct past attendance records.

### D. Team Directory & Enroll New Student
- **Search bar:** Filter enrolled students by name, ID (`WS-2026-XXXX`), or team.
- **+ Add Intern / Enroll New Student:**
  - **Generate button:** Auto-creates the next unique sequential ID (`WS-2026-XXXX`).
  - **Enroll Intern:** Saves student profile and authorizes their email to log in.
- **Student Profile (`InternDetailActivity`):** Tap any student to view contact/dates, click **Change Hourly Rate** (with mandatory reason), or **Deactivate / Activate Intern** (immediately blocks/restores access).

### E. Leave Approvals
- **Pending Requests / Reviewed History tabs:** Review incoming applications or inspect past decisions.
- **Approve / Reject buttons:** Add optional approval remarks or mandatory rejection reason; approving **Paid** or **Emergency** leave automatically deducts days from that student's balance (**Unpaid** leave never deducts paid balance).

### F. Payroll Control, Holiday Calendar, Reports, Activity History & Settings
- **Monthly Payroll Control (Stipend Slips):**
  - **`<` / `>` Month Arrows:** Switch month/year.
  - **Calculate Monthly Stipend:** Calculates `Worked Hours × Hourly Rate` for active students (locks already `APPROVED`/`PAID` slips).
  - **Row Buttons:** **PDF Slip** (download/share A4 payslip PDF), **Bonus / Cut** (add +/- adjustment with reason), **Approve**, **Mark Paid** (enter Bank UTR/Ref).
- **Holiday Calendar:** **`+` button** adds official/optional holidays; trash icon removes them. Holidays & Sundays are automatically excluded from leave calculations.
- **Reports & Exports:** Choose **Attendance Logs** or **Payroll Statements**, pick month, and tap **Export Spreadsheet (CSV)** or **Generate Formal PDF Report**.
- **Activity History (Audit):** Shows append-only Admin audit trail (enrollments, rate edits, attendance corrections, leave decisions, stipend adjustments/approvals/payments).
- **System Settings:** Shows app security summary + **Test DB Connection** button to verify live Firestore connectivity across collections.
- **Sign Out:** Clears session and returns to login.

---

## 4. Digital Team Student Portal — Modules & Every Button Explained
- **Home Tab:**
  - Shows welcome greeting, Enrollment ID, Team name, and live **Today's Attendance** (`Check-In`, `Check-Out`, `Hours Worked`, Status).
  - **Scan Attendance QR:** Opens camera QR scanner (with **Torch** toggle button).
  - **Apply for Leave:** Jumps to Leaves tab.
  - **Current Month Overview:** Live monthly worked hours and estimated hourly stipend.
- **Attendance Tab:** Full personal attendance history (dates, in/out times, hours, and any Admin correction reason).
- **Leaves Tab:** Shows live **Paid Leave Balance** and **Emergency Leave Balance**; tap **Apply for Leave** (or floating button) to select type, dates, and mandatory reason; tap **Cancel Request** on pending leaves.
- **Payroll Tab:** View monthly calculated stipend records and tap **Download Slip** to open/share PDF Stipend Slip.
- **Top-Right Sign Out Icon:** Signs out securely.

---

## 5. What "Digital Signature" & Cryptographic Verification Mean in This App
1. **Android App Signing Certificate (Digital Signature of the APK):**
   - Every Android APK must be cryptographically signed with a developer keystore certificate before Android allows installation or Google Sign-In.
   - WorkSync's debug APK certificate has SHA-1 fingerprint `4d505dc1b9fdfe372377f3b15e96a1930486b8c8` registered inside Firebase (`google-services.json`). Google Sign-In checks this signature so modified or counterfeit copies of the app cannot authenticate against your company's Firebase project. *(For Google Play distribution later, you sign with a private Release Keystore.)*
2. **Dynamic QR Token Verification (`SHA-256` Cryptographic Hashing):**
   - When Admin opens Entry/Exit QR, `QRCryptoEngine` generates a 32-byte (256-bit) cryptographically random token and stores only its one-way **`SHA-256` hash** in Firestore. *(Technically `SHA-256` is a cryptographic hash rather than an asymmetric PKI digital signature, paired with a 45-second expiry and one-scan-per-intern check to block screenshots and spoofed QR payloads.)*
3. **Electronic Payslips:** Generated PDF payslips note that they are electronically produced corporate records valid without a manual signature.

---

## 6. Security Protections Built Into the App
- **Verified Google Sign-In + Allowlisted Enrollment:** Only `coo@samiti.org`, `08shravanipatil@gmail.com`, and Admin-enrolled active student accounts can enter the app.
- **Role-Based Firestore Security Rules:** Students cannot escalate their role to Admin, cannot read other students' salaries or attendances, cannot self-approve leave requests, cannot inflate their hourly rate, and cannot modify audit logs.
- **Backup Disabled (`android:allowBackup="false"`):** Prevents unencrypted ADB backup extraction of local session preferences.
- **Append-Only Audit Trail:** Admin activity logs cannot be modified or deleted from the mobile app.
