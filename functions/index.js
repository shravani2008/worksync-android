const functions = require("firebase-functions");
const admin = require("firebase-admin");
const crypto = require("crypto");

admin.initializeApp();
const db = admin.firestore();

const QR_VALIDITY_SECONDS = 45;
const ASIA_KOLKATA_ZONE = "Asia/Kolkata";
const AUTHORIZED_ADMIN_EMAILS = new Set(["coo@samiti.org", "08shravanipatil@gmail.com"]);

/**
 * Standardizes date formatting to YYYY-MM-DD in Asia/Kolkata timezone (+05:30).
 */
function getKolkataDateString(date = new Date()) {
  return new Intl.DateTimeFormat("en-CA", {
    timeZone: ASIA_KOLKATA_ZONE,
    year: "numeric",
    month: "2-digit",
    day: "2-digit"
  }).format(date);
}

/**
 * Helper: Validates if caller is authenticated and has ADMIN or SUPER_ADMIN role
 * or uses an authorized executive admin email.
 */
async function verifyAdminCaller(context) {
  if (!context.auth) {
    throw new functions.https.HttpsError("unauthenticated", "Authentication required.");
  }
  const callerUid = context.auth.uid;
  const tokenEmail = (context.auth.token && context.auth.token.email)
    ? String(context.auth.token.email).trim().toLowerCase()
    : "";
  const isEmailAdmin = context.auth.token && context.auth.token.email_verified === true &&
    AUTHORIZED_ADMIN_EMAILS.has(tokenEmail);

  const userDoc = await db.collection("users").doc(callerUid).get();
  if (isEmailAdmin) {
    return {
      uid: callerUid,
      user: userDoc.exists ? userDoc.data() : { email: tokenEmail, role: "ADMIN" }
    };
  }
  if (!userDoc.exists || (userDoc.data().role !== "ADMIN" && userDoc.data().role !== "SUPER_ADMIN")) {
    throw new functions.https.HttpsError("permission-denied", "Administrator privileges required.");
  }
  return { uid: callerUid, user: userDoc.data() };
}

/**
 * Helper: Writes an immutable entry to /audit_logs collection.
 * Only callable by backend Cloud Functions using Admin SDK.
 */
async function writeAuditLog(actorUid, actorEmail, actorRole, action, targetType, targetId, description) {
  const logId = crypto.randomUUID();
  const log = {
    logId: logId,
    actorUid: actorUid || "SYSTEM",
    actorEmail: actorEmail || "system@worksync.corp",
    actorRole: actorRole || "SYSTEM",
    action: action,
    targetType: targetType,
    targetId: targetId,
    description: description,
    timestamp: admin.firestore.FieldValue.serverTimestamp()
  };
  await db.collection("audit_logs").doc(logId).set(log);
}

/**
 * 1. Callable Function: Generates dynamic QR session with 32-byte cryptographically secure token.
 * Access: Verified Admin or Super Admin only.
 */
exports.generateQRSession = functions.https.onCall(async (data, context) => {
  const { uid: callerUid } = await verifyAdminCaller(context);

  const action = data.action === "EXIT" ? "EXIT" : "ENTRY";
  const rawToken = crypto.randomBytes(32).toString("hex");
  const tokenHash = crypto.createHash("sha256").update(rawToken).digest("hex");
  const sessionId = crypto.randomUUID();

  const now = admin.firestore.Timestamp.now();
  const expiresAt = new admin.firestore.Timestamp(now.seconds + QR_VALIDITY_SECONDS, 0);

  const session = {
    sessionId: sessionId,
    action: action,
    tokenHash: tokenHash,
    createdAt: admin.firestore.FieldValue.serverTimestamp(),
    expiresAt: expiresAt,
    status: "ACTIVE",
    createdBy: callerUid,
    scannedUserIds: []
  };

  await db.collection("qr_sessions").doc(sessionId).set(session);

  return {
    sessionId: sessionId,
    rawToken: rawToken,
    action: action,
    expiresAt: expiresAt.toDate().toISOString()
  };
});

/**
 * 2. Callable Function: Instantly revokes an active QR session.
 * Access: Verified Admin or Super Admin only.
 */
exports.revokeQRSession = functions.https.onCall(async (data, context) => {
  const { uid: callerUid, user } = await verifyAdminCaller(context);
  const { sessionId } = data;

  if (!sessionId) {
    throw new functions.https.HttpsError("invalid-argument", "Session ID is required.");
  }

  const sessionRef = db.collection("qr_sessions").doc(sessionId);
  const doc = await sessionRef.get();
  if (!doc.exists) {
    throw new functions.https.HttpsError("not-found", "QR session not found.");
  }

  await sessionRef.update({
    status: "REVOKED",
    revokedAt: admin.firestore.FieldValue.serverTimestamp(),
    revokedBy: callerUid
  });

  await writeAuditLog(
    callerUid,
    user.email,
    user.role,
    "QR_SESSION_REVOKED",
    "QR_SESSION",
    sessionId,
    `Admin revoked active QR session ${sessionId}`
  );

  return { status: "REVOKED", sessionId: sessionId };
});

/**
 * 3. Callable Function: Verifies QR scan and atomically records server-side attendance.
 * Enforces:
 * - Caller must be an active intern.
 * - Constant-time SHA-256 token verification with equal buffer lengths.
 * - Non-reverting session expiration persistence.
 * - Anti-replay and anti-duplication concurrency checks.
 * - Server timestamps exclusively.
 * - Historical hourly rate snapshotting.
 * Access: Authenticated Intern only.
 */
