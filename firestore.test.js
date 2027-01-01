const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_ledger_123";
const BOB_UID = "bob_ledger_456";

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

function validExpensePayload(uid, overrides = {}) {
  const now = new Date(Date.now() - 5000);
  return {
    userId: uid,
    type: "EXPENSE",
    amountCents: 4280,
    title: "Trader Joe's Market",
    category: "GROCERIES",
    dateEpochDay: 20816,
    createdAt: now,
    updatedAt: now,
    ...overrides,
  };
}

function validIncomePayload(uid, overrides = {}) {
  const now = new Date(Date.now() - 5000);
  return {
    userId: uid,
    type: "INCOME",
    amountCents: 450000,
    title: "Monthly Salary",
    category: "SALARY",
    note: "Direct deposit",
    dateEpochDay: 20815,
    createdAt: now,
    updatedAt: now,
    ...overrides,
  };
}

test("Unauthenticated user cannot read or write transactions or settings", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("transactions").get()
  );
  await assertFails(
    unauthDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("transactions")
      .doc("tx_1")
      .set(validExpensePayload(ALICE_UID))
  );
  await assertFails(
    unauthDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("settings")
      .doc("preferences")
      .get()
  );
});

test("Owner can list empty collection, create, update, and delete transactions", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const txCol = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("transactions");

  // Empty subcollection list must succeed (no resource.data reference in allow list)
  await assertSucceeds(txCol.get());

  // Valid expense create (without optional note, without @DocumentId id)
  await assertSucceeds(txCol.doc("tx_exp_1").set(validExpensePayload(ALICE_UID)));

  // Valid income create (with optional note)
  await assertSucceeds(txCol.doc("tx_inc_1").set(validIncomePayload(ALICE_UID)));

  // Partial update mirroring Kotlin repository update
  await assertSucceeds(
    txCol.doc("tx_exp_1").update({
      title: "Whole Foods Market",
      amountCents: 5525,
      note: "Weekly produce",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Ordered query matching LedgerRepository.observeTransactions
  await assertSucceeds(txCol.orderBy("dateEpochDay", "desc").get());

  // Delete succeeds for owner
  await assertSucceeds(txCol.doc("tx_exp_1").delete());
});

test("Cross-user access is strictly denied", async () => {
  await testEnv.withSecurityRulesDisabled(async (context) => {
    await context
      .firestore()
      .collection("users")
      .doc(BOB_UID)
      .collection("transactions")
      .doc("bob_tx_1")
      .set(validExpensePayload(BOB_UID));
  });

  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobTxCol = aliceDb
    .collection("users")
    .doc(BOB_UID)
    .collection("transactions");

  await assertFails(bobTxCol.get());
  await assertFails(bobTxCol.doc("bob_tx_1").get());
  await assertFails(
    bobTxCol.doc("bob_tx_1").update({
      title: "Tampered",
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertFails(bobTxCol.doc("bob_tx_1").delete());
});

test("Rejects ghost fields, mismatched @DocumentId id field, invalid categories, negative amounts, and future timestamps", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const txCol = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("transactions");

  // Extra @DocumentId 'id' field rejected
  await assertFails(
    txCol.doc("tx_bad_id").set({ ...validExpensePayload(ALICE_UID), id: "tx_bad_id" })
  );

  // Ghost field rejected
  await assertFails(
    txCol.doc("tx_ghost").set({ ...validExpensePayload(ALICE_UID), isAdmin: true })
  );

  // Mismatched category for type (INCOME category on EXPENSE)
  await assertFails(
    txCol
      .doc("tx_bad_cat")
      .set(validExpensePayload(ALICE_UID, { category: "SALARY" }))
  );

  // Zero or negative amount rejected
  await assertFails(
    txCol.doc("tx_zero").set(validExpensePayload(ALICE_UID, { amountCents: 0 }))
  );

  // Future timestamp rejected
  const future = new Date(Date.now() + 60000);
  await assertFails(
    txCol
      .doc("tx_future")
      .set(validExpensePayload(ALICE_UID, { createdAt: future, updatedAt: future }))
  );

  // Oversized title rejected
  await assertFails(
    txCol
      .doc("tx_long_title")
      .set(validExpensePayload(ALICE_UID, { title: "A".repeat(81) }))
  );

  // Explicit null note rejected (Kotlin strips nulls before writing)
  await assertFails(
    txCol.doc("tx_null_note").set(validExpensePayload(ALICE_UID, { note: null }))
  );

  // Immutable createdAt mutation rejected
  await assertSucceeds(txCol.doc("tx_imm").set(validExpensePayload(ALICE_UID)));
  await assertFails(
    txCol.doc("tx_imm").update({
      createdAt: new Date(Date.now() - 1000),
      updatedAt: new Date(Date.now() - 1000),
    })
  );
});

test("User settings enforce preferences doc ID, currency enum, and immutability", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const settingsCol = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("settings");
  const now = new Date(Date.now() - 5000);

  // Valid create
  await assertSucceeds(
    settingsCol.doc("preferences").set({
      userId: ALICE_UID,
      currencyCode: "USD",
      monthlyBudgetCents: 250000,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Valid partial update
  await assertSucceeds(
    settingsCol.doc("preferences").update({
      currencyCode: "EUR",
      monthlyBudgetCents: 300000,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Wrong document ID rejected
  await assertFails(
    settingsCol.doc("other_doc").set({
      userId: ALICE_UID,
      currencyCode: "USD",
      monthlyBudgetCents: 100000,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Unsupported currency rejected
  await assertFails(
    settingsCol.doc("preferences").update({
      currencyCode: "BTC",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Delete denied
  await assertFails(settingsCol.doc("preferences").delete());
});

test("Investments enforce ownership, schema validation, and immutable createdAt", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = new Date(Date.now() - 5000);

  const validHolding = (uid, overrides = {}) => ({
    userId: uid,
    name: "BBCA",
    assetType: "STOCK",
    unitsMilli: 100000,
    costBasisCents: 95000000,
    currentValueCents: 102000000,
    purchaseEpochDay: 20800,
    createdAt: now,
    updatedAt: now,
    ...overrides,
  });

  const aliceInv = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("investments");

  // Unauthenticated denied
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("investments").get()
  );

  // Empty list allowed for owner
  await assertSucceeds(aliceInv.get());

  // Valid create, partial update, ordered list, and delete
  await assertSucceeds(aliceInv.doc("inv_1").set(validHolding(ALICE_UID)));
  await assertSucceeds(
    aliceInv.doc("inv_1").update({
      currentValueCents: 105500000,
      note: "Dividend reinvested",
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertSucceeds(aliceInv.orderBy("currentValueCents", "desc").get());

  // Cross-user read/write denied
  const bobReadingAlice = bobDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("investments");
  await assertFails(bobReadingAlice.get());
  await assertFails(bobReadingAlice.doc("inv_1").delete());

  // Reject ghost field, invalid assetType, zero units, and immutable createdAt change
  await assertFails(
    aliceInv.doc("inv_bad_ghost").set(validHolding(ALICE_UID, { bonus: 1 }))
  );
  await assertFails(
    aliceInv.doc("inv_bad_type").set(validHolding(ALICE_UID, { assetType: "MEME" }))
  );
  await assertFails(
    aliceInv.doc("inv_zero_units").set(validHolding(ALICE_UID, { unitsMilli: 0 }))
  );
  await assertFails(
    aliceInv.doc("inv_1").update({
      createdAt: new Date(Date.now() - 1000),
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Delete succeeds for owner
  await assertSucceeds(aliceInv.doc("inv_1").delete());
});

