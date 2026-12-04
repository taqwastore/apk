const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const SHOP_A_UID = "shop_owner_a_123";
const SHOP_B_UID = "shop_owner_b_456";

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function validShopProfile(uid, ts) {
  return {
    userId: uid,
    shopName: "Taqwa Store",
    ownerName: "Md. Rahim",
    shopPhone: "01711000000",
    autoSmsReminderEnabled: false,
    reminderIntervalDays: 7,
    telegramAutoBackupEnabled: true,
    lastBackupAt: 0,
    lastBackupStatus: "NEVER",
    createdAt: ts,
    updatedAt: ts,
  };
}

function validCustomer(uid, ts) {
  return {
    userId: uid,
    name: "করিম মিয়া",
    phone: "01712345678",
    address: "বাজার রোড, ঢাকা",
    currentDue: 500,
    totalBaki: 800,
    totalPaid: 300,
    lastTransactionAt: Date.now() - 5000,
    createdAt: ts,
    updatedAt: ts,
  };
}

function validTransaction(uid, customerId, ts) {
  return {
    userId: uid,
    customerId,
    customerName: "করিম মিয়া",
    customerPhone: "01712345678",
    type: "BAKI",
    amount: 250,
    note: "চাল ও তেল",
    balanceBefore: 500,
    balanceAfter: 750,
    transactionAt: Date.now() - 2000,
    createdAt: ts,
    updatedAt: ts,
  };
}

function validBackup(uid, ts) {
  return {
    userId: uid,
    source: "CLOUD",
    checksum: "a1b2c3d4e5f67890",
    customerCount: 1,
    transactionCount: 1,
    encryptedPayload: "ZW5jcnlwdGVkX3BheWxvYWRfYWVzMjU2Z2Nt",
    createdAt: ts,
    updatedAt: ts,
  };
}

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

test("Unauthenticated users are denied all reads and writes", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const ts = new Date(Date.now() - 5000);

  await assertFails(unauthDb.collection("users").doc(SHOP_A_UID).get());
  await assertFails(
    unauthDb.collection("users").doc(SHOP_A_UID).set(validShopProfile(SHOP_A_UID, ts))
  );
  await assertFails(
    unauthDb.collection("users").doc(SHOP_A_UID).collection("customers").get()
  );
  await assertFails(
    unauthDb.collection("users").doc(SHOP_A_UID).collection("transactions").get()
  );
  await assertFails(
    unauthDb.collection("users").doc(SHOP_A_UID).collection("backups").get()
  );
});

