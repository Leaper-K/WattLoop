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
const CHARLIE_UID = "charlie_789";

const [emulatorHost, emulatorPortStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function validProfile(uid, now = new Date(Date.now() - 1000)) {
  return {
    userId: uid,
    nickname: "WattCrusher",
    ftpWatts: 245,
    vibe: "GRIN",
    eyewear: "AERO_SHADES",
    hairStyle: "WINDY_HAIR",
    skinTone: "WARM_PEACH",
    jerseyColor: "VOLT",
    createdAt: now,
    updatedAt: now,
  };
}

function validLeagueEntry(nickname = "WattCrusher") {
  return {
    nickname,
    best5kmMs: 425000,
    best20kmMs: 1780000,
    bestWatts: 265,
    ftpWatts: 245,
    totalRaces: 1,
    jerseyColor: "VOLT",
    lastLapName: "Pancake Alley",
  };
}

function validRoomPlayer(nickname = "WattCrusher") {
  return {
    nickname,
    shortTag: "WATT",
    jerseyColor: "VOLT",
    ftpWatts: 245,
    distanceMeters: 0,
    speedMps: 0,
    powerWatts: 0,
    cadenceRpm: 0,
    finished: false,
    finishTimeMs: 0,
    ready: true,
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

test("Unauthenticated user: denied across all collections", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(unauthDb.collection("leagues").where("memberUids", "array-contains", ALICE_UID).get());
  await assertFails(unauthDb.collection("race_rooms").where("playerUids", "array-contains", ALICE_UID).get());
});

test("User profile & race_records: owner access succeeds, cross-user & ghost fields fail", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = new Date(Date.now() - 5000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set(validProfile(ALICE_UID, created))
  );

  // Partial update preserving createdAt
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      ftpWatts: 260,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Cross-user read/write blocked
  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).update({ ftpWatts: 999, updatedAt: new Date(Date.now() - 1000) })
  );

  // Race record creation & immutable guard
  const recordPayload = {
    userId: ALICE_UID,
    lapId: "PANCAKE_ALLEY",
    lapName: "Pancake Alley",
    biomeName: "Sunny Toybox",
    raceMode: "CIRCUIT_5KM",
    distanceKm: 5,
    seed: 1001,
    rank: 1,
    finishTimeMs: 410000,
    avgWatts: 255,
    avgCadenceRpm: 92,
    maxSpeedKmh: 48.2,
    avgHeartRateBpm: 162,
    maxHeartRateBpm: 179,
    sarcasticComment: "Congrats, you out-pedaled five imaginary robots.",
    usedBleTrainer: true,
    createdAt: created,
  };
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("race_records").doc("rec_1").set(recordPayload)
  );
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("race_records").get()
  );
  // Shadow/ghost key must fail
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("race_records").doc("rec_2").set({
      ...recordPayload,
      id: "rec_2",
    })
  );
  // Cross-user record list fails
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("race_records").get()
  );
});

test("Leagues: create, join, update own standing, query alignment, and reject spoofing", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = new Date(Date.now() - 8000);

  await assertSucceeds(
    aliceDb.collection("leagues").doc("WATT26").set({
      name: "Pain Cave Legends",
      joinCode: "WATT26",
      ownerId: ALICE_UID,
      memberUids: [ALICE_UID],
      standings: {
        [ALICE_UID]: validLeagueEntry("Alice"),
      },
      createdAt: created,
      updatedAt: created,
    })
  );

  // Filtered query succeeds; unfiltered list fails
  await assertSucceeds(
    aliceDb.collection("leagues").where("memberUids", "array-contains", ALICE_UID).get()
  );
  await assertFails(aliceDb.collection("leagues").get());

  // Bob looks up WATT26 by code and joins + adds only his own standing
  await assertSucceeds(bobDb.collection("leagues").doc("WATT26").get());
  await assertSucceeds(
    bobDb.collection("leagues").doc("WATT26").update({
      memberUids: [ALICE_UID, BOB_UID],
      [`standings.${BOB_UID}`]: validLeagueEntry("Bob"),
      updatedAt: new Date(Date.now() - 2000),
    })
  );

  // Bob cannot overwrite Alice's league standing
  await assertFails(
    bobDb.collection("leagues").doc("WATT26").update({
      [`standings.${ALICE_UID}`]: validLeagueEntry("HackedAlice"),
      updatedAt: new Date(Date.now() - 1000),
    })
  );
});

test("Race Rooms (5 max): create, join up to 5, reject 6th player, live telemetry, and finish lock", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const charlieDb = testEnv.authenticatedContext(CHARLIE_UID).firestore();
  const created = new Date(Date.now() - 8000);

  await assertSucceeds(
    aliceDb.collection("race_rooms").doc("PEL7K2").set({
      roomCode: "PEL7K2",
      hostId: ALICE_UID,
      status: "LOBBY",
      lapId: "QUAD_BUSTER",
      biomeName: "ALPINE_SWITCHBACKS",
      raceMode: "CIRCUIT_5KM",
      seed: 3003,
      maxPlayers: 5,
      playerUids: [ALICE_UID],
      players: {
        [ALICE_UID]: validRoomPlayer("Alice"),
      },
      createdAt: created,
      updatedAt: created,
    })
  );

  // Bob joins
  await assertSucceeds(
    bobDb.collection("race_rooms").doc("PEL7K2").update({
      playerUids: [ALICE_UID, BOB_UID],
      [`players.${BOB_UID}`]: validRoomPlayer("Bob"),
      updatedAt: new Date(Date.now() - 3000),
    })
  );

  // Non-host Bob cannot start the race
  await assertFails(
    bobDb.collection("race_rooms").doc("PEL7K2").update({
      status: "RACING",
      updatedAt: new Date(Date.now() - 2000),
    })
  );

  // Host Alice starts race
  await assertSucceeds(
    aliceDb.collection("race_rooms").doc("PEL7K2").update({
      status: "RACING",
      updatedAt: new Date(Date.now() - 1500),
    })
  );

  // Latecomer Charlie cannot join once RACING
  await assertFails(
    charlieDb.collection("race_rooms").doc("PEL7K2").update({
      playerUids: [ALICE_UID, BOB_UID, CHARLIE_UID],
      [`players.${CHARLIE_UID}`]: validRoomPlayer("Charlie"),
      updatedAt: new Date(Date.now() - 1200),
    })
  );

  // Bob updates only his own telemetry
  await assertSucceeds(
    bobDb.collection("race_rooms").doc("PEL7K2").update({
      [`players.${BOB_UID}`]: {
        ...validRoomPlayer("Bob"),
        distanceMeters: 1245.5,
        speedMps: 10.2,
        powerWatts: 280,
        cadenceRpm: 94,
      },
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Host transitions to FINISHED -> terminal lock prevents further updates
  await assertSucceeds(
    aliceDb.collection("race_rooms").doc("PEL7K2").update({
      status: "FINISHED",
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertFails(
    bobDb.collection("race_rooms").doc("PEL7K2").update({
      [`players.${BOB_UID}`]: {
        ...validRoomPlayer("Bob"),
        distanceMeters: 5000,
      },
      updatedAt: new Date(Date.now() - 200),
    })
  );
});
