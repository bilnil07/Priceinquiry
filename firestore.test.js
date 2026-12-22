const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_store_owner";
const BOB_UID = "bob_other_owner";

const [emulatorHost, emulatorPortStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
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

test("Unauthenticated user cannot read or write any TierPrice collections", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection(`users/${ALICE_UID}/products`).get());
  await assertFails(unauthDb.collection(`users/${ALICE_UID}/staff`).get());
  await assertFails(unauthDb.collection(`users/${ALICE_UID}/settings`).get());
  await assertFails(
    unauthDb.doc(`users/${ALICE_UID}/products/sku_1001`).set({
      userId: ALICE_UID,
      sku: "SKU-1001",
      barcode: "480001001",
      name: "Test Item",
      category: "Beverages",
      unit: "pc",
      price1: 12.5,
      price2: 11.0,
      price3: 9.75,
      stockQty: 50,
      createdAt: new Date(Date.now() - 1000),
      updatedAt: new Date(Date.now() - 1000),
    })
  );
});

test("Owner can create and update WorkspaceSettings, StaffMember, ProductItem, DriveSheetConfig, and AuditLogEntry", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 10000);
  const updated = new Date(Date.now() - 1000);

  // 1. WorkspaceSettings
  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/settings/workspace`).set({
      userId: ALICE_UID,
      storeName: "Metro Retail Hub",
      currencySymbol: "$",
      price1Label: "Price 1 (Retail)",
      price2Label: "Price 2 (Wholesale)",
      price3Label: "Price 3 (VIP)",
      cashierAllowedLevels: ["1", "2", "3"],
      createdAt: created,
      updatedAt: created,
    })
  );
  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/settings/workspace`).update({
      activeDriveFileId: "drive_file_123",
      activeDriveFileName: "Master_PriceList.xlsx",
      activeSheetName: "Sheet1",
      activeSourceType: "EXCEL_DRIVE",
      lastSyncedAt: updated,
      updatedAt: updated,
    })
  );

  // 2. StaffMember (Administrator, Supervisor, Cashier with username & sourceSheet)
  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/staff/staff_admin`).set({
      userId: ALICE_UID,
      username: "admin",
      displayName: "Store Administrator",
      role: "ADMINISTRATOR",
      pinHash: "",
      active: true,
      createdAt: created,
      updatedAt: created,
    })
  );
  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/staff/staff_supervisor`).set({
      userId: ALICE_UID,
      username: "supv_jane",
      displayName: "Shift Supervisor",
      role: "SUPERVISOR",
      pinHash: "v2$10000$00112233445566778899aabbccddeeff$0123456789abcdef",
      active: true,
      sourceSheet: "StaffAccounts.xlsx (Accounts)",
      createdAt: created,
      updatedAt: created,
    })
  );
  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/staff/staff_supervisor`).update({
      username: "jane.supv",
      updatedAt: updated,
    })
  );

  // 3. ProductItem with Price 1, Price 2, Price 3, netCost, motherCodes
  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/products/sku_1001`).set({
      userId: ALICE_UID,
      sku: "SKU-1001",
      barcode: "480001001",
      name: "Arabica Espresso Beans 1kg",
      category: "Coffee",
      unit: "bag",
      price1: 24.99,
      price2: 21.5,
      price3: 18.75,
      stockQty: 40,
      netCost: 15.25,
      motherCodes: ["480001001999", "480001001888"],
      sourceSheet: "Master_PriceList.xlsx",
      createdAt: created,
      updatedAt: created,
    })
  );
  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/products/sku_1001`).update({
      price1: 25.99,
      price2: 22.0,
      price3: 19.0,
      stockQty: 38,
      netCost: 15.5,
      motherCodes: ["480001001999"],
      updatedAt: updated,
    })
  );

  // 4. DriveSheetConfig
  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/drive_configs/default_drive`).set({
      userId: ALICE_UID,
      fileId: "drive_file_123",
      fileName: "Master_PriceList.xlsx",
      mimeType: "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
      sheetName: "Sheet1",
      sourceType: "EXCEL_DRIVE",
      skuColumn: "CODE",
      barcodeColumn: "CODE",
      nameColumn: "DESCRIPTION",
      categoryColumn: "CATEGORY",
      unitColumn: "",
      price1Column: "PRICE #1",
      price2Column: "PRICE #2",
      price3Column: "PRICE #3",
      stockColumn: "",
      netCostColumn: "NET COST",
      motherCode1Column: "MOTHER CODE (1)",
      motherCode2Column: "MOTHER CODE (2)",
      motherCode3Column: "MOTHER CODE (3)",
      lastRowCount: 120,
      lastSyncedAt: updated,
      createdAt: created,
      updatedAt: created,
    })
  );

  // 5. AuditLogEntry (create allowed, update/delete denied)
  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/audit_logs/log_1`).set({
      userId: ALICE_UID,
      actorName: "Store Administrator",
      actorRole: "ADMINISTRATOR",
      action: "PRICE_UPDATE",
      summary: "Updated SKU-1001 prices",
      createdAt: created,
    })
  );
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}/audit_logs/log_1`).update({
      summary: "Tampered log",
    })
  );
  await assertFails(aliceDb.doc(`users/${ALICE_UID}/audit_logs/log_1`).delete());
});

