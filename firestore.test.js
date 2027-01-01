const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_owner_1";
const BOB_UID = "bob_other_2";

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function pastTs(msAgo = 5000) {
  return new Date(Date.now() - msAgo);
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

test("Unauthenticated users cannot read or write any collection", async () => {
  const unauth = testEnv.unauthenticatedContext().firestore();
  const base = unauth.collection("users").doc(ALICE_UID);
  await assertFails(base.collection("menu_items").get());
  await assertFails(base.collection("orders").get());
  await assertFails(
    base.collection("menu_items").doc("m1").set({
      name: "Bakmie Original",
      category: "Bakmie",
      price: 15000,
      originalPrice: 15000,
      available: true,
      hidden: false,
      sortOrder: 1,
      createdAt: pastTs(),
      updatedAt: pastTs(),
    })
  );
});

test("Cross-user isolation blocks reading, editing, and deleting another account's data", async () => {
  const ts = pastTs(10000);
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const bobBase = ctx.firestore().collection("users").doc(BOB_UID);
    await bobBase.collection("menu_items").doc("bob_m1").set({
      name: "Bob Bakmie",
      category: "Bakmie",
      price: 20000,
      originalPrice: 20000,
      available: true,
      hidden: false,
      sortOrder: 0,
      createdAt: ts,
      updatedAt: ts,
    });
    await bobBase.collection("orders").doc("bob_o1").set({
      orderCode: "BJ-270101-001",
      dateIso: "2027-01-01",
      timeLabel: "10:00",
      shiftLabel: "Shift Pagi",
      cashierName: "Bob",
      tableOrCustomer: "Meja 1",
      orderType: "DINE_IN",
      paymentMethod: "TUNAI",
      status: "PENDING",
      items: [{ name: "Bob Bakmie", qty: 1, price: 20000, note: "" }],
      totalAmount: 20000,
      paidAmount: 20000,
      changeAmount: 0,
      note: "",
      printedOnce: false,
      createdAt: ts,
      updatedAt: ts,
    });
  });

  const aliceBase = testEnv.authenticatedContext(ALICE_UID).firestore().collection("users").doc(BOB_UID);
  await assertFails(aliceBase.collection("menu_items").get());
  await assertFails(aliceBase.collection("menu_items").doc("bob_m1").get());
  await assertFails(
    aliceBase.collection("menu_items").doc("bob_m1").update({
      price: 1,
      updatedAt: pastTs(),
    })
  );
  await assertFails(aliceBase.collection("orders").doc("bob_o1").delete());
});

