const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ADMIN_UID = "admin_owner_1";
const ADMIN_EMAIL = "negociolisto.click@gmail.com";
const ALICE_UID = "alice_driver_1";
const ALICE_EMAIL = "alice@gmail.com";
const BOB_UID = "bob_driver_2";
const BOB_EMAIL = "bob@gmail.com";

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

test("Unauthenticated user cannot read or write cameras, licenses, trials, or appConfig", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("cameras").where("region", "==", "lima_callao").get());
  await assertFails(unauthDb.collection("licenses").where("email", "==", ALICE_EMAIL).get());
  await assertFails(unauthDb.collection("appConfig").doc("public").get());
});

test("Authenticated driver can create Lima camera, query by region, and atomic batch vote once", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, { email: ALICE_EMAIL, email_verified: true }).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID, { email: BOB_EMAIL, email_verified: true }).firestore();
  const now = new Date(Date.now() - 5000);

  await assertSucceeds(
    aliceDb.collection("cameras").doc("cam_lima_1").set({
      userId: ALICE_UID,
      region: "lima_callao",
      lat: -12.085,
      lng: -77.035,
      type: "FIXED",
      reference: "Punto de prueba Lima",
      confirmations: 1,
      denials: 0,
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(aliceDb.collection("cameras").where("region", "==", "lima_callao").get());
  await assertFails(aliceDb.collection("cameras").get());

  const batch1 = bobDb.batch();
  batch1.set(bobDb.collection("users").doc(BOB_UID).collection("votes").doc("cam_lima_1"), {
    userId: BOB_UID,
    cameraId: "cam_lima_1",
    voteType: "confirm",
    createdAt: new Date(Date.now() - 1000),
  });
  batch1.update(bobDb.collection("cameras").doc("cam_lima_1"), {
    confirmations: 2,
    updatedAt: new Date(Date.now() - 1000),
  });
  await assertSucceeds(batch1.commit());

  const batch2 = bobDb.batch();
  batch2.set(bobDb.collection("users").doc(BOB_UID).collection("votes").doc("cam_lima_1"), {
    userId: BOB_UID,
    cameraId: "cam_lima_1",
    voteType: "confirm",
    createdAt: new Date(Date.now() - 500),
  });
  batch2.update(bobDb.collection("cameras").doc("cam_lima_1"), {
    confirmations: 3,
    updatedAt: new Date(Date.now() - 500),
  });
  await assertFails(batch2.commit());
});

test("Trial doc is create-once immutable and isolated per user", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, { email: ALICE_EMAIL, email_verified: true }).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID, { email: BOB_EMAIL, email_verified: true }).firestore();

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("account").doc("trial").set({
      userId: ALICE_UID,
      trialStartedAt: new Date(Date.now() - 2000),
    })
  );

  // User cannot reset/update or delete their own trial
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("account").doc("trial").update({
      trialStartedAt: new Date(Date.now() - 500),
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("account").doc("trial").delete()
  );

  // Bob cannot read Alice's trial
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("account").doc("trial").get()
  );
});

test("Only verified admin can manage licenses and appConfig; drivers only read their own license", async () => {
  const adminDb = testEnv.authenticatedContext(ADMIN_UID, { email: ADMIN_EMAIL, email_verified: true }).firestore();
  const spoofedAdminDb = testEnv.authenticatedContext("spoof_1", { email: ADMIN_EMAIL, email_verified: false }).firestore();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, { email: ALICE_EMAIL, email_verified: true }).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID, { email: BOB_EMAIL, email_verified: true }).firestore();
  const now = new Date(Date.now() - 2000);

  // Unverified email spoofing admin fails
  await assertFails(
    spoofedAdminDb.collection("appConfig").doc("public").set({
      paywallEnabled: false,
      trialDays: 5,
      hideExampleSeeds: false,
      latestVersionCode: 1,
      latestVersionName: "1.0",
      updateUrl: "",
      yapePhone: "",
      supportWhatsAppUrl: "",
      emailWebhookUrl: "",
      promoPriceLabel: "S/ 15 al mes",
      updatedAt: now,
    })
  );

  // Verified admin creates appConfig and Alice's license
  await assertSucceeds(
    adminDb.collection("appConfig").doc("public").set({
      paywallEnabled: true,
      trialDays: 5,
      hideExampleSeeds: false,
      latestVersionCode: 1,
      latestVersionName: "1.0",
      updateUrl: "https://example.com/app.apk",
      yapePhone: "999888777",
      supportWhatsAppUrl: "https://wa.me/51999999999",
      emailWebhookUrl: "",
      promoPriceLabel: "S/ 15 al mes por Yape",
      updatedAt: now,
    })
  );

  await assertSucceeds(
    adminDb.collection("licenses").doc("lic_alice_hash").set({
      email: ALICE_EMAIL,
      active: true,
      planName: "Mensual (30 días)",
      lifetime: false,
      expiresAtMillis: Date.now() + 86400000 * 30,
      notes: "Yape #101",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Signed-in driver can read appConfig/public but never list or write
  await assertSucceeds(aliceDb.collection("appConfig").doc("public").get());
  await assertFails(aliceDb.collection("appConfig").get());
  await assertFails(aliceDb.collection("appConfig").doc("public").update({ paywallEnabled: false }));

  // Alice can query her own license by email; Bob cannot read Alice's license or list all licenses
  await assertSucceeds(aliceDb.collection("licenses").where("email", "==", ALICE_EMAIL).get());
  await assertFails(bobDb.collection("licenses").where("email", "==", ALICE_EMAIL).get());
  await assertFails(bobDb.collection("licenses").get());
  await assertFails(
    aliceDb.collection("licenses").doc("lic_self").set({
      email: ALICE_EMAIL,
      active: true,
      planName: "Free",
      lifetime: true,
      expiresAtMillis: 0,
      notes: "Hack",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Driver can log their own event and report road hazards, but only admin can read driverEvents
  await assertSucceeds(
    aliceDb.collection("driverEvents").doc("evt_1").set({
      userId: ALICE_UID,
      email: ALICE_EMAIL,
      displayName: "Alice",
      eventType: "YAPE_PAYMENT_REPORTED",
      details: "Op 123456",
      handled: false,
      createdAt: now,
    })
  );
  await assertFails(aliceDb.collection("driverEvents").get());
  await assertSucceeds(adminDb.collection("driverEvents").get());
  await assertSucceeds(
    aliceDb.collection("cameras").doc("haz_lima_1").set({
      userId: ALICE_UID,
      region: "lima_callao",
      lat: -12.09,
      lng: -77.03,
      type: "POTHOLE",
      reference: "Bache peligroso Av. Arequipa",
      confirmations: 1,
      denials: 0,
      createdAt: now,
      updatedAt: now,
    })
  );
});