test("Cross-user isolation & negative schema validation bounds", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = new Date(Date.now() - 10000);

  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/products/sku_2002`).set({
      userId: ALICE_UID,
      sku: "SKU-2002",
      barcode: "",
      name: "Oat Milk Barista 1L",
      category: "Dairy Alt",
      unit: "carton",
      price1: 4.5,
      price2: 3.9,
      price3: 3.4,
      stockQty: 100,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Bob cannot read or write Alice's catalog
  await assertFails(bobDb.collection(`users/${ALICE_UID}/products`).get());
  await assertFails(bobDb.doc(`users/${ALICE_UID}/products/sku_2002`).get());
  await assertFails(
    bobDb.doc(`users/${ALICE_UID}/products/sku_2002`).update({
      price1: 0.01,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject ghost `id` field, negative price, invalid role, and future timestamp
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}/products/sku_bad_id`).set({
      id: "sku_bad_id",
      userId: ALICE_UID,
      sku: "SKU-BAD",
      barcode: "",
      name: "Ghost ID",
      category: "",
      unit: "pc",
      price1: 1.0,
      price2: 1.0,
      price3: 1.0,
      stockQty: 1,
      createdAt: created,
      updatedAt: created,
    })
  );
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}/products/sku_neg_price`).set({
      userId: ALICE_UID,
      sku: "SKU-NEG",
      barcode: "",
      name: "Negative Price",
      category: "",
      unit: "pc",
      price1: -5.0,
      price2: 1.0,
      price3: 1.0,
      stockQty: 1,
      createdAt: created,
      updatedAt: created,
    })
  );
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}/products/sku_neg_cost`).set({
      userId: ALICE_UID,
      sku: "SKU-NEGC",
      barcode: "",
      name: "Negative Cost",
      category: "",
      unit: "pc",
      price1: 10.0,
      price2: 9.0,
      price3: 8.0,
      stockQty: 1,
      netCost: -2.0,
      createdAt: created,
      updatedAt: created,
    })
  );
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}/products/sku_too_many_mc`).set({
      userId: ALICE_UID,
      sku: "SKU-MC",
      barcode: "",
      name: "Too Many Mother Codes",
      category: "",
      unit: "pc",
      price1: 10.0,
      price2: 9.0,
      price3: 8.0,
      stockQty: 1,
      motherCodes: ["1", "2", "3", "4", "5", "6"],
      createdAt: created,
      updatedAt: created,
    })
  );
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}/staff/staff_bad_role`).set({
      userId: ALICE_UID,
      username: "hacker",
      displayName: "Hacker",
      role: "SUPERADMIN",
      pinHash: "",
      active: true,
      createdAt: created,
      updatedAt: created,
    })
  );
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}/staff/staff_bad_username`).set({
      userId: ALICE_UID,
      username: "u".repeat(65),
      displayName: "Too Long",
      role: "CASHIER",
      pinHash: "",
      active: true,
      createdAt: created,
      updatedAt: created,
    })
  );
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}/products/sku_future`).set({
      userId: ALICE_UID,
      sku: "SKU-FUT",
      barcode: "",
      name: "Future Timestamp",
      category: "",
      unit: "pc",
      price1: 1.0,
      price2: 1.0,
      price3: 1.0,
      stockQty: 1,
      createdAt: new Date(Date.now() + 60000),
      updatedAt: created,
    })
  );
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}/products/sku_2002`).update({
      createdAt: new Date(Date.now() - 500),
      updatedAt: new Date(Date.now() - 500),
    })
  );
});