exports.verifyAttendance = functions.https.onCall(async (data, context) => {
  if (!context.auth) {
    throw new functions.https.HttpsError("unauthenticated", "Authentication required.");
  }

  const callerUid = context.auth.uid;
  const { sessionId, rawToken, action } = data;

  if (!sessionId || !rawToken || !action) {
    throw new functions.https.HttpsError("invalid-argument", "Missing required attendance parameters (sessionId, rawToken, action).");
  }

  // Verify caller user profile and intern role
  const userDoc = await db.collection("users").doc(callerUid).get();
  if (!userDoc.exists) {
    throw new functions.https.HttpsError("not-found", "User profile not found.");
  }

  const userData = userDoc.data();
  if (userData.role !== "INTERN") {
    throw new functions.https.HttpsError("permission-denied", "Unauthorized: Only active interns may record attendance.");
  }

  const internId = userData.internId;
  if (!internId) {
    throw new functions.https.HttpsError("failed-precondition", "User has no linked intern enrollment record.");
  }

  // Verify linked intern record ownership and status
  const internDoc = await db.collection("interns").doc(internId).get();
  if (!internDoc.exists) {
    throw new functions.https.HttpsError("not-found", "Linked intern profile record not found.");
  }

  const internData = internDoc.data();
  const linkedUid = internData.authUid || internData.uid;
  if (!linkedUid || linkedUid !== callerUid) {
    throw new functions.https.HttpsError("permission-denied", "Security check failed: Intern identity mismatch.");
  }

  if (internData.status !== "ACTIVE") {
    throw new functions.https.HttpsError("permission-denied", `Intern account is not active (${internData.status || "UNKNOWN"}). Attendance denied.`);
  }

  // Historical rate: store exact rate if positive; otherwise 0.0 so anomaly is flagged
  const applicableRate = (typeof internData.hourlyRate === "number" && internData.hourlyRate > 0)
    ? internData.hourlyRate
    : 0.0;

  const sessionRef = db.collection("qr_sessions").doc(sessionId);
  const sessionDoc = await sessionRef.get();
  if (!sessionDoc.exists) {
    throw new functions.https.HttpsError("not-found", "QR session does not exist.");
  }

  const sessionData = sessionDoc.data();
  if (sessionData.status !== "ACTIVE") {
    throw new functions.https.HttpsError("failed-precondition", `QR session is no longer active (${sessionData.status}).`);
  }

  // Check expiration - persist EXPIRED status immediately outside transaction to avoid rollback
  const nowMillis = Date.now();
  if (nowMillis > sessionData.expiresAt.toMillis()) {
    await sessionRef.update({
      status: "EXPIRED",
      expiredAt: admin.firestore.FieldValue.serverTimestamp()
    });
    throw new functions.https.HttpsError("deadline-exceeded", "This QR session has expired. Please scan the newly refreshed QR code.");
  }

  // Constant-time SHA-256 token verification with equal buffer length check
  const computedHash = crypto.createHash("sha256").update(rawToken).digest("hex");
  const hashA = Buffer.from(computedHash, "hex");
  const hashB = Buffer.from(sessionData.tokenHash, "hex");
  if (hashA.length === 0 || hashA.length !== hashB.length || !crypto.timingSafeEqual(hashA, hashB)) {
    throw new functions.https.HttpsError("permission-denied", "Security check failed: Invalid or counterfeit QR token.");
  }

  // Action match check
  if (sessionData.action !== action) {
    throw new functions.https.HttpsError("invalid-argument", `Action mismatch: This QR is for ${sessionData.action}, not ${action}.`);
  }

  // Session duplicate check
  if (sessionData.scannedUserIds && sessionData.scannedUserIds.includes(internId)) {
    throw new functions.https.HttpsError("already-exists", "Duplicate scan: You have already scanned this attendance session.");
  }

  // Timezone standardization: Asia/Kolkata date
  const todayStr = getKolkataDateString();
  const attendanceDocId = `${internId}_${todayStr}`;
  const attendanceRef = db.collection("attendance").doc(attendanceDocId);

  // Execute atomic attendance transaction
  const result = await db.runTransaction(async (transaction) => {
    // Re-verify session status and anti-replay concurrently
    const freshSession = await transaction.get(sessionRef);
    if (!freshSession.exists || freshSession.data().status !== "ACTIVE") {
      throw new functions.https.HttpsError("failed-precondition", "QR session was closed or revoked during scan processing.");
    }
    const freshScanned = freshSession.data().scannedUserIds || [];
    if (freshScanned.includes(internId)) {
      throw new functions.https.HttpsError("already-exists", "Duplicate scan: You have already scanned this attendance session.");
    }

    const attDoc = await transaction.get(attendanceRef);

    if (action === "ENTRY") {
      if (attDoc.exists) {
        const currentStatus = attDoc.data().status;
        if (currentStatus === "CHECKED_IN" || currentStatus === "COMPLETED") {
          throw new functions.https.HttpsError("already-exists", `Already checked in today (${todayStr}).`);
        }
      }

      transaction.set(attendanceRef, {
        attendanceId: attendanceDocId,
        internId: internId,
        internName: userData.displayName || internData.fullName || "Intern",
        departmentId: userData.departmentId || internData.departmentName || "General",
        date: todayStr,
        checkInTime: admin.firestore.FieldValue.serverTimestamp(),
        status: "CHECKED_IN",
        applicableHourlyRate: applicableRate,
        entryQrSessionId: sessionId,
        totalMinutes: 0,
        isCorrected: false,
        createdAt: admin.firestore.FieldValue.serverTimestamp(),
        updatedAt: admin.firestore.FieldValue.serverTimestamp()
      });
    } else { // EXIT
      if (!attDoc.exists || attDoc.data().status !== "CHECKED_IN") {
        throw new functions.https.HttpsError("failed-precondition", "Cannot record exit without an active check-in today.");
      }

      const checkInTime = attDoc.data().checkInTime;
      const checkInMillis = checkInTime ? checkInTime.toMillis() : Date.now();
      const minutesWorked = Math.max(0, Math.round((Date.now() - checkInMillis) / 60000));

      transaction.update(attendanceRef, {
        checkOutTime: admin.firestore.FieldValue.serverTimestamp(),
        totalMinutes: minutesWorked,
        status: "COMPLETED",
        exitQrSessionId: sessionId,
        updatedAt: admin.firestore.FieldValue.serverTimestamp()
      });
    }

    // Append internId to scannedUserIds atomically
    transaction.update(sessionRef, {
      scannedUserIds: admin.firestore.FieldValue.arrayUnion(internId)
    });

    return {
      status: "SUCCESS",
      action: action,
      internId: internId,
      date: todayStr,
      timestamp: new Date().toISOString()
    };
  });

  await writeAuditLog(
    callerUid,
    userData.email,
    "INTERN",
    action === "ENTRY" ? "ATTENDANCE_CHECK_IN" : "ATTENDANCE_CHECK_OUT",
    "ATTENDANCE",
    attendanceDocId,
    `Intern recorded ${action} on ${todayStr} via QR session ${sessionId}`
  );

  return result;
});

/**
 * Core business logic for reviewing and handling unclosed attendance records.
 * Adheres strictly to:
 * - Preserving legitimate overnight shifts.
 * - Never modifying COMPLETED or isCorrected == true records.
 * - Introducing configurable maximum shift duration from app_settings/attendance_policy.
 * - Only auto-closing when company policy permits; otherwise flagging for Admin review.
 */
