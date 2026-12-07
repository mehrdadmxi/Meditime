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

test("Unauthenticated user: cannot read or write user medicines or profiles", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("medicines").get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("profiles").get());
});

test("Authenticated owner: can create and read own family profile and medicine", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const now = new Date();

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("profiles").doc("prof_1").set({
      userId: ALICE_UID,
      name: "Mina",
      role: "OWNER",
      caregiverAlertsEnabled: true,
      consentGranted: true,
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("medicines").doc("med_1").set({
      userId: ALICE_UID,
      profileId: "prof_1",
      name: "Metformin",
      type: "TABLET",
      dosageAmount: 1,
      dosageUnit: "tablet",
      frequencyType: "TWICE_DAILY",
      scheduleSummary: "08:00, 20:00",
      stockQuantity: 30,
      stockUnit: "tablet",
      refillThreshold: 5,
      isActive: true,
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("medicines").get()
  );
});

test("Cross-user isolation: Bob cannot read or write Alice's medicines or doses", async () => {
  const now = new Date();
  await testEnv.withSecurityRulesDisabled(async (context) => {
    await context.firestore().collection("users").doc(ALICE_UID).collection("medicines").doc("med_1").set({
      userId: ALICE_UID,
      profileId: "prof_1",
      name: "Vitamin D",
      type: "CAPSULE",
      dosageAmount: 1,
      dosageUnit: "capsule",
      frequencyType: "ONCE_DAILY",
      stockQuantity: 20,
      refillThreshold: 4,
      isActive: true,
      createdAt: now,
      updatedAt: now,
    });
  });

  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("medicines").doc("med_1").get()
  );
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("medicines").get()
  );
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("doses").doc("dose_1").set({
      userId: BOB_UID,
      medicineId: "med_1",
      profileId: "prof_1",
      medicineName: "Vitamin D",
      dosageLabel: "1 capsule",
      scheduledDate: "2026-11-15",
      scheduledTime: "09:00",
      status: "TAKEN",
      takenAtMillis: 1700000000000,
      reminderAttempts: 1,
      createdAt: now,
      updatedAt: now,
    })
  );
});

test("Shadow update & invalid enum rejection: rejects extra ghost field and invalid dose status", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const now = new Date();

  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("profiles").doc("prof_bad").set({
      userId: ALICE_UID,
      name: "Mina",
      role: "OWNER",
      caregiverAlertsEnabled: true,
      consentGranted: true,
      isAdmin: true,
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("doses").doc("dose_bad").set({
      userId: ALICE_UID,
      medicineId: "med_1",
      profileId: "prof_1",
      medicineName: "Metformin",
      dosageLabel: "1 tablet",
      scheduledDate: "2026-11-15",
      scheduledTime: "08:00",
      status: "INVALID_STATUS",
      takenAtMillis: 0,
      reminderAttempts: 0,
      createdAt: now,
      updatedAt: now,
    })
  );
});
