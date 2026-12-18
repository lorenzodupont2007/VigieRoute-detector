const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_driver_1";
const BOB_UID = "bob_driver_2";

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

function validHazardPayload(uid, overrides = {}) {
  const now = new Date(Date.now() - 2000);
  return {
    userId: uid,
    type: "POTHOLE",
    severity: "SEVERE",
    status: "ACTIVE",
    visibility: "PUBLIC",
    latitude: 48.8566,
    longitude: 2.3522,
    roadName: "Avenue de la Republique",
    description: "Nid-de-poule profond voie droite",
    confidence: 88,
    confirmations: 1,
    source: "CAMERA_AUTO",
    createdAt: now,
    updatedAt: now,
    ...overrides,
  };
}

test("Unauthenticated user cannot read or write hazards or user private collections", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(
    unauthDb.collection("hazards").where("visibility", "==", "PUBLIC").get()
  );
  await assertFails(
    unauthDb.collection("hazards").doc("haz_1").set(validHazardPayload(ALICE_UID))
  );
  await assertFails(
    unauthDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("alert_configs")
      .doc("default")
      .get()
  );
});

test("Authenticated driver can create, query, confirm, and owner-resolve hazards", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();

  // Create valid hazard (no 'id' key)
  await assertSucceeds(
    aliceDb.collection("hazards").doc("haz_1").set(validHazardPayload(ALICE_UID))
  );

  // Reject extra 'id' key or ghost field
  await assertFails(
    aliceDb
      .collection("hazards")
      .doc("haz_ghost")
      .set(validHazardPayload(ALICE_UID, { id: "haz_ghost" }))
  );

  // Reject spoofed userId
  await assertFails(
    aliceDb
      .collection("hazards")
      .doc("haz_spoof")
      .set(validHazardPayload(BOB_UID))
  );

  // Collaborative query aligned with rules
  await assertSucceeds(
    bobDb.collection("hazards").where("visibility", "==", "PUBLIC").get()
  );

  // Unfiltered query without visibility filter must fail
  await assertFails(bobDb.collection("hazards").get());

  // Another driver can confirm (+1 confirmations only)
  await assertSucceeds(
    bobDb.collection("hazards").doc("haz_1").update({
      confirmations: 2,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Another driver cannot edit severity or status
  await assertFails(
    bobDb.collection("hazards").doc("haz_1").update({
      status: "RESOLVED",
      updatedAt: new Date(Date.now() - 400),
    })
  );

  // Owner resolves hazard (terminal state)
  await assertSucceeds(
    aliceDb.collection("hazards").doc("haz_1").update({
      status: "RESOLVED",
      updatedAt: new Date(Date.now() - 300),
    })
  );

  // Terminal state locking: no updates allowed after RESOLVED
  await assertFails(
    bobDb.collection("hazards").doc("haz_1").update({
      confirmations: 3,
      updatedAt: new Date(Date.now() - 100),
    })
  );
});

test("Private PII alert_configs, dispatch_logs, and trips are strictly user-isolated", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = new Date(Date.now() - 2000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("alert_configs").doc("default").set({
      userId: ALICE_UID,
      smsPhone: "+33612345678",
      emailAddress: "voirie@mairie.fr",
      workzonePhone: "+33698765432",
      workzoneEmail: "chantier@btp.fr",
      autoAudioAlerts: true,
      autoWorkzoneWarning: true,
      alertRadiusMeters: 250,
      sensitivityLevel: 2,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Bob cannot read or write Alice's private PII alert_configs
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("alert_configs").doc("default").get()
  );
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("alert_configs").get()
  );

  // Alice can log dispatch & trip
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("dispatch_logs").doc("log_1").set({
      userId: ALICE_UID,
      channel: "WORKZONE_SOS",
      recipient: "+33698765432",
      subject: "Danger imminent chantier",
      messageSummary: "Nid-de-poule critique détecté à 45m du chantier",
      latitude: 48.8566,
      longitude: 2.3522,
      createdAt: now,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("trips").doc("trip_1").set({
      userId: ALICE_UID,
      originLabel: "Position actuelle",
      destinationLabel: "Zone Industrielle Nord",
      directDistanceMeters: 3400,
      reroutedDistanceMeters: 3850,
      hazardsAvoided: 4,
      safetyScore: 94,
      createdAt: now,
    })
  );

  // Future timestamp rejected
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("trips").doc("trip_future").set({
      userId: ALICE_UID,
      originLabel: "A",
      destinationLabel: "B",
      directDistanceMeters: 1000,
      reroutedDistanceMeters: 1200,
      hazardsAvoided: 2,
      safetyScore: 90,
      createdAt: new Date(Date.now() + 60000),
    })
  );
});
