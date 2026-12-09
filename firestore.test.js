const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_123";
const BOB_UID = "bob_456";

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

function pastDate(offsetMs = 5000) {
  return new Date(Date.now() - offsetMs);
}

function validDonorPayload(uid, overrides = {}) {
  const now = pastDate(5000);
  return {
    userId: uid,
    fullName: "Elena Vance",
    bloodType: "O-",
    city: "San Francisco",
    phone: "415-555-0192",
    age: 29,
    weightKg: 64,
    screeningPassed: true,
    availableToDonate: true,
    smsAlertsEnabled: true,
    totalDonations: 2,
    lastScreenedAt: now,
    createdAt: now,
    updatedAt: now,
    ...overrides,
  };
}

function validScreeningPayload(uid, overrides = {}) {
  return {
    userId: uid,
    ageYears: 29,
    weightKg: 64,
    recentTravelRisk: false,
    medicalConditionRisk: false,
    recentDonationWithin56Days: false,
    eligible: true,
    deferralReason: "",
    createdAt: pastDate(4000),
    ...overrides,
  };
}

function validBloodRequestPayload(uid, overrides = {}) {
  const now = pastDate(5000);
  return {
    requesterId: uid,
    requesterName: "UCSF Blood Bank",
    hospitalName: "UCSF Medical Center",
    city: "San Francisco",
    bloodType: "O-",
    urgency: "CRITICAL",
    unitsNeeded: 4,
    unitsFulfilled: 0,
    pledgeCount: 0,
    status: "OPEN",
    active: true,
    notes: "Trauma bay standby",
    createdAt: now,
    updatedAt: now,
    ...overrides,
  };
}

function validStationPayload(uid, overrides = {}) {
  const now = pastDate(5000);
  return {
    createdBy: uid,
    name: "Mission Bay Blood Center",
    city: "San Francisco",
    address: "550 16th St, San Francisco, CA",
    latitude: 37.7676,
    longitude: -122.3911,
    hours: "08:00 AM - 08:00 PM",
    contactLabel: "(415) 555-0140",
    availableBloodTypes: ["O+", "O-", "A+"],
    unitsOPlus: 18,
    unitsOMinus: 6,
    unitsAPlus: 14,
    unitsAMinus: 4,
    unitsBPlus: 9,
    unitsBMinus: 2,
    unitsABPlus: 5,
    unitsABMinus: 1,
    publicListed: true,
    createdAt: now,
    updatedAt: now,
    ...overrides,
  };
}

test("Unauthenticated users are denied across all PulseLink collections", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("donors").doc(ALICE_UID).get());
  await assertFails(
    unauthDb.collection("donors").doc(ALICE_UID).set(validDonorPayload(ALICE_UID))
  );
  await assertFails(
    unauthDb.collection("blood_requests").where("active", "==", true).get()
  );
  await assertFails(
    unauthDb.collection("stations").where("publicListed", "==", true).get()
  );
});

test("Donor profile: requires screeningPassed=true, strict PII ownership, and rejects @DocumentId or ghost fields", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();

  // Must pass screening before creating profile
  await assertFails(
    aliceDb
      .collection("donors")
      .doc(ALICE_UID)
      .set(validDonorPayload(ALICE_UID, { screeningPassed: false }))
  );

  // Underweight or underage rejected
  await assertFails(
    aliceDb
      .collection("donors")
      .doc(ALICE_UID)
      .set(validDonorPayload(ALICE_UID, { weightKg: 45 }))
  );

  // Reject @DocumentId `id` field or ghost fields
  await assertFails(
    aliceDb
      .collection("donors")
      .doc(ALICE_UID)
      .set(validDonorPayload(ALICE_UID, { id: ALICE_UID }))
  );

  // Valid donor profile creation succeeds
  await assertSucceeds(
    aliceDb.collection("donors").doc(ALICE_UID).set(validDonorPayload(ALICE_UID))
  );

  // Bob cannot read or modify Alice's private donor PII
  await assertFails(bobDb.collection("donors").doc(ALICE_UID).get());
  await assertFails(
    bobDb.collection("donors").doc(ALICE_UID).update({ availableToDonate: false })
  );

  // Alice can partially update availability while preserving createdAt
  await assertSucceeds(
    aliceDb.collection("donors").doc(ALICE_UID).update({
      availableToDonate: false,
      updatedAt: pastDate(1000),
    })
  );

  // Alice cannot mutate immutable createdAt
  await assertFails(
    aliceDb.collection("donors").doc(ALICE_UID).update({
      createdAt: pastDate(500),
      updatedAt: pastDate(500),
    })
  );
});