test("Menu item create, permanent price update, list query, and validation guards", async () => {
  const db = testEnv.authenticatedContext(ALICE_UID).firestore();
  const menuRef = db.collection("users").doc(ALICE_UID).collection("menu_items");
  const created = pastTs(10000);

  // Valid create (no @DocumentId `id` field)
  await assertSucceeds(
    menuRef.doc("paket_5_plus_1").set({
      name: "Paket Beli 5 Bakmie Gratis 1",
      category: "Paket Hemat",
      price: 60000,
      originalPrice: 60000,
      available: true,
      hidden: false,
      sortOrder: 1,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Partial permanent price update preserving createdAt
  await assertSucceeds(
    menuRef.doc("paket_5_plus_1").update({
      price: 68000,
      name: "Paket 5 Bakmie Gratis 1",
      updatedAt: pastTs(1000),
    })
  );

  // List query succeeds for owner
  await assertSucceeds(menuRef.orderBy("sortOrder").get());

  // Reject extra `id` field or ghost field
  await assertFails(
    menuRef.doc("bad_id_field").set({
      id: "bad_id_field",
      name: "Bakmie",
      category: "Bakmie",
      price: 15000,
      originalPrice: 15000,
      available: true,
      hidden: false,
      sortOrder: 2,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Reject zero price or mutated createdAt or future timestamp
  await assertFails(menuRef.doc("paket_5_plus_1").update({ price: 0, updatedAt: pastTs() }));
  await assertFails(
    menuRef.doc("paket_5_plus_1").update({
      createdAt: pastTs(500),
      updatedAt: pastTs(500),
    })
  );
  await assertFails(
    menuRef.doc("paket_5_plus_1").update({
      price: 70000,
      updatedAt: new Date(Date.now() + 60000),
    })
  );
});

test("Orders support kitchen status lifecycle and lock updates after CANCELLED", async () => {
  const db = testEnv.authenticatedContext(ALICE_UID).firestore();
  const ordersRef = db.collection("users").doc(ALICE_UID).collection("orders");
  const created = pastTs(10000);

  await assertSucceeds(
    ordersRef.doc("ord_001").set({
      orderCode: "BJ-270101-001",
      dateIso: "2027-01-01",
      timeLabel: "11:30",
      shiftLabel: "Shift Pagi",
      cashierName: "Sari",
      tableOrCustomer: "Meja 2",
      orderType: "DINE_IN",
      paymentMethod: "TUNAI",
      status: "PENDING",
      items: [{ name: "Bakmie Rawit Katsu", qty: 2, price: 22000, note: "Level 3" }],
      totalAmount: 44000,
      paidAmount: 50000,
      changeAmount: 6000,
      note: "Pedas sedang",
      printedOnce: false,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Advance status & mark printed
  await assertSucceeds(
    ordersRef.doc("ord_001").update({
      status: "COOKING",
      printedOnce: true,
      updatedAt: pastTs(2000),
    })
  );

  // Cannot silently change totalAmount
  await assertFails(
    ordersRef.doc("ord_001").update({
      totalAmount: 1000,
      updatedAt: pastTs(1500),
    })
  );

  // Cancel order -> terminal state locks further updates
  await assertSucceeds(
    ordersRef.doc("ord_001").update({
      status: "CANCELLED",
      updatedAt: pastTs(1000),
    })
  );
  await assertFails(
    ordersRef.doc("ord_001").update({
      status: "DONE",
      updatedAt: pastTs(500),
    })
  );

  // Open bill settlement updates paymentMethod/paidAmount/changeAmount/note without touching totalAmount
  await assertSucceeds(
    ordersRef.doc("ord_002").set({
      orderCode: "BJ-270101-002",
      dateIso: "2027-01-01",
      timeLabel: "12:00",
      shiftLabel: "Shift Pagi",
      cashierName: "Sari",
      tableOrCustomer: "Meja 5",
      orderType: "DINE_IN",
      paymentMethod: "TUNAI",
      status: "PENDING",
      items: [{ name: "Bakmie Original Judes", qty: 1, price: 15000, note: "Lv 2" }],
      totalAmount: 15000,
      paidAmount: 0,
      changeAmount: 0,
      note: "[BELUM BAYAR]",
      printedOnce: false,
      createdAt: created,
      updatedAt: created,
    })
  );
  await assertSucceeds(
    ordersRef.doc("ord_002").update({
      paymentMethod: "QRIS",
      paidAmount: 15000,
      changeAmount: 0,
      note: "",
      updatedAt: pastTs(900),
    })
  );

  // Owner queries succeed
  await assertSucceeds(ordersRef.where("dateIso", "==", "2027-01-01").get());
});

test("StoreSettings, PettyCash, and DrawerReport enforce schema and ownership", async () => {
  const db = testEnv.authenticatedContext(ALICE_UID).firestore();
  const base = db.collection("users").doc(ALICE_UID);
  const created = pastTs(8000);

  await assertSucceeds(
    base.collection("settings").doc("store").set({
      outletName: "Cabang Cihaurbeuti",
      activeCashierName: "Sari",
      orderPrefix: "BJ",
      menuSeeded: true,
      createdAt: created,
      updatedAt: created,
    })
  );
  await assertSucceeds(
    base.collection("settings").doc("store").update({
      outletName: "Cabang Dago",
      updatedAt: pastTs(1000),
    })
  );

  await assertSucceeds(
    base.collection("petty_cash").doc("pc_1").set({
      dateIso: "2027-01-01",
      timeLabel: "13:00",
      shiftLabel: "Shift Pagi",
      cashierName: "Sari",
      note: "Es batu kristal",
      amount: 15000,
      createdAt: created,
      updatedAt: created,
    })
  );
  await assertFails(
    base.collection("petty_cash").doc("pc_1").update({
      amount: 0,
      updatedAt: pastTs(1000),
    })
  );

  await assertSucceeds(
    base.collection("drawer_reports").doc("dr_1").set({
      dateIso: "2027-01-01",
      dateTimeLabel: "01/01/2027 21:00",
      shiftLabel: "Shift Sore",
      cashierName: "Sari",
      totalCash: 500000,
      modalAmount: 100000,
      netCash: 400000,
      qrisTotal: 150000,
      transferTotal: 50000,
      hasExpectedCash: true,
      expectedCash: 400000,
      variance: 0,
      summaryText: "Rekap pas",
      createdAt: created,
      updatedAt: created,
    })
  );
  await assertFails(
    base.collection("drawer_reports").doc("dr_1").update({
      netCash: 999999,
      updatedAt: pastTs(1000),
    })
  );
});