test("Owner can create, read, and partially update ShopProfile; immutable and ghost fields blocked", async () => {
  const dbA = testEnv.authenticatedContext(SHOP_A_UID).firestore();
  const created = new Date(Date.now() - 10000);

  await assertSucceeds(
    dbA.collection("users").doc(SHOP_A_UID).set(validShopProfile(SHOP_A_UID, created))
  );
  await assertSucceeds(dbA.collection("users").doc(SHOP_A_UID).get());

  // Partial update matching Kotlin repository
  await assertSucceeds(
    dbA.collection("users").doc(SHOP_A_UID).update({
      shopName: "Taqwa Super Store",
      lastBackupAt: Date.now(),
      lastBackupStatus: "SUCCESS",
      lastBackupHash: "abcdef1234567890",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject createdAt mutation
  await assertFails(
    dbA.collection("users").doc(SHOP_A_UID).update({
      createdAt: new Date(Date.now() - 500),
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject shadow/ghost field
  await assertFails(
    dbA.collection("users").doc(SHOP_A_UID).update({
      isAdmin: true,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject listing /users root collection
  await assertFails(dbA.collection("users").get());
});

test("Owner can CRUD customers and list subcollection; cross-user access and invalid payloads denied", async () => {
  const dbA = testEnv.authenticatedContext(SHOP_A_UID).firestore();
  const dbB = testEnv.authenticatedContext(SHOP_B_UID).firestore();
  const created = new Date(Date.now() - 10000);

  // Empty subcollection list must succeed for owner
  await assertSucceeds(
    dbA.collection("users").doc(SHOP_A_UID).collection("customers").get()
  );

  await assertSucceeds(
    dbA
      .collection("users")
      .doc(SHOP_A_UID)
      .collection("customers")
      .doc("cust_1")
      .set(validCustomer(SHOP_A_UID, created))
  );

  // Partial update of customer profile & balance
  await assertSucceeds(
    dbA
      .collection("users")
      .doc(SHOP_A_UID)
      .collection("customers")
      .doc("cust_1")
      .update({
        currentDue: 750,
        totalBaki: 1050,
        lastTransactionAt: Date.now(),
        updatedAt: new Date(Date.now() - 1000),
      })
  );

  // Reject @DocumentId 'id' inside document body
  await assertFails(
    dbA
      .collection("users")
      .doc(SHOP_A_UID)
      .collection("customers")
      .doc("cust_2")
      .set({ ...validCustomer(SHOP_A_UID, created), id: "cust_2" })
  );

  // Reject future timestamp
  await assertFails(
    dbA
      .collection("users")
      .doc(SHOP_A_UID)
      .collection("customers")
      .doc("cust_3")
      .set(validCustomer(SHOP_A_UID, new Date(Date.now() + 60000)))
  );

  // Cross-user isolation
  await assertFails(
    dbB.collection("users").doc(SHOP_A_UID).collection("customers").doc("cust_1").get()
  );
  await assertFails(
    dbB.collection("users").doc(SHOP_A_UID).collection("customers").get()
  );
  await assertFails(
    dbB
      .collection("users")
      .doc(SHOP_A_UID)
      .collection("customers")
      .doc("cust_1")
      .update({ name: "Hijacked", updatedAt: new Date(Date.now() - 500) })
  );
});

test("Transactions require existing customer (supports batch), validate amounts & types, and prevent customerId tampering", async () => {
  const dbA = testEnv.authenticatedContext(SHOP_A_UID).firestore();
  const dbB = testEnv.authenticatedContext(SHOP_B_UID).firestore();
  const created = new Date(Date.now() - 10000);

  // Orphaned transaction without customer must fail
  await assertFails(
    dbA
      .collection("users")
      .doc(SHOP_A_UID)
      .collection("transactions")
      .doc("tx_orphan")
      .set(validTransaction(SHOP_A_UID, "missing_cust", created))
  );

  // Create customer first, then transaction
  await assertSucceeds(
    dbA
      .collection("users")
      .doc(SHOP_A_UID)
      .collection("customers")
      .doc("cust_1")
      .set(validCustomer(SHOP_A_UID, created))
  );

  await assertSucceeds(
    dbA
      .collection("users")
      .doc(SHOP_A_UID)
      .collection("transactions")
      .doc("tx_1")
      .set(validTransaction(SHOP_A_UID, "cust_1", created))
  );

  // Reject zero or negative amount
  await assertFails(
    dbA
      .collection("users")
      .doc(SHOP_A_UID)
      .collection("transactions")
      .doc("tx_zero")
      .set({ ...validTransaction(SHOP_A_UID, "cust_1", created), amount: 0 })
  );

  // Reject invalid enum type
  await assertFails(
    dbA
      .collection("users")
      .doc(SHOP_A_UID)
      .collection("transactions")
      .doc("tx_badtype")
      .set({ ...validTransaction(SHOP_A_UID, "cust_1", created), type: "LOAN" })
  );

  // Valid correction update on transaction
  await assertSucceeds(
    dbA
      .collection("users")
      .doc(SHOP_A_UID)
      .collection("transactions")
      .doc("tx_1")
      .update({
        amount: 300,
        balanceAfter: 800,
        note: "সংশোধিত হিসাব",
        updatedAt: new Date(Date.now() - 1000),
      })
  );

  // Reject changing customerId on existing transaction
  await assertFails(
    dbA
      .collection("users")
      .doc(SHOP_A_UID)
      .collection("transactions")
      .doc("tx_1")
      .update({
        customerId: "cust_other",
        updatedAt: new Date(Date.now() - 500),
      })
  );

  // Matching repository queries succeed for owner, fail for other user
  await assertSucceeds(
    dbA
      .collection("users")
      .doc(SHOP_A_UID)
      .collection("transactions")
      .orderBy("transactionAt", "desc")
      .get()
  );
  await assertFails(
    dbB.collection("users").doc(SHOP_A_UID).collection("transactions").get()
  );

  // Delete succeeds for owner
  await assertSucceeds(
    dbA.collection("users").doc(SHOP_A_UID).collection("transactions").doc("tx_1").delete()
  );
});

test("Encrypted backups enforce schema, ownership, and allow safe deduplicated update", async () => {
  const dbA = testEnv.authenticatedContext(SHOP_A_UID).firestore();
  const dbB = testEnv.authenticatedContext(SHOP_B_UID).firestore();
  const created = new Date(Date.now() - 10000);

  await assertSucceeds(
    dbA
      .collection("users")
      .doc(SHOP_A_UID)
      .collection("backups")
      .doc("latest_cloud")
      .set(validBackup(SHOP_A_UID, created))
  );

  await assertSucceeds(
    dbA
      .collection("users")
      .doc(SHOP_A_UID)
      .collection("backups")
      .doc("latest_cloud")
      .update({
        source: "TELEGRAM",
        checksum: "ffeeddccbbaa9988",
        customerCount: 2,
        transactionCount: 5,
        encryptedPayload: "dXBkYXRlZF9lbmNyeXB0ZWRfcGF5bG9hZA==",
        updatedAt: new Date(Date.now() - 1000),
      })
  );

  // Cross-user read denied
  await assertFails(
    dbB.collection("users").doc(SHOP_A_UID).collection("backups").doc("latest_cloud").get()
  );

  // Empty payload rejected
  await assertFails(
    dbA
      .collection("users")
      .doc(SHOP_A_UID)
      .collection("backups")
      .doc("bad_backup")
      .set({ ...validBackup(SHOP_A_UID, created), encryptedPayload: "" })
  );
});
