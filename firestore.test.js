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

test("Unauthenticated user cannot read or write profiles or transactions", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(
    unauthDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("transactions")
      .get()
  );
  await assertFails(
    unauthDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("transactions")
      .doc("tx-1")
      .set({
        userId: ALICE_UID,
        amountPaise: 45000,
        merchantName: "ABC Grocery",
        transactionType: "EXPENSE",
        transactionDirection: "DEBIT",
        status: "SUCCESS",
        paymentApp: "PhonePe",
        timestampMillis: Date.now(),
        createdAt: new Date(Date.now() - 1000),
        updatedAt: new Date(Date.now() - 1000),
      })
  );
});

test("Owner can create, update, query, and delete profile and structured transactions", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 10000);

  // Empty subcollection list must succeed without reading existing()
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("transactions").get()
  );

  // Create owner profile (matching FirestoreSyncRepository payload)
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Alice",
      email: "alice@example.com",
      syncedTransactionCount: 1,
      lastSyncedAt: created,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Update owner profile preserving createdAt
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      syncedTransactionCount: 2,
      lastSyncedAt: new Date(Date.now() - 1000),
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Create structured CloudTransaction (NO `id` field, optional null fields omitted)
  const txId = "550e8400-e29b-41d4-a716-446655440000";
  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("transactions")
      .doc(txId)
      .set({
        userId: ALICE_UID,
        amountPaise: 32000,
        merchantName: "Swiggy",
        transactionType: "EXPENSE",
        transactionDirection: "DEBIT",
        status: "SUCCESS",
        paymentApp: "Google Pay",
        categoryId: "cat_food",
        notes: "Lunch order",
        timestampMillis: Date.now(),
        createdAt: created,
        updatedAt: created,
      })
  );

  // Partial update on transaction preserving createdAt and userId
  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("transactions")
      .doc(txId)
      .update({
        amountPaise: 32500,
        merchantName: "Swiggy Instamart",
        transactionType: "EXPENSE",
        transactionDirection: "DEBIT",
        status: "SUCCESS",
        paymentApp: "Google Pay",
        categoryId: "cat_groceries",
        notes: "Groceries",
        timestampMillis: Date.now(),
        updatedAt: new Date(Date.now() - 1000),
      })
  );

  // List owner transactions
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("transactions").get()
  );

  // Create INVESTMENT and SAVINGS transactions
  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("transactions")
      .doc("tx-investment-1")
      .set({
        userId: ALICE_UID,
        amountPaise: 500000,
        merchantName: "Nifty 50 SIP",
        transactionType: "INVESTMENT",
        transactionDirection: "DEBIT",
        status: "SUCCESS",
        paymentApp: "SIP",
        timestampMillis: Date.now(),
        createdAt: created,
        updatedAt: created,
      })
  );
  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("transactions")
      .doc("tx-savings-1")
      .set({
        userId: ALICE_UID,
        amountPaise: 1000000,
        merchantName: "Saved: Emergency Fund",
        transactionType: "SAVINGS",
        transactionDirection: "DEBIT",
        status: "SUCCESS",
        paymentApp: "Savings Goal",
        timestampMillis: Date.now(),
        createdAt: created,
        updatedAt: created,
      })
  );

  // Delete owner transaction
  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("transactions")
      .doc(txId)
      .delete()
  );
});

test("Rejects cross-user access, ghost keys, immutable mutation, future timestamps, and invalid schemas", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = new Date(Date.now() - 10000);

  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("transactions")
      .doc("tx-valid")
      .set({
        userId: ALICE_UID,
        amountPaise: 10000,
        merchantName: "Metro Rail",
        transactionType: "EXPENSE",
        transactionDirection: "DEBIT",
        status: "SUCCESS",
        paymentApp: "BHIM",
        timestampMillis: Date.now(),
        createdAt: created,
        updatedAt: created,
      })
  );

  // Bob cannot read, list, update, or delete Alice's transactions or profile
  await assertFails(
    bobDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("transactions")
      .doc("tx-valid")
      .get()
  );
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("transactions").get()
  );
  await assertFails(
    bobDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("transactions")
      .doc("tx-valid")
      .update({ merchantName: "Hijacked", updatedAt: new Date(Date.now() - 1000) })
  );
  await assertFails(
    bobDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("transactions")
      .doc("tx-valid")
      .delete()
  );

  // Reject ghost/extra fields (e.g., `id` or `rawNotificationText`)
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("transactions")
      .doc("tx-ghost")
      .set({
        id: "tx-ghost",
        userId: ALICE_UID,
        amountPaise: 10000,
        merchantName: "Metro",
        transactionType: "EXPENSE",
        transactionDirection: "DEBIT",
        status: "SUCCESS",
        paymentApp: "BHIM",
        timestampMillis: Date.now(),
        createdAt: created,
        updatedAt: created,
      })
  );

  // Reject immutable createdAt mutation
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("transactions")
      .doc("tx-valid")
      .update({
        createdAt: new Date(Date.now() - 500),
        updatedAt: new Date(Date.now() - 500),
      })
  );

  // Reject tampered future timestamp
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("transactions")
      .doc("tx-future")
      .set({
        userId: ALICE_UID,
        amountPaise: 5000,
        merchantName: "Store",
        transactionType: "EXPENSE",
        transactionDirection: "DEBIT",
        status: "SUCCESS",
        paymentApp: "Paytm",
        timestampMillis: Date.now(),
        createdAt: new Date(Date.now() + 60000),
        updatedAt: created,
      })
  );

  // Reject zero or negative amountPaise
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("transactions")
      .doc("tx-zero")
      .set({
        userId: ALICE_UID,
        amountPaise: 0,
        merchantName: "Store",
        transactionType: "EXPENSE",
        transactionDirection: "DEBIT",
        status: "SUCCESS",
        paymentApp: "Paytm",
        timestampMillis: Date.now(),
        createdAt: created,
        updatedAt: created,
      })
  );

  // Reject invalid transactionType enum
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("transactions")
      .doc("tx-bad-enum")
      .set({
        userId: ALICE_UID,
        amountPaise: 5000,
        merchantName: "Store",
        transactionType: "INVALID_TYPE",
        transactionDirection: "DEBIT",
        status: "SUCCESS",
        paymentApp: "Paytm",
        timestampMillis: Date.now(),
        createdAt: created,
        updatedAt: created,
      })
  );
});
