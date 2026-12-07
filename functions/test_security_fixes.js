const assert = require("assert");
const Module = require("module");

// 1. Setup Mock Firebase SDKs before requiring functions/index.js
class HttpsError extends Error {
  constructor(code, message) {
    super(message);
    this.code = code;
  }
}

const mockFunctions = {
  https: {
    HttpsError: HttpsError,
    onCall: (handler) => {
      const fn = (data, context) => handler(data, context);
      fn.run = handler;
      return fn;
    }
  },
  pubsub: {
    schedule: () => ({
      timeZone: () => ({
        onRun: (handler) => handler
      })
    })
  }
};

// Configurable mock database state
let mockCollections = {};
let mockReadErrors = {};

const mockFirestore = {
  collection: (colName) => ({
    doc: (docId) => {
      const docObj = {
        id: docId,
        collection: colName,
        get: async () => {
          if (mockReadErrors[`${colName}/${docId}`]) {
            throw mockReadErrors[`${colName}/${docId}`];
          }
          const col = mockCollections[colName] || {};
          const data = col[docId];
          return {
            exists: data !== undefined,
            id: docId,
            data: () => (data ? JSON.parse(JSON.stringify(data)) : undefined),
            ref: docObj
          };
        },
        set: async (data, options) => {
          if (!mockCollections[colName]) mockCollections[colName] = {};
          if (options && options.merge) {
            mockCollections[colName][docId] = { ...(mockCollections[colName][docId] || {}), ...data };
          } else {
            mockCollections[colName][docId] = data;
          }
        },
        update: async (updates) => {
          if (!mockCollections[colName]) mockCollections[colName] = {};
          mockCollections[colName][docId] = { ...(mockCollections[colName][docId] || {}), ...updates };
        }
      };
      docObj.ref = docObj;
      return docObj;
    },
    where: (field, op, val) => ({
      limit: (n) => ({
        get: async () => {
          const col = mockCollections[colName] || {};
          const matches = [];
          for (const [id, item] of Object.entries(col)) {
            if (op === "==" && item[field] === val) {
              matches.push({
                id: id,
                data: () => JSON.parse(JSON.stringify(item)),
                ref: { id: id, collection: colName }
              });
            }
            if (matches.length >= n) break;
          }
          return {
            empty: matches.length === 0,
            isEmpty: matches.length === 0,
            size: matches.length,
            docs: matches
          };
        }
      })
    })
  }),
  runTransaction: async (updateFunction) => {
    const transaction = {
      get: async (ref) => {
        const col = mockCollections[ref.collection] || {};
        const data = col[ref.id];
        return {
          exists: data !== undefined,
          id: ref.id,
          data: () => (data ? JSON.parse(JSON.stringify(data)) : undefined)
        };
      },
      update: (ref, updates) => {
        if (!mockCollections[ref.collection]) mockCollections[ref.collection] = {};
        mockCollections[ref.collection][ref.id] = { ...(mockCollections[ref.collection][ref.id] || {}), ...updates };
      },
      set: (ref, data, options) => {
        if (!mockCollections[ref.collection]) mockCollections[ref.collection] = {};
        if (options && options.merge) {
          mockCollections[ref.collection][ref.id] = { ...(mockCollections[ref.collection][ref.id] || {}), ...data };
        } else {
          mockCollections[ref.collection][ref.id] = data;
        }
      }
    };
    return await updateFunction(transaction);
  }
};

const mockAdmin = {
  initializeApp: () => {},
  firestore: Object.assign(() => mockFirestore, {
    Timestamp: {
      now: () => ({ seconds: Math.floor(Date.now() / 1000) })
    },
    FieldValue: {
      serverTimestamp: () => new Date().toISOString()
    }
  })
};

// Intercept requires
const originalRequire = Module.prototype.require;
Module.prototype.require = function (id) {
  if (id === "firebase-admin") return mockAdmin;
  if (id === "firebase-functions") return mockFunctions;
  return originalRequire.apply(this, arguments);
};

// Load functions index.js
const app = require("./index.js");

// Reset helper
function resetMockDb() {
  mockCollections = {
    users: {},
    interns: {},
    payroll: {},
    audit_logs: {},
    app_settings: {}
  };
  mockReadErrors = {};
}

// Test runner
let passedTests = 0;
let failedTests = 0;

