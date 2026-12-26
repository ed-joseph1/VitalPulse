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
      waterUnit: "OZ",
      goalFocus: "FAT_LOSS",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      waterUnit: "ML",
      weightUnit: "LB",
      updatedAt: new Date(Date.now() - 800),
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      weightUnit: "KG",
      updatedAt: new Date(Date.now() - 750),
    })
  );

  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      waterUnit: "GALLONS",
      updatedAt: new Date(Date.now() - 700),
    })
  );

  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      weightUnit: "STONES",
      updatedAt: new Date(Date.now() - 650),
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

test("FoodLogs extended nutrition fields & Restaurants owner isolation", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const past = new Date(Date.now() - 5000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("foodLogs").doc("scan_1").set({
      userId: ALICE_UID,
      dateKey: DATE_KEY,
      name: "Sparkling Water Lime",
      mealType: "SNACK",
      calories: 5,
      proteinG: 0,
      carbsG: 1,
      fatG: 0,
      sugarsG: 0,
      saturatedFatG: 0,
      sodiumMg: 10,
      barcode: "0049000050103",
      brand: "PureSpring",
      sourceType: "BARCODE",
      servingLabel: "1 can (355 ml)",
      createdAt: past,
      updatedAt: past,
    })
  );

  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("foodLogs").doc("scan_bad").set({
      userId: ALICE_UID,
      dateKey: DATE_KEY,
      name: "Invalid Sugar",
      mealType: "SNACK",
      calories: 100,
      proteinG: 0,
      carbsG: 10,
      fatG: 0,
      sugarsG: 5000,
      servingLabel: "1 serving",
      createdAt: past,
      updatedAt: past,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("restaurants").doc("rest_1").set({
      userId: ALICE_UID,
      name: "Chipotle",
      cuisine: "Mexican Grill",
      favoriteOrder: "Chicken burrito bowl, brown rice, black beans",
      menuCacheJson: "[]",
      createdAt: past,
      updatedAt: past,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("restaurants").doc("rest_1").update({
      favoriteOrder: "Steak salad bowl",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("restaurants").doc("rest_1").get()
  );
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("restaurants").get()
  );
});

test("DailyActivities body fat/distance breakdown, Workout GPS route fields & immutable SyncLogs", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const past = new Date(Date.now() - 5000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("dailyActivities").doc(DATE_KEY).set({
      ...validDailyActivityPayload(ALICE_UID, DATE_KEY, past),
      bodyFatPercent: 18.2,
      distanceByActivityJson: JSON.stringify({ Running: 4200, Walking: 2000 }),
    })
  );

  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("dailyActivities").doc("2026-12-15").set({
      ...validDailyActivityPayload(ALICE_UID, "2026-12-15", past),
      bodyFatPercent: 95.0,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("workouts").doc("hc_gps_run_1").set({
      ...validWorkoutPayload(ALICE_UID, past),
      distanceMeters: 4200,
      steps: 4950,
      routePointsJson: JSON.stringify([{ lat: 37.7749, lng: -122.4194, t: 1000 }]),
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("syncLogs").doc("sync_1").set({
      userId: ALICE_UID,
      dateKey: DATE_KEY,
      syncedAtEpochMs: Date.now(),
      sourceLabel: "Health Connect · Fit",
      hasChanges: true,
      summaryText: "3 changes synced (+420 steps, +0.35 km, Body fat 18.2%)",
      changesJson: JSON.stringify(["+420 steps", "+0.35 km distance", "Body fat: 18.2%"]),
      createdAt: past,
      updatedAt: past,
    })
  );

  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("syncLogs").doc("sync_1").update({
      summaryText: "Tampered",
    })
  );

  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("syncLogs").doc("sync_1").get()
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("syncLogs").doc("sync_1").delete()
  );
});