async function processMissedCheckouts(actorUid = "SYSTEM", actorEmail = "system@worksync.corp", actorRole = "SYSTEM") {
  const todayStr = getKolkataDateString();

  let maxShiftHours = 16;
  let autoClosePermitted = false; // Conservative default: flag for review unless explicitly enabled

  try {
    const policyDoc = await db.collection("app_settings").doc("attendance_policy").get();
    if (policyDoc.exists) {
      const p = policyDoc.data();
      if (typeof p.maxShiftHours === "number" && p.maxShiftHours > 0) {
        maxShiftHours = p.maxShiftHours;
      }
      if (p.autoCloseMissedCheckout === true) {
        autoClosePermitted = true;
      }
    }
  } catch (err) {
    console.warn("Could not read attendance_policy, using defaults (maxShift: 16h, autoClose: false):", err);
  }

  const maxShiftMillis = maxShiftHours * 60 * 60 * 1000;
  const nowMillis = Date.now();

  const snapshot = await db.collection("attendance")
    .where("status", "==", "CHECKED_IN")
    .get();

  if (snapshot.isEmpty) {
    return { success: true, processedCount: 0, closedCount: 0, flaggedCount: 0 };
  }

  let closedCount = 0;
  let flaggedCount = 0;
  const batches = [];
  let currentBatch = db.batch();
  let operationCount = 0;

  for (const doc of snapshot.docs) {
    const data = doc.data();

    // Invariant: Never modify COMPLETED or corrected records
    if (data.isCorrected === true || data.status === "COMPLETED") {
      continue;
    }

    const checkInTime = data.checkInTime ? data.checkInTime.toMillis() : 0;
    const elapsedMillis = checkInTime > 0 ? (nowMillis - checkInTime) : 0;
    const isPastDate = data.date < todayStr;
    const exceededMaxShift = elapsedMillis > maxShiftMillis;

    // Trigger action only if shift is from previous date or has exceeded maximum allowable shift duration
    if (isPastDate || exceededMaxShift) {
      if (autoClosePermitted) {
        currentBatch.update(doc.ref, {
          status: "MISSED_CHECKOUT",
          totalMinutes: 0,
          missedCheckoutReason: isPastDate
            ? "Unclosed shift from previous date exceeding corporate policy limits"
            : `Exceeded maximum allowable shift duration of ${maxShiftHours}h`,
          flaggedForAdminReview: true,
          updatedAt: admin.firestore.FieldValue.serverTimestamp()
        });
        closedCount++;
      } else {
        // Flag for Admin review to preserve overnight shifts
        currentBatch.update(doc.ref, {
          flaggedForAdminReview: true,
          reviewReason: isPastDate
            ? "Unclosed shift from previous date requiring Admin verification"
            : `Open shift has exceeded ${maxShiftHours} hours; verify if overnight`,
          updatedAt: admin.firestore.FieldValue.serverTimestamp()
        });
        flaggedCount++;
      }

      operationCount++;
      if (operationCount >= 400) {
        batches.push(currentBatch);
        currentBatch = db.batch();
        operationCount = 0;
      }
    }
  }

  if (operationCount > 0) {
    batches.push(currentBatch);
  }

  for (const b of batches) {
    await b.commit();
  }

  const totalProcessed = closedCount + flaggedCount;
  if (totalProcessed > 0) {
    await writeAuditLog(
      actorUid,
      actorEmail,
      actorRole,
      "MISSED_CHECKOUT_AUDIT",
      "ATTENDANCE",
      "BATCH",
      `Nightly review: ${closedCount} auto-closed as MISSED_CHECKOUT, ${flaggedCount} flagged for review (maxShift=${maxShiftHours}h, autoClose=${autoClosePermitted})`
    );
  }

  return {
    success: true,
    processedCount: totalProcessed,
    closedCount: closedCount,
    flaggedCount: flaggedCount,
    policy: { maxShiftHours, autoClosePermitted }
  };
}

/**
 * 4a. Scheduled Cloud Function: Runs nightly at 23:59 IST via Cloud Scheduler Pub/Sub.
 */
exports.scheduledAutoMarkMissedCheckout = functions.pubsub
  .schedule("59 23 * * *")
  .timeZone(ASIA_KOLKATA_ZONE)
  .onRun(async (context) => {
    return await processMissedCheckouts("SYSTEM_CRON", "cron@worksync.corp", "SYSTEM");
  });

/**
 * 4b. Callable Function: Manual Admin trigger for attendance reconciliation.
 * Access: Verified Admin or Super Admin only.
 */
exports.autoMarkMissedCheckout = functions.https.onCall(async (data, context) => {
  const { uid: callerUid, user } = await verifyAdminCaller(context);
  return await processMissedCheckouts(callerUid, user.email, user.role);
});

/**
 * 5. Callable Function: Authorized Admin Attendance Time & Rate Correction.
 * Access: Verified Admin or Super Admin only.
 */
exports.correctAttendanceAdmin = functions.https.onCall(async (data, context) => {
  const { uid: callerUid, user } = await verifyAdminCaller(context);
  const { attendanceId, checkInTimeIso, checkOutTimeIso, reason, newHourlyRate } = data;

  if (!attendanceId || !reason || !reason.trim()) {
    throw new functions.https.HttpsError("invalid-argument", "Attendance ID and mandatory correction reason are required.");
  }

  const attRef = db.collection("attendance").doc(attendanceId);
  const doc = await attRef.get();
  if (!doc.exists) {
    throw new functions.https.HttpsError("not-found", "Attendance record not found.");
  }

  const checkInDate = checkInTimeIso ? new Date(checkInTimeIso) : doc.data().checkInTime.toDate();
  const checkOutDate = checkOutTimeIso ? new Date(checkOutTimeIso) : (doc.data().checkOutTime ? doc.data().checkOutTime.toDate() : null);

  let newMinutes = 0;
  if (checkInDate && checkOutDate) {
    newMinutes = Math.max(0, Math.round((checkOutDate.getTime() - checkInDate.getTime()) / 60000));
  }

  const updates = {
    checkInTime: admin.firestore.Timestamp.fromDate(checkInDate),
    totalMinutes: newMinutes,
    status: checkOutDate ? "COMPLETED" : "CHECKED_IN",
    isCorrected: true,
    correctionReason: reason.trim(),
    correctedBy: callerUid,
    flaggedForAdminReview: false,
    correctedAt: admin.firestore.FieldValue.serverTimestamp(),
    updatedAt: admin.firestore.FieldValue.serverTimestamp()
  };

  if (checkOutDate) {
    updates.checkOutTime = admin.firestore.Timestamp.fromDate(checkOutDate);
  }

  if (typeof newHourlyRate === "number" && newHourlyRate > 0) {
    updates.applicableHourlyRate = newHourlyRate;
  }

  await attRef.update(updates);

  await writeAuditLog(
    callerUid,
    user.email,
    user.role,
    "ATTENDANCE_CORRECTED",
    "ATTENDANCE",
    attendanceId,
    `Admin corrected attendance ${attendanceId}: ${reason.trim()} (${newMinutes} mins${newHourlyRate ? `, ₹${newHourlyRate}/hr` : ""})`
  );

  return { success: true, attendanceId: attendanceId, totalMinutes: newMinutes };
});

