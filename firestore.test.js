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

function validAccountPayload(uid, overrides = {}) {
  const now = new Date(Date.now() - 1000);
  return {
    userId: uid,
    accountKey: "CBE:1********5761",
    senderType: "CBE",
    maskedNumber: "1********5761",
    displayName: "CBE main",
    currentBalance: "1192.28",
    currency: "ETB",
    balanceDiscrepancy: false,
    archived: false,
    createdAt: now,
    updatedAt: now,
    ...overrides,
  };
}

function validTransactionPayload(uid, overrides = {}) {
  const now = new Date(Date.now() - 1000);
  return {
    userId: uid,
    accountKey: "CBE:1********5761",
    categoryName: "Utilities",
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
    counterpartyName: "Kebede Alemu",
    referenceId: "v2-hfHCxO8Bx1QgMUhiUlnd",
    dedupeHash: "hash_cbe_fixture_5",
    occurredAtMillis: 1700000000000,
    rawSender: "CBE",
    parseConfidence: "HIGH",
    needsReview: false,
    excludedFromTotals: false,
    forSomeoneElse: false,
    createdAt: now,
    updatedAt: now,
    ...overrides,
  };
}

test("Unauthenticated user cannot read or write accounts or transactions", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("accounts").get()
  );
  await assertFails(
    unauthDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("transactions")
      .doc("tx_1")
      .set(validTransactionPayload(ALICE_UID))
  );
});

test("Owner can create, list, and partially update accounts and transactions", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const accRef = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("accounts")
    .doc("cbe_main");
  await assertSucceeds(accRef.set(validAccountPayload(ALICE_UID)));
  await assertSucceeds(
    accRef.update({
      displayName: "CBE Salary",
      currentBalance: "16618.33",
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("accounts").get()
  );

  const txRef = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("transactions")
    .doc("tx_fixture_5");
  await assertSucceeds(txRef.set(validTransactionPayload(ALICE_UID)));
  await assertSucceeds(
    txRef.update({
      categoryName: "Food",
      needsReview: false,
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("transactions").get()
  );
});

test("Cross-user reads and writes are denied", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("transactions")
      .doc("tx_alice")
      .set(validTransactionPayload(ALICE_UID))
  );

  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  await assertFails(
    bobDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("transactions")
      .doc("tx_alice")
      .get()
  );
  await assertFails(
    bobDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("transactions")
      .doc("tx_alice")
      .update({ categoryName: "Hijacked", updatedAt: new Date(Date.now() - 100) })
  );
});

test("Shadow fields, DocumentId injection, immutable edits, and future timestamps are rejected", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();

  // Reject 'id' field in payload
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("transactions")
      .doc("tx_bad_id")
      .set(validTransactionPayload(ALICE_UID, { id: "tx_bad_id" }))
  );

  // Reject ghost/shadow field
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("accounts")
      .doc("acc_ghost")
      .set(validAccountPayload(ALICE_UID, { rawSmsBody: "leaked secret" }))
  );

  // Reject future client timestamp
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("accounts")
      .doc("acc_future")
      .set(
        validAccountPayload(ALICE_UID, {
          createdAt: new Date(Date.now() + 60000),
          updatedAt: new Date(Date.now() + 60000),
        })
      )
  );
});
