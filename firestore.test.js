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
const DATE_KEY = "2026-12-14";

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

function validGoalsPayload(uid, now) {
  return {
    userId: uid,
    displayName: "Alice Runner",
    calorieTarget: 2200,
    proteinTargetG: 140,
    carbsTargetG: 240,
    fatTargetG: 70,
    stepsTarget: 10000,
    activeCaloriesTarget: 550,
    activeMinutesTarget: 45,
    waterTargetMl: 2500,
    targetWeightKg: 64.5,
    goalFocus: "MAINTAIN",
    createdAt: now,
    updatedAt: now,
  };
}

function validFoodPayload(uid, now) {
  return {
    userId: uid,
    dateKey: DATE_KEY,
    name: "Avocado Toast & Eggs",
    mealType: "BREAKFAST",
    calories: 420,
    proteinG: 22,
    carbsG: 34,
    fatG: 21,
    servingLabel: "2 slices",
    notes: "Sourdough with poached eggs",
    createdAt: now,
    updatedAt: now,
  };
}

function validDailyActivityPayload(uid, dateKey, now) {
  return {
    userId: uid,
    dateKey,
    steps: 8420,
    activeCaloriesBurned: 410,
    activeMinutes: 42,
    distanceMeters: 6200,
    avgHeartRateBpm: 74,
    waterMl: 1500,
    sourceLabel: "Health Connect (Smartwatch)",
    syncedAtEpochMs: Date.now(),
    createdAt: now,
    updatedAt: now,
  };
}

function validWorkoutPayload(uid, now) {
  return {
    userId: uid,
    dateKey: DATE_KEY,
    title: "Morning Tempo Run",
    activityType: "RUNNING",
    durationMinutes: 35,
    caloriesBurned: 340,
    avgHeartRateBpm: 148,
    sourceLabel: "Health Connect (Smartwatch)",
    externalRecordId: "hc_session_abc123",
    createdAt: now,
    updatedAt: now,
  };
}

test("Unauthenticated user cannot read or write any collection", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const past = new Date(Date.now() - 2000);

  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).set(validGoalsPayload(ALICE_UID, past)));
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("foodLogs").get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("heartRateLogs").get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("weightLogs").get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("errorReports").get());
});

test("UserGoals: create, partial update including targetWeightKg, and cross-user isolation", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const past = new Date(Date.now() - 10000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set(validGoalsPayload(ALICE_UID, past))
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      calorieTarget: 2000,
      targetWeightKg: 63.0,
      goalFocus: "FAT_LOSS",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      isAdmin: true,
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());
});

test("FoodLogs, DailyActivities & Workouts: create, query, and isolation", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const past = new Date(Date.now() - 10000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("foodLogs").doc("meal_1").set(validFoodPayload(ALICE_UID, past))
  );
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("foodLogs").where("dateKey", "==", DATE_KEY).get()
  );
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("dailyActivities").doc(DATE_KEY).set(
      validDailyActivityPayload(ALICE_UID, DATE_KEY, past)
    )
  );
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("workouts").doc("hc_session_abc123").set(
      validWorkoutPayload(ALICE_UID, past)
    )
  );
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("foodLogs").doc("meal_1").get()
  );
});

test("HeartRateLogs & WeightLogs: create, bounds, queries, and cross-user denial", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const past = new Date(Date.now() - 10000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("heartRateLogs").doc("hr_1").set({
      userId: ALICE_UID,
      dateKey: DATE_KEY,
      bpm: 64,
      contextLabel: "RESTING",
      sourceLabel: "Manual Log",
      recordedAtEpochMs: Date.now(),
      createdAt: past,
      updatedAt: past,
    })
  );

  // Out-of-bounds heart rate must fail
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("heartRateLogs").doc("hr_bad").set({
      userId: ALICE_UID,
      dateKey: DATE_KEY,
      bpm: 400,
      contextLabel: "RESTING",
      sourceLabel: "Manual Log",
      recordedAtEpochMs: Date.now(),
      createdAt: past,
      updatedAt: past,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("weightLogs").doc("w_1").set({
      userId: ALICE_UID,
      dateKey: DATE_KEY,
      weightKg: 68.4,
      bodyFatPercent: 18.5,
      notes: "Morning weigh-in",
      sourceLabel: "Manual Log",
      recordedAtEpochMs: Date.now(),
      createdAt: past,
      updatedAt: past,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("weightLogs").orderBy("recordedAtEpochMs", "desc").limit(30).get()
  );
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("weightLogs").doc("w_1").get()
  );
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("heartRateLogs").get()
  );
});

test("ErrorReports: owner create/list/delete allowed, update forbidden, cross-user denied", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const past = new Date(Date.now() - 5000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("errorReports").doc("rep_1").set({
      userId: ALICE_UID,
      category: "SYNC_ISSUE",
      title: "Watch did not sync",
      description: "Health Connect returned empty steps for today.",
      diagnosticLog: "[SYNC] Empty steps response",
      appVersion: "1.0",
      deviceModel: "Pixel 9",
      status: "SUBMITTED",
      createdAt: past,
      updatedAt: past,
    })
  );

  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("errorReports").doc("rep_1").update({
      status: "RESOLVED",
    })
  );

  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("errorReports").doc("rep_1").get()
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("errorReports").doc("rep_1").delete()
  );
});