/**
 * 6. Callable Function: Updates intern's profile hourly rate with mandatory audit trail.
 * Does not overwrite existing historical attendance records.
 * Access: Verified Admin or Super Admin only.
 */
exports.updateInternHourlyRateAdmin = functions.https.onCall(async (data, context) => {
  const { uid: callerUid, user } = await verifyAdminCaller(context);
  const { internId, newRate, reason } = data;

  if (!internId || !newRate || typeof newRate !== "number" || newRate <= 0) {
    throw new functions.https.HttpsError("invalid-argument", "Valid intern ID and positive hourly rate required.");
  }
  if (!reason || !reason.trim()) {
    throw new functions.https.HttpsError("invalid-argument", "Mandatory reason for rate change is required.");
  }

  const internRef = db.collection("interns").doc(internId);
  const doc = await internRef.get();
  if (!doc.exists) {
    throw new functions.https.HttpsError("not-found", "Intern record not found.");
  }

  const oldRate = doc.data().hourlyRate || 70.0;

  await internRef.update({
    hourlyRate: newRate,
    updatedAt: admin.firestore.FieldValue.serverTimestamp()
  });

  await writeAuditLog(
    callerUid,
    user.email,
    user.role,
    "HOURLY_RATE_CHANGED",
    "INTERN",
    internId,
    `Changed hourly rate from ₹${oldRate} to ₹${newRate}. Reason: ${reason.trim()}`
  );

  return { success: true, internId: internId, oldRate: oldRate, newRate: newRate };
});

/**
 * 7. Callable Function: Validates and Submits Intern Leave Request.
 * Enforces:
 * - YYYY-MM-DD date regex and range validation.
 * - Asia/Kolkata working day calculation excluding Sundays and company holidays.
 * - Concurrency-safe effective balance calculation:
 *   Effective Balance = Current Balance - Sum(Pending Requests)
 * - Date overlap prevention.
 * Access: Authenticated Intern only.
 */
exports.validateAndSubmitLeave = functions.https.onCall(async (data, context) => {
  if (!context.auth) {
    throw new functions.https.HttpsError("unauthenticated", "Authentication required.");
  }
  const callerUid = context.auth.uid;
  const { startDate, endDate, leaveType, reason } = data;

  if (!startDate || !endDate || !leaveType || !reason) {
    throw new functions.https.HttpsError("invalid-argument", "Missing required leave parameters.");
  }

  if (!/^\d{4}-\d{2}-\d{2}$/.test(startDate) || !/^\d{4}-\d{2}-\d{2}$/.test(endDate)) {
    throw new functions.https.HttpsError("invalid-argument", "Dates must be in YYYY-MM-DD format.");
  }

  if (startDate > endDate) {
    throw new functions.https.HttpsError("invalid-argument", "Start date cannot be after end date.");
  }

  if (!["PAID", "UNPAID", "EMERGENCY"].includes(leaveType)) {
    throw new functions.https.HttpsError("invalid-argument", "Invalid leave type. Must be PAID, UNPAID, or EMERGENCY.");
  }

  if (typeof reason !== "string" || !reason.trim()) {
    throw new functions.https.HttpsError("invalid-argument", "Leave reason cannot be empty.");
  }

  const userDoc = await db.collection("users").doc(callerUid).get();
  if (!userDoc.exists || !userDoc.data().internId) {
    throw new functions.https.HttpsError("not-found", "Linked intern profile not found.");
  }

  const internId = userDoc.data().internId;
  const internRef = db.collection("interns").doc(internId);

  // Fetch recognized company holidays
  const holidaySnap = await db.collection("holidays").get();
  const holidayDates = new Set();
  holidaySnap.forEach(h => {
    if (h.data().date) holidayDates.add(h.data().date);
  });

  // Calculate working days strictly in UTC day math to prevent timezone drift
  const [sYear, sMonth, sDay] = startDate.split("-").map(Number);
  const [eYear, eMonth, eDay] = endDate.split("-").map(Number);
  let currentD = new Date(Date.UTC(sYear, sMonth - 1, sDay));
  const endD = new Date(Date.UTC(eYear, eMonth - 1, eDay));
  let workingDays = 0;

  while (currentD <= endD) {
    const dayOfWeek = currentD.getUTCDay(); // 0 is Sunday
    const dStr = currentD.toISOString().slice(0, 10);
    if (dayOfWeek !== 0 && !holidayDates.has(dStr)) {
      workingDays++;
    }
    currentD.setUTCDate(currentD.getUTCDate() + 1);
  }

  if (workingDays <= 0) {
    throw new functions.https.HttpsError("invalid-argument", "Selected date range contains no working days (all Sundays or company holidays).");
  }

  // Execute inside transaction for concurrency safety
  return await db.runTransaction(async (transaction) => {
    const freshInternDoc = await transaction.get(internRef);
    if (!freshInternDoc.exists) {
      throw new functions.https.HttpsError("not-found", "Intern record not found.");
    }
    const internData = freshInternDoc.data();

    // Query pending leaves to calculate reserved balance
    const pendingSnap = await db.collection("leave_requests")
      .where("internId", "==", internId)
      .where("leaveStatus", "==", "PENDING")
      .where("leaveType", "==", leaveType)
      .get();

    let pendingDays = 0;
    pendingSnap.forEach(doc => {
      pendingDays += (doc.data().totalDays || 0);
    });

    if (leaveType === "PAID") {
      const currentBalance = internData.paidLeaveBalance || 0;
      const effectiveBalance = currentBalance - pendingDays;
      if (effectiveBalance < workingDays) {
        throw new functions.https.HttpsError(
          "failed-precondition",
          `Insufficient available paid leave balance. Remaining: ${currentBalance}, Pending: ${pendingDays}, Available: ${effectiveBalance}, Requested: ${workingDays}.`
        );
      }
    } else if (leaveType === "EMERGENCY") {
      const currentBalance = internData.emergencyLeaveBalance || 0;
      const effectiveBalance = currentBalance - pendingDays;
      if (effectiveBalance < workingDays) {
        throw new functions.https.HttpsError(
          "failed-precondition",
          `Insufficient available emergency leave balance. Remaining: ${currentBalance}, Pending: ${pendingDays}, Available: ${effectiveBalance}, Requested: ${workingDays}.`
        );
      }
    }

    // Overlap validation with active (PENDING or APPROVED) requests
    const activeLeavesSnap = await db.collection("leave_requests")
      .where("internId", "==", internId)
      .where("leaveStatus", "in", ["PENDING", "APPROVED"])
      .get();

    for (const doc of activeLeavesSnap.docs) {
      const ex = doc.data();
      const exStart = ex.startDateStr || (ex.startDate ? ex.startDate.toDate().toISOString().slice(0, 10) : "");
      const exEnd = ex.endDateStr || (ex.endDate ? ex.endDate.toDate().toISOString().slice(0, 10) : "");
      if (exStart && exEnd) {
        if (startDate <= exEnd && endDate >= exStart) {
          throw new functions.https.HttpsError(
            "already-exists",
            `Requested dates overlap with an existing ${ex.leaveStatus} leave (${exStart} to ${exEnd}).`
          );
        }
      }
    }

    const requestId = crypto.randomUUID();
    const leaveDoc = {
      requestId: requestId,
      internId: internId,
      internName: userDoc.data().displayName || internData.fullName || "Intern",
      leaveType: leaveType,
      startDate: admin.firestore.Timestamp.fromDate(new Date(`${startDate}T00:00:00Z`)),
      endDate: admin.firestore.Timestamp.fromDate(new Date(`${endDate}T23:59:59Z`)),
      startDateStr: startDate,
      endDateStr: endDate,
      totalDays: workingDays,
      reason: reason.trim(),
      leaveStatus: "PENDING",
      createdAt: admin.firestore.FieldValue.serverTimestamp(),
      updatedAt: admin.firestore.FieldValue.serverTimestamp()
    };

    transaction.set(db.collection("leave_requests").doc(requestId), leaveDoc);
    return { success: true, requestId: requestId, calculatedWorkingDays: workingDays };
  });
});