async function runTest(testName, testFn) {
  try {
    resetMockDb();
    await testFn();
    console.log(`[PASS] ${testName}`);
    passedTests++;
  } catch (err) {
    console.error(`[FAIL] ${testName}`);
    console.error(`       Error: ${err.message}`);
    failedTests++;
  }
}

async function main() {
  console.log("=== STARTING WORKSYNC BACKEND SECURITY UNIT TESTS ===\n");

  // ----------------------------------------------------
  // TEST SUITE 1: linkInternAccount Security Tests
  // ----------------------------------------------------

  await runTest("linkInternAccount: Rejects unauthenticated caller", async () => {
    const context = { auth: null };
    await assert.rejects(
      async () => await app.linkInternAccount.run({}, context),
      (err) => err.code === "unauthenticated"
    );
  });

  await runTest("linkInternAccount: Rejects non-Google sign-in provider (e.g. password)", async () => {
    const context = {
      auth: {
        uid: "user-123",
        token: {
          email: "intern@example.com",
          email_verified: true,
          firebase: { sign_in_provider: "password" }
        }
      }
    };
    await assert.rejects(
      async () => await app.linkInternAccount.run({}, context),
      (err) => err.code === "permission-denied" && err.message.includes("google.com")
    );
  });

  await runTest("linkInternAccount: Rejects unverified email (email_verified === false)", async () => {
    const context = {
      auth: {
        uid: "user-123",
        token: {
          email: "intern@example.com",
          email_verified: false,
          firebase: { sign_in_provider: "google.com" }
        }
      }
    };
    await assert.rejects(
      async () => await app.linkInternAccount.run({}, context),
      (err) => err.code === "failed-precondition" && err.message.includes("verified")
    );
  });

  await runTest("linkInternAccount: Rejects when no matching intern enrollment exists", async () => {
    const context = {
      auth: {
        uid: "user-123",
        token: {
          email: "unknown@example.com",
          email_verified: true,
          firebase: { sign_in_provider: "google.com" }
        }
      }
    };
    await assert.rejects(
      async () => await app.linkInternAccount.run({}, context),
      (err) => err.code === "permission-denied" && err.message.includes("not registered")
    );
  });

  await runTest("linkInternAccount: Rejects when duplicate intern enrollment records exist (size > 1)", async () => {
    mockCollections.interns = {
      "intern-1": { email: "intern@example.com", fullName: "Intern One", status: "ACTIVE" },
      "intern-2": { email: "intern@example.com", fullName: "Intern Duplicate", status: "ACTIVE" }
    };
    const context = {
      auth: {
        uid: "user-123",
        token: {
          email: "intern@example.com",
          email_verified: true,
          firebase: { sign_in_provider: "google.com" }
        }
      }
    };
    await assert.rejects(
      async () => await app.linkInternAccount.run({}, context),
      (err) => err.code === "failed-precondition" && err.message.includes("Multiple (2) enrollment records")
    );
  });

  await runTest("linkInternAccount: Rejects inactive intern enrollment record", async () => {
    mockCollections.interns = {
      "intern-1": { email: "intern@example.com", fullName: "Intern One", status: "SUSPENDED" }
    };
    const context = {
      auth: {
        uid: "user-123",
        token: {
          email: "intern@example.com",
          email_verified: true,
          firebase: { sign_in_provider: "google.com" }
        }
      }
    };
    await assert.rejects(
      async () => await app.linkInternAccount.run({}, context),
      (err) => err.code === "permission-denied" && err.message.includes("inactive")
    );
  });

  await runTest("linkInternAccount: Rejects already claimed intern record", async () => {
    mockCollections.interns = {
      "intern-1": { email: "intern@example.com", fullName: "Intern One", status: "ACTIVE", uid: "other-user-999" }
    };
    const context = {
      auth: {
        uid: "user-123",
        token: {
          email: "intern@example.com",
          email_verified: true,
          firebase: { sign_in_provider: "google.com" }
        }
      }
    };
    await assert.rejects(
      async () => await app.linkInternAccount.run({}, context),
      (err) => err.code === "already-exists"
    );
  });

  await runTest("linkInternAccount: Successfully links valid Google user to active intern record", async () => {
    mockCollections.interns = {
      "intern-1": { email: "intern@example.com", fullName: "Rahul Sharma", status: "ACTIVE", departmentName: "Engineering" }
    };
    const context = {
      auth: {
        uid: "user-123",
        token: {
          email: "  Intern@Example.Com  ", // Tests email trimming & normalization
          email_verified: true,
          name: "Rahul Sharma",
          firebase: { sign_in_provider: "google.com" }
        }
      }
    };

    const result = await app.linkInternAccount.run({}, context);
    assert.strictEqual(result.success, true);
    assert.strictEqual(result.internId, "intern-1");
    assert.strictEqual(result.role, "INTERN");

    // Verify intern record was linked
    const internDoc = mockCollections.interns["intern-1"];
    assert.strictEqual(internDoc.uid, "user-123");
    assert.strictEqual(internDoc.authUid, "user-123");

    // Verify user profile provisioned
    const userDoc = mockCollections.users["user-123"];
    assert.strictEqual(userDoc.role, "INTERN");
    assert.strictEqual(userDoc.internId, "intern-1");
    assert.strictEqual(userDoc.email, "intern@example.com");
    assert.strictEqual(userDoc.isActive, true);
  });

  // ----------------------------------------------------
  // TEST SUITE 2: applyPayrollAdjustmentAdmin Security Tests
  // ----------------------------------------------------

  await runTest("applyPayrollAdjustmentAdmin: Rejects non-admin caller", async () => {
    mockCollections.users["user-regular"] = { role: "INTERN", email: "intern@corp.com" };
    const context = { auth: { uid: "user-regular" } };
    await assert.rejects(
      async () => await app.applyPayrollAdjustmentAdmin.run({ payrollId: "p1", adjustmentAmount: 500, reason: "Performance bonus" }, context),
      (err) => err.code === "permission-denied"
    );
  });

  await runTest("applyPayrollAdjustmentAdmin: Rejects NaN adjustmentAmount", async () => {
    mockCollections.users["admin-1"] = { role: "ADMIN", email: "admin@corp.com" };
    const context = { auth: { uid: "admin-1" } };
    await assert.rejects(
      async () => await app.applyPayrollAdjustmentAdmin.run({ payrollId: "p1", adjustmentAmount: NaN, reason: "Valid reason text" }, context),
      (err) => err.code === "invalid-argument" && err.message.includes("finite numeric")
    );
  });

  await runTest("applyPayrollAdjustmentAdmin: Rejects Infinity and -Infinity adjustmentAmount", async () => {
    mockCollections.users["admin-1"] = { role: "ADMIN", email: "admin@corp.com" };
    const context = { auth: { uid: "admin-1" } };
    await assert.rejects(
      async () => await app.applyPayrollAdjustmentAdmin.run({ payrollId: "p1", adjustmentAmount: Infinity, reason: "Valid reason text" }, context),
      (err) => err.code === "invalid-argument" && err.message.includes("finite numeric")
    );
    await assert.rejects(
      async () => await app.applyPayrollAdjustmentAdmin.run({ payrollId: "p1", adjustmentAmount: -Infinity, reason: "Valid reason text" }, context),
      (err) => err.code === "invalid-argument" && err.message.includes("finite numeric")
    );
  });

  await runTest("applyPayrollAdjustmentAdmin: Rejects empty or short reason (< 5 non-whitespace chars)", async () => {
    mockCollections.users["admin-1"] = { role: "ADMIN", email: "admin@corp.com" };
    const context = { auth: { uid: "admin-1" } };
    await assert.rejects(
      async () => await app.applyPayrollAdjustmentAdmin.run({ payrollId: "p1", adjustmentAmount: 500, reason: "" }, context),
      (err) => err.code === "invalid-argument" && err.message.includes("at least 5")
    );
    await assert.rejects(
      async () => await app.applyPayrollAdjustmentAdmin.run({ payrollId: "p1", adjustmentAmount: 500, reason: "   abc   " }, context),
      (err) => err.code === "invalid-argument" && err.message.includes("at least 5")
    );
    await assert.rejects(
      async () => await app.applyPayrollAdjustmentAdmin.run({ payrollId: "p1", adjustmentAmount: 500, reason: "...." }, context),
      (err) => err.code === "invalid-argument" && err.message.includes("at least 5")
    );
  });

  // ----------------------------------------------------
  // TEST SUITE 3: Fail-Closed Company Policy Enforcement Tests
  // ----------------------------------------------------

  await runTest("applyPayrollAdjustmentAdmin: [Fail-Closed] Missing policy document: REJECT", async () => {
    mockCollections.users["admin-1"] = { role: "ADMIN", email: "admin@corp.com" };
    // Notice: mockCollections.app_settings is empty!
    const context = { auth: { uid: "admin-1" } };
    await assert.rejects(
      async () => await app.applyPayrollAdjustmentAdmin.run({ payrollId: "p1", adjustmentAmount: 500, reason: "Valid reason text" }, context),
      (err) => err.code === "failed-precondition" && err.message.includes("does not exist")
    );
  });

  await runTest("applyPayrollAdjustmentAdmin: [Fail-Closed] Missing maxAdjustmentLimit: REJECT", async () => {
    mockCollections.users["admin-1"] = { role: "ADMIN", email: "admin@corp.com" };
    mockCollections.app_settings["payroll_policy"] = { note: "Policy without limit field" };
    const context = { auth: { uid: "admin-1" } };
    await assert.rejects(
      async () => await app.applyPayrollAdjustmentAdmin.run({ payrollId: "p1", adjustmentAmount: 500, reason: "Valid reason text" }, context),
      (err) => err.code === "failed-precondition" && err.message.includes("Invalid company adjustment limit")
    );
  });

  await runTest("applyPayrollAdjustmentAdmin: [Fail-Closed] Zero limit: REJECT", async () => {
    mockCollections.users["admin-1"] = { role: "ADMIN", email: "admin@corp.com" };
    mockCollections.app_settings["payroll_policy"] = { maxAdjustmentLimit: 0 };
    const context = { auth: { uid: "admin-1" } };
    await assert.rejects(
      async () => await app.applyPayrollAdjustmentAdmin.run({ payrollId: "p1", adjustmentAmount: 500, reason: "Valid reason text" }, context),
      (err) => err.code === "failed-precondition" && err.message.includes("Invalid company adjustment limit")
    );
  });

  await runTest("applyPayrollAdjustmentAdmin: [Fail-Closed] Negative limit: REJECT", async () => {
    mockCollections.users["admin-1"] = { role: "ADMIN", email: "admin@corp.com" };
    mockCollections.app_settings["payroll_policy"] = { maxAdjustmentLimit: -1000 };
    const context = { auth: { uid: "admin-1" } };
    await assert.rejects(
      async () => await app.applyPayrollAdjustmentAdmin.run({ payrollId: "p1", adjustmentAmount: 500, reason: "Valid reason text" }, context),
      (err) => err.code === "failed-precondition" && err.message.includes("Invalid company adjustment limit")
    );
  });

  await runTest("applyPayrollAdjustmentAdmin: [Fail-Closed] NaN limit: REJECT", async () => {
    mockCollections.users["admin-1"] = { role: "ADMIN", email: "admin@corp.com" };
    mockCollections.app_settings["payroll_policy"] = { maxAdjustmentLimit: NaN };
    const context = { auth: { uid: "admin-1" } };
    await assert.rejects(
      async () => await app.applyPayrollAdjustmentAdmin.run({ payrollId: "p1", adjustmentAmount: 500, reason: "Valid reason text" }, context),
      (err) => err.code === "failed-precondition" && err.message.includes("Invalid company adjustment limit")
    );
  });

  await runTest("applyPayrollAdjustmentAdmin: [Fail-Closed] Infinity limit: REJECT", async () => {
    mockCollections.users["admin-1"] = { role: "ADMIN", email: "admin@corp.com" };
    mockCollections.app_settings["payroll_policy"] = { maxAdjustmentLimit: Infinity };
    const context = { auth: { uid: "admin-1" } };
    await assert.rejects(
      async () => await app.applyPayrollAdjustmentAdmin.run({ payrollId: "p1", adjustmentAmount: 500, reason: "Valid reason text" }, context),
      (err) => err.code === "failed-precondition" && err.message.includes("Invalid company adjustment limit")
    );
  });

  await runTest("applyPayrollAdjustmentAdmin: [Fail-Closed] Firestore policy read failure: REJECT", async () => {
    mockCollections.users["admin-1"] = { role: "ADMIN", email: "admin@corp.com" };
    mockReadErrors["app_settings/payroll_policy"] = new Error("Firestore read connection timed out.");
    const context = { auth: { uid: "admin-1" } };
    await assert.rejects(
      async () => await app.applyPayrollAdjustmentAdmin.run({ payrollId: "p1", adjustmentAmount: 500, reason: "Valid reason text" }, context),
      (err) => err.code === "internal" && err.message.includes("Unable to verify company payroll adjustment policy")
    );
  });

  await runTest("applyPayrollAdjustmentAdmin: [Fail-Closed] Adjustment exceeding limit: REJECT", async () => {
    mockCollections.users["admin-1"] = { role: "ADMIN", email: "admin@corp.com" };
    mockCollections.app_settings["payroll_policy"] = { maxAdjustmentLimit: 5000 };
    mockCollections.payroll["p1"] = {
      payrollStatus: "GENERATED",
      grossEarnings: 15000,
      adjustments: 0
    };
    const context = { auth: { uid: "admin-1" } };
    await assert.rejects(
      async () => await app.applyPayrollAdjustmentAdmin.run({ payrollId: "p1", adjustmentAmount: 6000, reason: "Bonus exceeding 5000" }, context),
      (err) => err.code === "invalid-argument" && err.message.includes("exceeds the approved company limit")
    );
  });

  await runTest("applyPayrollAdjustmentAdmin: Rejects adjustment on PAID payroll statement", async () => {
    mockCollections.users["admin-1"] = { role: "ADMIN", email: "admin@corp.com" };
    mockCollections.app_settings["payroll_policy"] = { maxAdjustmentLimit: 10000 };
    mockCollections.payroll["p-paid"] = {
      payrollStatus: "PAID",
      grossEarnings: 12000,
      finalPayableAmount: 12000
    };
    const context = { auth: { uid: "admin-1" } };
    await assert.rejects(
      async () => await app.applyPayrollAdjustmentAdmin.run({ payrollId: "p-paid", adjustmentAmount: 500, reason: "Retroactive correction" }, context),
      (err) => err.code === "failed-precondition" && err.message.includes("disbursed")
    );
  });

  await runTest("applyPayrollAdjustmentAdmin: Rejects adjustment when statement has unresolved rate anomalies", async () => {
    mockCollections.users["admin-1"] = { role: "ADMIN", email: "admin@corp.com" };
    mockCollections.app_settings["payroll_policy"] = { maxAdjustmentLimit: 10000 };
    mockCollections.payroll["p-anomaly"] = {
      payrollStatus: "PENDING_ADMIN_REVIEW",
      hasRateAnomalies: true,
      rateAnomalyCount: 2,
      grossEarnings: 8000
    };
    const context = { auth: { uid: "admin-1" } };
    await assert.rejects(
      async () => await app.applyPayrollAdjustmentAdmin.run({ payrollId: "p-anomaly", adjustmentAmount: 500, reason: "Try to override" }, context),
      (err) => err.code === "failed-precondition" && err.message.includes("unresolved hourly rate anomalies")
    );
  });

  await runTest("applyPayrollAdjustmentAdmin: Valid policy and adjustment within limit: PASS", async () => {
    mockCollections.users["admin-1"] = { role: "ADMIN", email: "admin@corp.com" };
    mockCollections.app_settings["payroll_policy"] = { maxAdjustmentLimit: 10000 };
    mockCollections.payroll["p-valid"] = {
      payrollStatus: "GENERATED",
      grossEarnings: 15000,
      adjustments: 200,
      finalPayableAmount: 15200
    };
    const context = { auth: { uid: "admin-1" } };
    const result = await app.applyPayrollAdjustmentAdmin.run(
      { payrollId: "p-valid", adjustmentAmount: 1000, reason: "Outstanding project delivery bonus" },
      context
    );

    assert.strictEqual(result.success, true);
    assert.strictEqual(result.payrollId, "p-valid");
    assert.strictEqual(result.previousAdjustments, 200);
    assert.strictEqual(result.newAdjustments, 1000);
    assert.strictEqual(result.previousFinalPayable, 15200);
    assert.strictEqual(result.finalPayableAmount, 16000);

    // Verify document was updated with delta tracking
    const updatedRecord = mockCollections.payroll["p-valid"];
    assert.strictEqual(updatedRecord.adjustments, 1000);
    assert.strictEqual(updatedRecord.previousAdjustments, 200);
    assert.strictEqual(updatedRecord.finalPayableAmount, 16000);
    assert.strictEqual(updatedRecord.previousFinalPayableAmount, 15200);
    assert.strictEqual(updatedRecord.payrollStatus, "ADJUSTED");
    assert.strictEqual(updatedRecord.adjustmentReason, "Outstanding project delivery bonus");
    assert.strictEqual(updatedRecord.adjustedBy, "admin-1");
  });

  console.log(`\n=== TEST SUMMARY: ${passedTests} PASSED, ${failedTests} FAILED ===`);
  if (failedTests > 0) {
    process.exit(1);
  }
}

main().catch((err) => {
  console.error("FATAL ERROR IN TEST HARNESS:", err);
  process.exit(1);
});
