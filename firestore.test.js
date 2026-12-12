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
    author: "Jeyms Klir",
    publisher: "Asaxiy Books",
    category: "psixologiya",
    description: "",
    priceUzs: 50000,
    pages: 320,
    publishYear: 2024,
    language: "Oʻzbekcha",
    isbn: "",
    stockCount: 10,
    inStock: true,
    imageUrl: "",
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

function validCardOrderPayload(uid, overrides = {}) {
  const now = new Date(Date.now() - 2000);
  return {
    userId: uid,
    orderCode: "IQR-4821",
    recipientName: "Azizbek Karimov",
    phone: "+998901234567",
    userPhone: "+998901234567",
    deliveryType: "bts",
    region: "Fargʻona viloyati",
    district: "Oltiariq tumani",
    city: "Fargʻona viloyati, Oltiariq tumani",
    address: "Markaziy koʻcha 14, BTS filiali",
    paymentMethod: "card_transfer",
    receiptUrl: "https://firebasestorage.googleapis.com/v0/b/test/o/receipts%2Ford_1.jpg",
    status: "payment_review",
    estimatedDelivery: "2–4 ish kuni",
    source: "app",
    items: ["63f16646||Atom odatlar||Jeyms Klir||1||50000"],
    statusHistory: ["payment_review||Toʻlov cheki yuklandi, tekshirilmoqda"],
    itemCount: 1,
    subtotalUzs: 50000,
    deliveryFeeUzs: 0,
    totalUzs: 50000,
    createdAt: now,
    updatedAt: now,
    ...overrides,
  };
}