/**
 * 8. Callable Function: Admin Leave Approval / Rejection.
 * Atomically re-validates balance inside transaction and decrements on approval.
 * Access: Verified Admin or Super Admin only.
 */
exports.approveLeaveAdmin = functions.https.onCall(async (data, context) => {
  const { uid: callerUid, user } = await verifyAdminCaller(context);
  const { requestId, decision, remarks } = data;

  if (!requestId || !decision || (decision !== "APPROVED" && decision !== "REJECTED")) {
    throw new functions.https.HttpsError("invalid-argument", "Valid requestId and decision (APPROVED/REJECTED) required.");
  }
  if (decision === "REJECTED" && (!remarks || !remarks.trim())) {
    throw new functions.https.HttpsError("invalid-argument", "Mandatory rejection reason required.");
  }

  const leaveRef = db.collection("leave_requests").doc(requestId);

  return await db.runTransaction(async (transaction) => {
    const leaveDoc = await transaction.get(leaveRef);
    if (!leaveDoc.exists) {
      throw new functions.https.HttpsError("not-found", "Leave request not found.");
    }

    const leaveData = leaveDoc.data();
    if (leaveData.leaveStatus !== "PENDING") {
      throw new functions.https.HttpsError("failed-precondition", `Leave request is already ${leaveData.leaveStatus}.`);
    }

    const internRef = db.collection("interns").doc(leaveData.internId);
    const internDoc = await transaction.get(internRef);
    if (!internDoc.exists) {
      throw new functions.https.HttpsError("not-found", "Intern record not found.");
    }

    const internData = internDoc.data();
    const days = leaveData.totalDays || 1;

    if (decision === "APPROVED") {
      if (leaveData.leaveType === "PAID") {
        const currentBal = internData.paidLeaveBalance || 0;
        if (currentBal < days) {
          throw new functions.https.HttpsError(
            "failed-precondition",
            `Cannot approve leave: Required ${days} days, but remaining paid balance is only ${currentBal}.`
          );
        }
        transaction.update(internRef, {
          paidLeaveBalance: currentBal - days,
          updatedAt: admin.firestore.FieldValue.serverTimestamp()
        });
      } else if (leaveData.leaveType === "EMERGENCY") {
        const currentBal = internData.emergencyLeaveBalance || 0;
        if (currentBal < days) {
          throw new functions.https.HttpsError(
            "failed-precondition",
            `Cannot approve leave: Required ${days} days, but remaining emergency balance is only ${currentBal}.`
          );
        }
        transaction.update(internRef, {
          emergencyLeaveBalance: currentBal - days,
          updatedAt: admin.firestore.FieldValue.serverTimestamp()
        });
      }

      transaction.update(leaveRef, {
        leaveStatus: "APPROVED",
        reviewedBy: callerUid,
        reviewerRemarks: remarks ? remarks.trim() : "Approved by administrator",
        approvedAt: admin.firestore.FieldValue.serverTimestamp(),
        updatedAt: admin.firestore.FieldValue.serverTimestamp()
      });
    } else {
      transaction.update(leaveRef, {
        leaveStatus: "REJECTED",
        reviewedBy: callerUid,
        rejectionReason: remarks.trim(),
        rejectedAt: admin.firestore.FieldValue.serverTimestamp(),
        updatedAt: admin.firestore.FieldValue.serverTimestamp()
      });
    }

    return { success: true, requestId: requestId, decision: decision };
  });
});

/**
 * 9. Callable Function: Batch Monthly Payroll Generation.
 * Strictly calculates payment from verified attendance records honoring historical applicableHourlyRate.
 * Zero monetary compensation and zero payable hours for approved leaves.
 * Flags missing or invalid rates as PENDING_ADMIN_REVIEW with affected record IDs.
 * Locks finalized (APPROVED/PAID) statements. Chunks batches at 400 writes.
 * Access: Verified Admin or Super Admin only.
 */
