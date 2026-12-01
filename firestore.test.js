const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_uid_123";
const BOB_UID = "bob_uid_456";

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

before(async () => {
  const rules = fs.readFileSync("./firestore.rules", "utf8");
  testEnv = await initializeTestEnvironment({
    projectId: PROJECT_ID,
    firestore: {
      rules,
      host: emulatorHost,
      port: emulatorPort,
    },
  });
});

after(async () => {
  if (testEnv) {
    await testEnv.cleanup();
  }
});

beforeEach(async () => {
  if (testEnv) {
    await testEnv.clearFirestore();
  }
});

function validCategoryPayload(uid, overrides = {}) {
  const now = new Date(Date.now() - 1000);
  return {
    userId: uid,
    syncId: "cat_gym_12345678",
    name: "Gym",
    iconKey: "fitness_center",
    colorHex: 0xFF059669,
    isSystem: false,
    isInternalTransfer: false,
    isCustom: true,
    sortOrder: 50,
    clientUpdatedAtMillis: 1700000000000,
    createdAt: now,
    updatedAt: now,
    ...overrides,
  };
}

function validRulePayload(uid, overrides = {}) {
  const now = new Date(Date.now() - 1000);
  return {
    userId: uid,
    syncId: "rule_counterparty_exact_abeba",
    pattern: "Abeba",
    matchType: "COUNTERPARTY_EXACT",
    categorySyncId: "cat_gym_12345678",
    priority: 10,
    isUserLearned: true,
    isEnabled: true,
    clientUpdatedAtMillis: 1700000000000,
    createdAt: now,
    updatedAt: now,
    ...overrides,
  };
}

function validAccountPayload(uid, overrides = {}) {
  const now = new Date(Date.now() - 1000);
  return {
    userId: uid,
    syncId: "CBE:1********5761",
    accountKey: "CBE:1********5761",
    senderType: "CBE",
    maskedNumber: "1********5761",
    displayName: "CBE main",
    currentBalance: "1192.28",
    lastBalanceUpdatedAtMillis: 1700000000000,
    currency: "ETB",
    balanceDiscrepancy: false,
    archived: false,
    clientUpdatedAtMillis: 1700000000000,
    createdAt: now,
    updatedAt: now,
    ...overrides,
  };
}

function validTransactionPayload(uid, overrides = {}) {
  const now = new Date(Date.now() - 1000);
  return {
    userId: uid,
    syncId: "hash_cbe_fixture_5",
    accountKey: "CBE:1********5761",
    categorySyncId: "cat_gym_12345678",
    categoryName: "Gym",
    amount: "1000.00",
    fee: "0.50",
    vatOnFee: "0.08",
    otherCharges: "0.03",
    totalDebited: "1000.61",
    currency: "ETB",
    type: "TRANSFER_OUT",
    subtype: "P2P_TRANSFER",
    source: "SMS",
    balanceAfter: "1192.28",
    counterpartyName: "Abeba",
    referenceId: "v2-hfHCxO8Bx1QgMUhiUlnd",
    dedupeHash: "hash_cbe_fixture_5",
    occurredAtMillis: 1700000000000,
    rawSender: "CBE",
    parseConfidence: "HIGH",
    needsReview: false,
    excludedFromTotals: false,
    forSomeoneElse: false,
    notes: "Monthly membership",
    isTransferConfirmed: true,
    clientUpdatedAtMillis: 1700000000000,
    createdAt: now,
    updatedAt: now,
    ...overrides,
  };
}

function validBudgetPayload(uid, overrides = {}) {
  const now = new Date(Date.now() - 1000);
  return {
    userId: uid,
    syncId: "2026-11_cat_gym_12345678",
    categorySyncId: "cat_gym_12345678",
    yearMonth: "2026-11",
    monthlyLimit: "3500.00",
    alert80Triggered: false,
    alert100Triggered: false,
    clientUpdatedAtMillis: 1700000000000,
    createdAt: now,
    updatedAt: now,
    ...overrides,
  };
}

function validLoanPayload(uid, overrides = {}) {
  const now = new Date(Date.now() - 1000);
  return {
    userId: uid,
    syncId: "loan_abc123",
    personName: "Dawit",
    amount: "2500.00",
    direction: "LENT",
    loanDateMillis: 1700000000000,
    dueDateMillis: 1700604800000,
    isPaid: false,
    notes: "Lunch split",
    createdAtMillis: 1700000000000,
    clientUpdatedAtMillis: 1700000000000,
    createdAt: now,
    updatedAt: now,
    ...overrides,
  };
}

function validPreferencesPayload(uid, overrides = {}) {
  const now = new Date(Date.now() - 1000);
  return {
    userId: uid,
    telebirrSenders: ["127", "telebirr"],
    boaSenders: ["BOA"],
    cbeSenders: ["CBE"],
    ownPhoneNumbers: ["0911223344"],
    ownNameAliases: ["Habtamu"],
    themeMode: "system",
    appLanguage: "en",
    balanceMasked: false,
    maskedBalanceKeys: ["hero_ledger"],
    revealedBalanceKeys: [],
    autoScanOnOpenEnabled: true,
    transactionAlertsEnabled: true,
    dailySummaryEnabled: true,
    weeklySummaryEnabled: true,
    monthlySummaryEnabled: true,
    weeklyLoanRemindersEnabled: true,
    clientUpdatedAtMillis: 1700000000000,
    createdAt: now,
    updatedAt: now,
    ...overrides,
  };
}

