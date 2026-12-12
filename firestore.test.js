const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ADMIN_UID = "admin_iqro_owner";
const ADMIN_EMAIL = "abdurashidbakhtiyarov316@gmail.com";
const ALICE_UID = "alice_iqro_1";
const BOB_UID = "bob_iqro_2";

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function adminContext(verified = true) {
  return testEnv.authenticatedContext(ADMIN_UID, {
    email: ADMIN_EMAIL,
    email_verified: verified,
  });
}

function validBookPayload(uid, overrides = {}) {
  const now = new Date(Date.now() - 2000);
  return {
    title: "Atom odatlar",
    author: "",
    category: "psixologiya",
    description: "",
    priceUzs: 50000,
    pages: 0,
    publishYear: 2024,
    language: "Oʻzbekcha",
    isbn: "",
    stockCount: 10,
    rating: 4.9,
    coverPalette: "orange",
    active: true,
    featured: true,
    createdBy: uid,
    createdAt: now,
    updatedAt: now,
    ...overrides,
  };
}

function validOrderPayload(uid, overrides = {}) {
  const now = new Date(Date.now() - 2000);
  return {
    userId: uid,
    orderCode: "IQR-4821",
    recipientName: "Azizbek Karimov",
    phone: "+998901234567",
    deliveryType: "bts",
    city: "Fargʻona",
    address: "Quva tumani, Markaziy koʻcha 14",
    telegramHandle: "@azizbek_dev",
    paymentMethod: "cash",
    status: "pending",
    estimatedDelivery: "2–4 ish kuni",
    items: ["63f16646||Atom odatlar||Jeyms Klir||1||50000"],
    statusHistory: ["pending||Buyurtma ilova orqali rasmiylashtirildi"],
    itemCount: 1,
    subtotalUzs: 50000,
    deliveryFeeUzs: 0,
    totalUzs: 50000,
    createdAt: now,
    updatedAt: now,
    ...overrides,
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

test("Unauthenticated user is denied on all collections", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("books").where("active", "==", true).get());
  await assertFails(unauthDb.collection("config").doc("store").get());
  await assertFails(unauthDb.collection("orders").get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
});

test("Email spoofing defense: unverified admin email is rejected", async () => {
  const spoofedAdminDb = adminContext(false).firestore();
  const verifiedAdminDb = adminContext(true).firestore();

  await assertFails(
    spoofedAdminDb.collection("books").doc("63f16646").set(validBookPayload(ADMIN_UID))
  );
  await assertFails(
    spoofedAdminDb.collection("config").doc("store").set({
      storeName: "Iqro kitoblar doʻkoni",
      botUsername: "iqrokitoblar_bot",
      phone: "+998901234567",
      pickupAddress: "Quva tumani",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Verified admin succeeds
  await assertSucceeds(
    verifiedAdminDb.collection("books").doc("63f16646").set(validBookPayload(ADMIN_UID))
  );
});

test("Books & store config: admin manages, customers read active only", async () => {
  const adminDb = adminContext(true).firestore();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();

  await assertSucceeds(
    adminDb.collection("books").doc("b_active").set(validBookPayload(ADMIN_UID, { active: true }))
  );
  await assertSucceeds(
    adminDb.collection("books").doc("b_hidden").set(validBookPayload(ADMIN_UID, { active: false }))
  );
  await assertSucceeds(
    adminDb.collection("config").doc("store").set({
      storeName: "Iqro kitoblar doʻkoni",
      botUsername: "@iqrokitoblar_bot",
      phone: "+998 90 123 45 67",
      pickupAddress: "Fargʻona viloyati, Quva tumani",
      announcement: "Yangi kitoblar keldi!",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Customer can read active books and config/store
  await assertSucceeds(aliceDb.collection("books").where("active", "==", true).get());
  await assertSucceeds(aliceDb.collection("config").doc("store").get());

  // Customer cannot read hidden book, unfiltered books, or mutate catalog/config
  await assertFails(aliceDb.collection("books").get());
  await assertFails(aliceDb.collection("books").doc("b_hidden").get());
  await assertFails(
    aliceDb.collection("books").doc("b_alice").set(validBookPayload(ALICE_UID))
  );
  await assertFails(
    aliceDb.collection("config").doc("store").update({
      phone: "+998000000000",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Admin can read all books, toggle availability, and delete
  await assertSucceeds(adminDb.collection("books").get());
  await assertSucceeds(
    adminDb.collection("books").doc("b_hidden").update({
      active: true,
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertSucceeds(adminDb.collection("books").doc("b_hidden").delete());
});

test("Orders: customer creates/cancels own order, admin reads all and updates status & trekCode", async () => {
  const adminDb = adminContext(true).firestore();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();

  const orderRefAlice = aliceDb.collection("orders").doc("ord_1");
  await assertSucceeds(orderRefAlice.set(validOrderPayload(ALICE_UID)));
  await assertSucceeds(bobDb.collection("orders").doc("ord_bob").set(validOrderPayload(BOB_UID)));

  // Customer queries own orders; unfiltered query must fail for non-admin
  await assertSucceeds(aliceDb.collection("orders").where("userId", "==", ALICE_UID).get());
  await assertFails(aliceDb.collection("orders").get());
  await assertFails(bobDb.collection("orders").doc("ord_1").get());

  // Customer cannot confirm or set tracking code themselves
  await assertFails(
    orderRefAlice.update({
      status: "on_the_way",
      trekCode: "BTS-123",
      statusHistory: ["pending||A", "on_the_way||B"],
      updatedAt: new Date(Date.now() - 900),
    })
  );

  // Admin lists all orders and advances order with BTS tracking code & postal fee
  await assertSucceeds(adminDb.collection("orders").get());
  await assertSucceeds(
    adminDb.collection("orders").doc("ord_1").update({
      status: "on_the_way",
      trekCode: "BTS-994021",
      postalFeeUzs: 25000,
      courierName: "BTS Pochta",
      estimatedDelivery: "2–4 ish kuni",
      statusHistory: ["pending||A", "on_the_way||BTS pochtaga topshirildi"],
      updatedAt: new Date(Date.now() - 800),
    })
  );

  // Customer cannot cancel once on_the_way
  await assertFails(
    orderRefAlice.update({
      status: "cancelled",
      statusHistory: ["pending||A", "on_the_way||B", "cancelled||C"],
      updatedAt: new Date(Date.now() - 700),
    })
  );

  // Admin marks delivered; terminal lock prevents further changes
  await assertSucceeds(
    adminDb.collection("orders").doc("ord_1").update({
      status: "delivered",
      estimatedDelivery: "Yetkazib berildi",
      statusHistory: ["pending||A", "on_the_way||B", "delivered||Topshirildi"],
      updatedAt: new Date(Date.now() - 600),
    })
  );
  await assertFails(
    adminDb.collection("orders").doc("ord_1").update({
      status: "cancelled",
      statusHistory: ["cancelled||Attempt"],
      updatedAt: new Date(Date.now() - 500),
    })
  );
});

test("Customer can cancel their own pending order", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const orderRef = aliceDb.collection("orders").doc("ord_cancel");
  await assertSucceeds(orderRef.set(validOrderPayload(ALICE_UID)));

  await assertSucceeds(
    orderRef.update({
      status: "cancelled",
      statusHistory: ["pending||A", "cancelled||Mijoz bekor qildi"],
      updatedAt: new Date(Date.now() - 500),
    })
  );
});