exports.generateMonthlyPayrollBatch = functions.https.onCall(async (data, context) => {
  const { uid: callerUid, user } = await verifyAdminCaller(context);
  const { year, month } = data;

  if (!year || !month || month < 1 || month > 12) {
    throw new functions.https.HttpsError("invalid-argument", "Valid year and month (1-12) required.");
  }

  const monthStr = `${year}-${String(month).padStart(2, "0")}`;

  const internsSnap = await db.collection("interns").where("status", "==", "ACTIVE").get();
  if (internsSnap.isEmpty) {
    return { success: true, generatedCount: 0, message: "No active interns found." };
  }

  // Fetch only COMPLETED attendance for the month
  const startDay = `${monthStr}-01`;
  const endDay = `${monthStr}-31`;
  const attSnap = await db.collection("attendance")
    .where("date", ">=", startDay)
    .where("date", "<=", endDay)
    .where("status", "==", "COMPLETED")
    .get();

  const attMap = new Map();
  attSnap.forEach(doc => {
    const d = doc.data();
    if (!attMap.has(d.internId)) attMap.set(d.internId, []);
    attMap.get(d.internId).push(d);
  });

  const batches = [];
  let currentBatch = db.batch();
  let operationCount = 0;
  let generatedCount = 0;
  let anomalyCount = 0;

  for (const internDoc of internsSnap.docs) {
    const intern = internDoc.data();
    const internId = intern.internId || internDoc.id;
    const payrollId = `${internId}_${year}_${String(month).padStart(2, "0")}`;
    const payrollRef = db.collection("payroll").doc(payrollId);

    // Lock check: Never overwrite finalized payroll records
    const existingDoc = await payrollRef.get();
    if (existingDoc.exists) {
      const existingStatus = existingDoc.data().payrollStatus;
      if (existingStatus === "APPROVED" || existingStatus === "PAID") {
        continue;
      }
    }

    const records = attMap.get(internId) || [];
    let totalMinutes = 0;
    let attendanceDays = 0;
    let grossEarnings = 0.0;
    const anomalousAttendanceIds = [];

    for (const rec of records) {
      if (rec.totalMinutes > 0) {
        totalMinutes += rec.totalMinutes;
        attendanceDays++;

        // Historical hourly rate validation
        if (typeof rec.applicableHourlyRate !== "number" || rec.applicableHourlyRate <= 0) {
          anomalousAttendanceIds.push(rec.attendanceId || `${internId}_${rec.date}`);
        } else {
          grossEarnings += (rec.totalMinutes / 60.0) * rec.applicableHourlyRate;
        }
      }
    }

    const totalHours = Math.round((totalMinutes / 60.0) * 100) / 100;
    grossEarnings = Math.round(grossEarnings * 100) / 100;

    const hasAnomalies = anomalousAttendanceIds.length > 0;
    if (hasAnomalies) {
      anomalyCount++;
    }

    // Corporate rule: Approved leaves yield 0 payable hours and ₹0 allowance.
    const finalPayable = grossEarnings;

    const payrollRecord = {
      payrollId: payrollId,
      internId: internId,
      internName: intern.fullName || "Intern",
      departmentName: intern.departmentName || "General",
      month: month,
      year: year,
      totalAttendanceDays: attendanceDays,
      totalWorkingMinutes: totalMinutes,
      totalWorkingHours: totalHours,
      grossEarnings: grossEarnings,
      adjustments: 0.0,
      adjustmentReason: "",
      finalPayableAmount: finalPayable,
      payrollStatus: hasAnomalies ? "PENDING_ADMIN_REVIEW" : "DRAFT",
      paymentStatus: "UNPAID",
      hasRateAnomalies: hasAnomalies,
      rateAnomalyCount: anomalousAttendanceIds.length,
      rateAnomalyAttendanceIds: anomalousAttendanceIds,
      generatedAt: admin.firestore.FieldValue.serverTimestamp(),
      generatedBy: callerUid
    };

    currentBatch.set(payrollRef, payrollRecord);
    generatedCount++;
    operationCount++;

    if (operationCount >= 400) {
      batches.push(currentBatch);
      currentBatch = db.batch();
      operationCount = 0;
    }
  }

  if (operationCount > 0) {
    batches.push(currentBatch);
  }

  for (const b of batches) {
    await b.commit();
  }

  if (generatedCount > 0) {
    await writeAuditLog(
      callerUid,
      user.email,
      user.role,
      "PAYROLL_BATCH_GENERATED",
      "PAYROLL",
      monthStr,
      `Generated payroll statements for ${generatedCount} interns for ${monthStr} (${anomalyCount} flagged for review)`
    );
  }

  return {
    success: true,
    generatedCount: generatedCount,
    anomalyStatementsCount: anomalyCount,
    month: monthStr
  };
});

/**
 * 10. Callable Function: Finalize Payroll & Payment Settlement.
 * Locks records against modification, enforces valid state machine transitions,
 * and prevents finalization of records with unresolved rate anomalies.
 * Access: Verified Admin or Super Admin only.
 */
exports.finalizePayroll = functions.https.onCall(async (data, context) => {
  const { uid: callerUid, user } = await verifyAdminCaller(context);
  const { payrollId, status, paymentReference } = data;

  if (!payrollId || !status || (status !== "APPROVED" && status !== "PAID")) {
    throw new functions.https.HttpsError("invalid-argument", "Valid payrollId and status (APPROVED or PAID) required.");
  }

  const payrollRef = db.collection("payroll").doc(payrollId);
  const doc = await payrollRef.get();
  if (!doc.exists) {
    throw new functions.https.HttpsError("not-found", "Payroll record not found.");
  }

  const pData = doc.data();

  // Prevent finalization of records with unresolved rate anomalies
  if (pData.hasRateAnomalies === true || pData.payrollStatus === "PENDING_ADMIN_REVIEW") {
    throw new functions.https.HttpsError(
      "failed-precondition",
      `Cannot finalize payroll ${payrollId}: Statement has ${pData.rateAnomalyCount || 0} unresolved hourly rate anomalies. Admin must review and resolve before finalization.`
    );
  }

  // Prevent modification of already PAID statements
  if (pData.payrollStatus === "PAID") {
    throw new functions.https.HttpsError("failed-precondition", "Payroll record is already finalized and paid.");
  }

  // State machine transition validation
  if (status === "APPROVED") {
    if (pData.payrollStatus !== "DRAFT" && pData.payrollStatus !== "ADJUSTED") {
      throw new functions.https.HttpsError(
        "failed-precondition",
        `Invalid status transition: Cannot approve payroll currently in '${pData.payrollStatus}'. Expected DRAFT or ADJUSTED.`
      );
    }
  } else if (status === "PAID") {
    if (pData.payrollStatus !== "APPROVED") {
      throw new functions.https.HttpsError(
        "failed-precondition",
        `Invalid status transition: Cannot disburse payment for unapproved payroll (Current: '${pData.payrollStatus}'). Must be APPROVED first.`
      );
    }
  }

  const updates = {
    payrollStatus: status,
    updatedAt: admin.firestore.FieldValue.serverTimestamp()
  };

  if (status === "APPROVED") {
    updates.approvedBy = callerUid;
    updates.approvedAt = admin.firestore.FieldValue.serverTimestamp();
  } else if (status === "PAID") {
    updates.paymentStatus = "PAID";
    updates.paidBy = callerUid;
    updates.paymentDate = admin.firestore.FieldValue.serverTimestamp();
    updates.paymentReference = paymentReference ? paymentReference.trim() : "DIRECT_BANK_TRANSFER";
  }

  await payrollRef.update(updates);

  await writeAuditLog(
    callerUid,
    user.email,
    user.role,
    status === "PAID" ? "PAYMENT_SETTLED" : "PAYROLL_APPROVED",
    "PAYROLL",
    payrollId,
    `Admin finalized payroll ${payrollId} as ${status}`
  );

  return { success: true, payrollId: payrollId, status: status };
});