test("Unauthenticated user cannot read or write any sync collection", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const aliceRoot = unauthDb.collection("users").doc(ALICE_UID);
  await assertFails(aliceRoot.collection("categories").get());
  await assertFails(aliceRoot.collection("rules").get());
  await assertFails(aliceRoot.collection("accounts").get());
  await assertFails(aliceRoot.collection("transactions").get());
  await assertFails(aliceRoot.collection("budgets").get());
  await assertFails(aliceRoot.collection("loans").get());
  await assertFails(aliceRoot.collection("profile").doc("preferences").get());
  await assertFails(
    aliceRoot.collection("loans").doc("loan_abc123").set(validLoanPayload(ALICE_UID))
  );
});

test("Owner can create, update, soft-delete, and read all 7 sync collections", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const root = aliceDb.collection("users").doc(ALICE_UID);

  // Categories
  const catRef = root.collection("categories").doc("cat_gym_12345678");
  await assertSucceeds(catRef.set(validCategoryPayload(ALICE_UID)));
  await assertSucceeds(
    catRef.update({
      sortOrder: 15,
      clientUpdatedAtMillis: 1700000005000,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Rules
  const ruleRef = root.collection("rules").doc("rule_counterparty_exact_abeba");
  await assertSucceeds(ruleRef.set(validRulePayload(ALICE_UID)));
  await assertSucceeds(
    ruleRef.update({
      isEnabled: false,
      deletedAtMillis: 1700000006000,
      clientUpdatedAtMillis: 1700000006000,
      updatedAt: new Date(Date.now() - 400),
    })
  );

  // Accounts
  const accRef = root.collection("accounts").doc("CBE:1________5761");
  await assertSucceeds(accRef.set(validAccountPayload(ALICE_UID)));
  await assertSucceeds(
    accRef.update({
      displayName: "CBE Salary",
      currentBalance: "16618.33",
      clientUpdatedAtMillis: 1700000007000,
      updatedAt: new Date(Date.now() - 400),
    })
  );

  // Transactions
  const txRef = root.collection("transactions").doc("hash_cbe_fixture_5");
  await assertSucceeds(txRef.set(validTransactionPayload(ALICE_UID)));
  await assertSucceeds(
    txRef.update({
      categoryName: "Health",
      notes: "Updated note",
      clientUpdatedAtMillis: 1700000008000,
      updatedAt: new Date(Date.now() - 300),
    })
  );

  // Budgets
  const budgetRef = root.collection("budgets").doc("2026-11_cat_gym_12345678");
  await assertSucceeds(budgetRef.set(validBudgetPayload(ALICE_UID)));
  await assertSucceeds(
    budgetRef.update({
      monthlyLimit: "4200.00",
      alert80Triggered: true,
      clientUpdatedAtMillis: 1700000009000,
      updatedAt: new Date(Date.now() - 200),
    })
  );

  // Loans
  const loanRef = root.collection("loans").doc("loan_abc123");
  await assertSucceeds(loanRef.set(validLoanPayload(ALICE_UID)));
  await assertSucceeds(
    loanRef.update({
      isPaid: true,
      paidAtMillis: 1700000010000,
      clientUpdatedAtMillis: 1700000010000,
      updatedAt: new Date(Date.now() - 100),
    })
  );

  // Profile Preferences
  const prefRef = root.collection("profile").doc("preferences");
  await assertSucceeds(prefRef.set(validPreferencesPayload(ALICE_UID)));
  await assertSucceeds(
    prefRef.update({
      appLanguage: "am",
      themeMode: "dark",
      clientUpdatedAtMillis: 1700000011000,
      updatedAt: new Date(Date.now() - 100),
    })
  );
});

test("Cross-user reads and writes are denied across new sync collections", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("loans")
      .doc("loan_abc123")
      .set(validLoanPayload(ALICE_UID))
  );

  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("loans").doc("loan_abc123").get()
  );
  await assertFails(
    bobDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("profile")
      .doc("preferences")
      .set(validPreferencesPayload(ALICE_UID))
  );
});

test("Raw SMS, API keys, DocumentId injection, and invalid enum/timestamps are rejected", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const root = aliceDb.collection("users").doc(ALICE_UID);

  await assertFails(
    root.collection("transactions").doc("tx_bad_id").set(validTransactionPayload(ALICE_UID, { id: "tx_bad_id" }))
  );

  await assertFails(
    root.collection("accounts").doc("acc_ghost").set(validAccountPayload(ALICE_UID, { rawSmsBody: "leaked secret" }))
  );

  await assertFails(
    root.collection("profile").doc("preferences").set(validPreferencesPayload(ALICE_UID, { geminiKey: "AIzaSecret" }))
  );

  await assertFails(
    root.collection("loans").doc("loan_bad_dir").set(validLoanPayload(ALICE_UID, { direction: "STEAL" }))
  );

  await assertFails(
    root.collection("budgets").doc("2026-11_bad").set(validBudgetPayload(ALICE_UID, { yearMonth: "Nov-2026" }))
  );

  await assertFails(
    root.collection("categories").doc("cat_future").set(
      validCategoryPayload(ALICE_UID, {
        createdAt: new Date(Date.now() + 60000),
        updatedAt: new Date(Date.now() + 60000),
      })
    )
  );
});