test("Pre-screening health questionnaire logs are isolated per user", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();

  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("screenings")
      .doc("scr_1")
      .set(validScreeningPayload(ALICE_UID))
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("screenings").get()
  );

  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("screenings").get()
  );
});

test("SMS alert logs: strict per-user ownership and status transitions", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = pastDate(3000);

  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("sms_alerts")
      .doc("req_1")
      .set({
        userId: ALICE_UID,
        requestId: "req_1",
        city: "San Francisco",
        hospitalName: "UCSF Medical Center",
        bloodType: "O-",
        recipientMasked: "***0192",
        messagePreview: "CRITICAL: UCSF Medical Center in San Francisco urgently needs O- blood.",
        status: "SENT",
        providerSid: "SM1234567890",
        errorDetail: "",
        createdAt: now,
        updatedAt: now,
      })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("sms_alerts").get()
  );
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("sms_alerts").get()
  );
});

test("Blood requests: filtered active/requester queries succeed, unfiltered fail, and atomic pledge batch works", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();

  await assertSucceeds(
    aliceDb
      .collection("blood_requests")
      .doc("req_1")
      .set(validBloodRequestPayload(ALICE_UID))
  );

  // Filtered queries matching rules succeed
  await assertSucceeds(
    bobDb.collection("blood_requests").where("active", "==", true).get()
  );
  await assertSucceeds(
    aliceDb.collection("blood_requests").where("requesterId", "==", ALICE_UID).get()
  );

  // Unfiltered top-level list fails
  await assertFails(bobDb.collection("blood_requests").get());

  // Non-owner cannot alter notes or cancel
  await assertFails(
    bobDb.collection("blood_requests").doc("req_1").update({
      status: "CANCELLED",
      active: false,
      updatedAt: pastDate(1000),
    })
  );

  // Non-atomic increment without creating pledge document fails (existsAfter guard)
  await assertFails(
    bobDb.collection("blood_requests").doc("req_1").update({
      unitsFulfilled: 1,
      pledgeCount: 1,
      status: "IN_PROGRESS",
      active: true,
      updatedAt: pastDate(1000),
    })
  );

  // Atomic WriteBatch creating Bob's pledge + incrementing req_1 succeeds
  const now = pastDate(1000);
  const batch = bobDb.batch();
  const reqRef = bobDb.collection("blood_requests").doc("req_1");
  const pledgeRef = reqRef.collection("pledges").doc(BOB_UID);
  batch.set(pledgeRef, {
    requestId: "req_1",
    requesterId: ALICE_UID,
    donorId: BOB_UID,
    donorName: "Bob Lee",
    donorBloodType: "O-",
    hospitalName: "UCSF Medical Center",
    city: "San Francisco",
    status: "PLEDGED",
    createdAt: now,
    updatedAt: now,
  });
  batch.update(reqRef, {
    unitsFulfilled: 1,
    pledgeCount: 1,
    status: "IN_PROGRESS",
    active: true,
    updatedAt: now,
  });
  await assertSucceeds(batch.commit());

  // Bob can query his own pledges via collectionGroup
  await assertSucceeds(
    bobDb.collectionGroup("pledges").where("donorId", "==", BOB_UID).get()
  );

  // Alice (requester) marks req_1 FULFILLED; subsequent updates are locked
  await assertSucceeds(
    aliceDb.collection("blood_requests").doc("req_1").update({
      status: "FULFILLED",
      active: false,
      updatedAt: pastDate(500),
    })
  );
  await assertFails(
    aliceDb.collection("blood_requests").doc("req_1").update({
      status: "OPEN",
      active: true,
      updatedAt: pastDate(200),
    })
  );
});

test("Donation stations: filtered publicListed queries succeed, unfiltered fail, and owner updates work", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();

  await assertSucceeds(
    aliceDb
      .collection("stations")
      .doc("station_sf_1")
      .set(validStationPayload(ALICE_UID))
  );

  await assertSucceeds(
    bobDb.collection("stations").where("publicListed", "==", true).get()
  );
  await assertFails(bobDb.collection("stations").get());

  // Bob cannot modify Alice's station
  await assertFails(
    bobDb.collection("stations").doc("station_sf_1").update({
      unitsOMinus: 20,
      updatedAt: pastDate(500),
    })
  );

  // Alice can update blood inventory on her station
  await assertSucceeds(
    aliceDb.collection("stations").doc("station_sf_1").update({
      unitsOMinus: 10,
      updatedAt: pastDate(500),
    })
  );
});