/**
 * 11. Callable Function: Cancels a pending leave request.
 * Access: Authenticated owning intern.
 */
exports.cancelLeave = functions.https.onCall(async (data, context) => {
  if (!context.auth) {
    throw new functions.https.HttpsError("unauthenticated", "Authentication required.");
  }
  const callerUid = context.auth.uid;
  const { requestId } = data;

  if (!requestId) {
    throw new functions.https.HttpsError("invalid-argument", "Leave requestId is required.");
  }

  const leaveRef = db.collection("leave_requests").doc(requestId);
  const doc = await leaveRef.get();
  if (!doc.exists) {
    throw new functions.https.HttpsError("not-found", "Leave request not found.");
  }

  const userDoc = await db.collection("users").doc(callerUid).get();
  const internId = (userDoc.exists && userDoc.data().internId) ? userDoc.data().internId : null;

  if (!internId || doc.data().internId !== internId) {
    throw new functions.https.HttpsError("permission-denied", "Unauthorized: You can only cancel your own leave requests.");
  }

  if (doc.data().leaveStatus !== "PENDING") {
    throw new functions.https.HttpsError("failed-precondition", `Only PENDING leave requests can be cancelled (current: ${doc.data().leaveStatus}).`);
  }

  await leaveRef.update({
    leaveStatus: "CANCELLED",
    cancelledAt: admin.firestore.FieldValue.serverTimestamp(),
    updatedAt: admin.firestore.FieldValue.serverTimestamp()
  });

  return { success: true, requestId: requestId, status: "CANCELLED" };
});

/**
 * 12. Callable Function: Admin Payroll Adjustment (Bonus or Deduction).
 * Enforces:
 * - Verified Admin / Super Admin role from backend token/user profile.
 * - Non-empty mandatory adjustment reason.
 * - Previous vs new amount tracking (previousAdjustments, previousFinalPayableAmount).
 * - Complete lockout on already PAID payroll records.
 * - Admin authorization strictly verified.
 * - Finite numeric validation (rejects NaN, Infinity, -Infinity).
 * - Enforcement of configurable company adjustment limits from /app_settings/payroll_policy.
 * - Mandatory descriptive reason with at least 5 non-whitespace characters.
 * - Permanent lockout on paid / disbursed payroll statements (PAID).
 * - Rejection of adjustments if payroll has unresolved rate anomalies (PENDING_ADMIN_REVIEW).
 * - Structured audit trail with before/after delta.
 * Access: Verified Admin or Super Admin only.
 */
exports.applyPayrollAdjustmentAdmin = functions.https.onCall(async (data, context) => {
  const { uid: callerUid, user } = await verifyAdminCaller(context);
  const { payrollId, adjustmentAmount, reason } = data;

  if (!payrollId || typeof payrollId !== "string" || !payrollId.trim()) {
    throw new functions.https.HttpsError("invalid-argument", "Valid string payrollId is required.");
  }

  if (typeof adjustmentAmount !== "number" || !Number.isFinite(adjustmentAmount)) {
    throw new functions.https.HttpsError("invalid-argument", "Adjustment amount must be a valid, finite numeric value.");
  }

  if (!reason || typeof reason !== "string" || reason.trim().length < 5) {
    throw new functions.https.HttpsError(
      "invalid-argument",
      "Mandatory adjustment reason is required and must contain at least 5 non-whitespace characters."
    );
  }

  // Fail-Closed Policy: Retrieve and enforce approved company adjustment limit from /app_settings/payroll_policy
  let policyDoc;
  try {
    policyDoc = await db.collection("app_settings").doc("payroll_policy").get();
  } catch (err) {
    console.error("Failed to read /app_settings/payroll_policy:", err);
    throw new functions.https.HttpsError(
      "internal",
      `System error: Unable to verify company payroll adjustment policy. Details: ${err.message || err}`
    );
  }

  if (!policyDoc || !policyDoc.exists) {
    throw new functions.https.HttpsError(
      "failed-precondition",
      "Operation rejected (Fail-Closed): Company payroll policy document '/app_settings/payroll_policy' does not exist. Adjustments cannot be processed without an approved policy."
    );
  }

  const policyData = policyDoc.data() || {};
  const maxAdjustmentLimit = policyData.maxAdjustmentLimit;

  if (
    typeof maxAdjustmentLimit !== "number" ||
    !Number.isFinite(maxAdjustmentLimit) ||
    maxAdjustmentLimit <= 0
  ) {
    throw new functions.https.HttpsError(
      "failed-precondition",
      "Operation rejected (Fail-Closed): Invalid company adjustment limit in '/app_settings/payroll_policy'. 'maxAdjustmentLimit' must be a finite positive number greater than 0."
    );
  }

  if (Math.abs(adjustmentAmount) > maxAdjustmentLimit) {
    throw new functions.https.HttpsError(
      "invalid-argument",
      `Adjustment amount ₹${adjustmentAmount} exceeds the approved company limit of ±₹${maxAdjustmentLimit}.`
    );
  }

  const payrollRef = db.collection("payroll").doc(payrollId.trim());
  const doc = await payrollRef.get();
  if (!doc.exists) {
    throw new functions.https.HttpsError("not-found", "Payroll record not found.");
  }

  const pData = doc.data();

  // Invariant 1: Lockout on settled / paid payroll
  if (pData.payrollStatus === "PAID") {
    throw new functions.https.HttpsError("failed-precondition", "Security violation: Cannot adjust an already paid and disbursed payroll statement.");
  }

  // Invariant 2: Lockout on statements with unresolved rate anomalies
  if (pData.hasRateAnomalies === true || pData.payrollStatus === "PENDING_ADMIN_REVIEW") {
    throw new functions.https.HttpsError(
      "failed-precondition",
      `Cannot adjust payroll ${payrollId}: Statement has ${pData.rateAnomalyCount || 0} unresolved hourly rate anomalies. Admin must resolve rate anomalies first.`
    );
  }

  const previousAdjustments = pData.adjustments || 0.0;
  const previousFinalPayable = pData.finalPayableAmount || pData.grossEarnings || 0.0;
  const grossEarnings = pData.grossEarnings || 0.0;
  const newFinalPayable = Math.max(0, Math.round((grossEarnings + adjustmentAmount) * 100) / 100);

  const updates = {
    adjustments: adjustmentAmount,
    previousAdjustments: previousAdjustments,
    adjustmentReason: reason.trim(),
    finalPayableAmount: newFinalPayable,
    previousFinalPayableAmount: previousFinalPayable,
    payrollStatus: "ADJUSTED",
    adjustedBy: callerUid,
    adjustedAt: admin.firestore.FieldValue.serverTimestamp(),
    updatedAt: admin.firestore.FieldValue.serverTimestamp()
  };

  await payrollRef.update(updates);

  await writeAuditLog(
    callerUid,
    user.email,
    user.role,
    "PAYROLL_ADJUSTED",
    "PAYROLL",
    payrollId.trim(),
    `Admin adjusted payroll ${payrollId.trim()}: adjustments ₹${previousAdjustments} -> ₹${adjustmentAmount}, payable ₹${previousFinalPayable} -> ₹${newFinalPayable}. Reason: ${reason.trim()}`
  );

  return {
    success: true,
    payrollId: payrollId.trim(),
    previousAdjustments: previousAdjustments,
    newAdjustments: adjustmentAmount,
    previousFinalPayable: previousFinalPayable,
    finalPayableAmount: newFinalPayable
  };
});