function validPickupCashOrderPayload(uid, overrides = {}) {
  const now = new Date(Date.now() - 2000);
  return {
    userId: uid,
    orderCode: "IQR-4822",
    recipientName: "Azizbek Karimov",
    phone: "+998901234567",
    userPhone: "+998901234567",
    deliveryType: "pickup",
    region: "Fargʻona viloyati",
    district: "Quva tumani",
    city: "Fargʻona viloyati, Quva tumani",
    address: "Doʻkondan olib ketish (Quva tumani, Diydor toʻyxonasi yonida)",
    paymentMethod: "cash",
    status: "pending",
    estimatedDelivery: "Bugun olib ketish",
    source: "app",
    items: ["63f16646||Atom odatlar||Jeyms Klir||1||50000"],
    statusHistory: ["pending||Olib ketish buyurtmasi yaratildi"],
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
  await assertFails(unauthDb.collection("settings").doc("payment").get());
  await assertFails(unauthDb.collection("orders").get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(unauthDb.collection("pending_checkouts").doc("chk_1").get());
});

test("Email spoofing defense & settings/payment permissions", async () => {
  const spoofedAdminDb = adminContext(false).firestore();
  const verifiedAdminDb = adminContext(true).firestore();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();

  await assertFails(
    spoofedAdminDb.collection("books").doc("63f16646").set(validBookPayload(ADMIN_UID))
  );
  await assertFails(
    spoofedAdminDb.collection("settings").doc("payment").set({
      cardNumber: "8600 1234 5678 9012",
      cardHolder: "Abdurashid",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Verified admin writes payment settings & book
  await assertSucceeds(
    verifiedAdminDb.collection("settings").doc("payment").set({
      cardNumber: "8600 1234 5678 9012",
      cardHolder: "Abdurashid Baxtiyorov",
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertSucceeds(
    verifiedAdminDb.collection("books").doc("63f16646").set(validBookPayload(ADMIN_UID))
  );

  // Customer can read settings/payment, cannot modify
  await assertSucceeds(aliceDb.collection("settings").doc("payment").get());
  await assertFails(
    aliceDb.collection("settings").doc("payment").update({
      cardNumber: "9860 0000 0000 0000",
      updatedAt: new Date(Date.now() - 500),
    })
  );
});

test("Checkout payment enforcement: cash only for pickup; card_transfer requires receiptUrl", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();

  // Cash on BTS or Shafyor must fail
  await assertFails(
    aliceDb.collection("orders").doc("ord_bad_cash").set(
      validPickupCashOrderPayload(ALICE_UID, { deliveryType: "bts" })
    )
  );
  await assertFails(
    aliceDb.collection("orders").doc("ord_bad_shafyor").set(
      validPickupCashOrderPayload(ALICE_UID, { deliveryType: "shafyor" })
    )
  );

  // Card transfer without receipt must fail
  await assertFails(
    aliceDb.collection("orders").doc("ord_no_receipt").set(
      validCardOrderPayload(ALICE_UID, { receiptUrl: "" })
    )
  );

  // Valid pickup+cash and card_transfer+receipt succeed
  await assertSucceeds(
    aliceDb.collection("orders").doc("ord_pickup").set(validPickupCashOrderPayload(ALICE_UID))
  );
  await assertSucceeds(
    aliceDb.collection("orders").doc("ord_bts").set(validCardOrderPayload(ALICE_UID))
  );
});

test("Receipt rejection by admin & customer receipt re-upload workflow", async () => {
  const adminDb = adminContext(true).firestore();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();

  const orderRef = aliceDb.collection("orders").doc("ord_receipt_1");
  await assertSucceeds(orderRef.set(validCardOrderPayload(ALICE_UID)));

  // Admin rejects receipt with reason
  await assertSucceeds(
    adminDb.collection("orders").doc("ord_receipt_1").update({
      status: "rejected",
      rejectReason: "Chekda summa notoʻgʻri koʻrsatilgan",
      statusHistory: ["payment_review||Yuklandi", "rejected||Chekda summa notoʻgʻri koʻrsatilgan"],
      updatedAt: new Date(Date.now() - 800),
    })
  );

  // Another user cannot re-upload receipt
  await assertFails(
    bobDb.collection("orders").doc("ord_receipt_1").update({
      status: "payment_review",
      receiptUrl: "https://firebasestorage.googleapis.com/v0/b/test/o/receipts%2Fhack.jpg",
      rejectReason: "",
      statusHistory: ["payment_review||Hack"],
      updatedAt: new Date(Date.now() - 700),
    })
  );

  // Owner re-uploads receipt cleanly -> back to payment_review
  await assertSucceeds(
    orderRef.update({
      status: "payment_review",
      receiptUrl: "https://firebasestorage.googleapis.com/v0/b/test/o/receipts%2Ford_new.jpg",
      rejectReason: "",
      statusHistory: [
        "payment_review||Yuklandi",
        "rejected||Chekda summa notoʻgʻri koʻrsatilgan",
        "payment_review||Yangi chek yuklandi",
      ],
      updatedAt: new Date(Date.now() - 600),
    })
  );

  // Admin confirms and ships with trackingCode
  await assertSucceeds(
    adminDb.collection("orders").doc("ord_receipt_1").update({
      status: "confirmed",
      statusHistory: ["payment_review||New", "confirmed||Toʻlov tasdiqlandi"],
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertSucceeds(
    adminDb.collection("orders").doc("ord_receipt_1").update({
      status: "on_the_way",
      trekCode: "BTS-771122",
      trackingCode: "BTS-771122",
      statusHistory: ["payment_review||New", "confirmed||OK", "on_the_way||BTS"],
      updatedAt: new Date(Date.now() - 400),
    })
  );
  await assertSucceeds(
    adminDb.collection("orders").doc("ord_receipt_1").update({
      status: "delivered",
      estimatedDelivery: "Yetkazib berildi",
      statusHistory: ["delivered||Topshirildi"],
      updatedAt: new Date(Date.now() - 300),
    })
  );
});

test("Phone-keyed user profile & pending_checkouts security", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = new Date(Date.now() - 1000);

  // Alice saves phone-keyed profile +998901112233
  await assertSucceeds(
    aliceDb.collection("users").doc("+998901112233").set({
      userId: ALICE_UID,
      fullName: "Ali",
      phone: "+998901112233",
      region: "Fargʻona viloyati",
      district: "Quva tumani",
      address: "Markaz",
      role: "customer",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Bob cannot read or overwrite Alice's phone doc or elevate role
  await assertFails(bobDb.collection("users").doc("+998901112233").get());
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      fullName: "Ali",
      role: "admin",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Pending checkout create/read/delete by owner only
  await assertSucceeds(
    aliceDb.collection("pending_checkouts").doc("chk_abc123").set({
      userId: ALICE_UID,
      userPhone: "+998901112233",
      recipientName: "Ali",
      region: "Fargʻona viloyati",
      district: "Quva tumani",
      address: "Markaz",
      items: ["b1||Atom odatlar||Jeyms Klir||1||50000"],
      itemCount: 1,
      totalUzs: 50000,
      createdAt: now,
    })
  );
  await assertFails(bobDb.collection("pending_checkouts").doc("chk_abc123").get());
  await assertSucceeds(aliceDb.collection("pending_checkouts").doc("chk_abc123").get());
});