/**
 * 13. Callable Function: Trusted First-Time Intern Account Linkage.
 * Guarantees that an authenticated user can ONLY claim the pre-enrolled intern
 * record matching their cryptographically verified Google Auth email token.
 * Prevents enumeration, account hijacking, provider spoofing, or claiming another intern's enrollment.
 * Access: Authenticated user via Google Sign-In with verified email.
 */
exports.linkInternAccount = functions.https.onCall(async (data, context) => {
  if (!context.auth) {
    throw new functions.https.HttpsError("unauthenticated", "Authentication required.");
  }

  // 1. Enforce Google Sign-In provider only
  const signInProvider = context.auth.token.firebase && context.auth.token.firebase.sign_in_provider;
  if (signInProvider !== "google.com") {
    throw new functions.https.HttpsError(
      "permission-denied",
      `Access Denied: Authentication provider '${signInProvider || "unknown"}' is not permitted. Only Google Sign-In (google.com) is accepted.`
    );
  }

  // 2. Explicitly require verified email address
  if (context.auth.token.email_verified !== true) {
    throw new functions.https.HttpsError(
      "failed-precondition",
      "Access Denied: Authenticated Google email address must be verified."
    );
  }

  const callerUid = context.auth.uid;
  const callerEmail = context.auth.token.email;

  if (!callerEmail || !callerEmail.trim()) {
    throw new functions.https.HttpsError("failed-precondition", "Authenticated account must have a valid email address.");
  }

  const normalizedEmail = callerEmail.trim().toLowerCase();

  // 3. Query interns collection using limit(2) to detect duplicate enrollment anomalies
  const internQuery = await db.collection("interns")
    .where("email", "==", normalizedEmail)
    .limit(2)
    .get();

  if (internQuery.isEmpty) {
    throw new functions.https.HttpsError(
      "permission-denied",
      `Access Denied: The email '${callerEmail}' is not registered as an enrolled intern in WorkSync. Please contact your company HR.`
    );
  }

  if (internQuery.size > 1) {
    throw new functions.https.HttpsError(
      "failed-precondition",
      `Security/Data integrity error: Multiple (${internQuery.size}) enrollment records found for email '${callerEmail}'. Account linking denied. Please contact HR to resolve duplicate enrollment records.`
    );
  }

  const internDoc = internQuery.docs[0];
  const internId = internDoc.id;
  const internData = internDoc.data();

  if (internData.status !== "ACTIVE") {
    throw new functions.https.HttpsError(
      "permission-denied",
      `Enrollment record is inactive (${internData.status || "INACTIVE"}). Account linking denied.`
    );
  }

  // Check if this intern enrollment record is already linked to another UID
  const existingLinkedUid = internData.uid || internData.authUid;
  if (existingLinkedUid && existingLinkedUid !== callerUid) {
    throw new functions.https.HttpsError(
      "already-exists",
      "Security violation: This intern enrollment record is already claimed by another user account. Contact administrator."
    );
  }

  // Atomic transaction to link intern record and initialize user profile
  const userRef = db.collection("users").doc(callerUid);
  const internRef = internDoc.ref;

  await db.runTransaction(async (transaction) => {
    const freshIntern = await transaction.get(internRef);
    const freshData = freshIntern.data();
    const freshLinked = freshData.uid || freshData.authUid;
    if (freshLinked && freshLinked !== callerUid) {
      throw new functions.https.HttpsError("already-exists", "This enrollment record has already been claimed.");
    }

    // Update intern document with linked UID
    transaction.update(internRef, {
      uid: callerUid,
      authUid: callerUid,
      linkedAt: admin.firestore.FieldValue.serverTimestamp(),
      updatedAt: admin.firestore.FieldValue.serverTimestamp()
    });

    // Provision or update user document
    transaction.set(userRef, {
      uid: callerUid,
      email: normalizedEmail,
      displayName: context.auth.token.name || internData.fullName || "Intern",
      photoUrl: context.auth.token.picture || "",
      role: "INTERN",
      internId: internId,
      departmentId: internData.departmentId || internData.departmentName || "General",
      isActive: true,
      createdAt: admin.firestore.FieldValue.serverTimestamp(),
      updatedAt: admin.firestore.FieldValue.serverTimestamp(),
      lastLoginAt: admin.firestore.FieldValue.serverTimestamp()
    }, { merge: true });
  });

  await writeAuditLog(
    callerUid,
    normalizedEmail,
    "INTERN",
    "INTERN_ACCOUNT_LINKED",
    "INTERN",
    internId,
    `Intern securely linked Google Auth account (${normalizedEmail}) to enrollment record ${internId}`
  );

  return {
    success: true,
    internId: internId,
    role: "INTERN",
    displayName: internData.fullName
  };
});

