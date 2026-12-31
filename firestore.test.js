const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_fajar_1";
const BOB_UID = "bob_fajar_2";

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

test("Unauthenticated users cannot read or write any Fajar collections", async () => {
  const db = testEnv.unauthenticatedContext().firestore();
  const past = new Date(Date.now() - 2000);
  await assertFails(db.collection(`users/${ALICE_UID}/alarms`).get());
  await assertFails(
    db.collection(`users/${ALICE_UID}/alarms`).doc("alarm_1").set({
      userId: ALICE_UID,
      label: "Bangun",
      hour: 6,
      minute: 0,
      enabled: true,
      repeatDays: [1, 2, 3, 4, 5],
      speakGreeting: true,
      greetingText: "Selamat pagi!",
      toneKey: "fajar_lembut",
      createdAt: past,
      updatedAt: past,
    })
  );
  await assertFails(db.collection(`users/${ALICE_UID}/sleepSessions`).get());
  await assertFails(db.collection(`users/${ALICE_UID}/savedMusic`).get());
  await assertFails(db.collection(`users/${ALICE_UID}/preferences`).doc("settings").get());
});

test("Owner can create, update, list, and delete alarms; shadow/invalid writes fail", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = new Date(Date.now() - 10000);

  await assertSucceeds(aliceDb.collection(`users/${ALICE_UID}/alarms`).get());

  await assertSucceeds(
    aliceDb.collection(`users/${ALICE_UID}/alarms`).doc("alarm_1").set({
      userId: ALICE_UID,
      label: "Bangun Subuh",
      hour: 5,
      minute: 0,
      enabled: true,
      repeatDays: [1, 2, 3, 4, 5],
      speakGreeting: true,
      greetingText: "Selamat pagi, semoga harimu penuh berkah.",
      toneKey: "fajar_lembut",
      voiceStyle: "absurd",
      createdAt: created,
      updatedAt: created,
    })
  );

  // Partial update toggling enabled and voiceStyle
  await assertSucceeds(
    aliceDb.collection(`users/${ALICE_UID}/alarms`).doc("alarm_1").update({
      enabled: false,
      voiceStyle: "tegas",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject invalid voiceStyle enum
  await assertFails(
    aliceDb.collection(`users/${ALICE_UID}/alarms`).doc("alarm_bad_voice").set({
      userId: ALICE_UID,
      label: "Bad Voice",
      hour: 6,
      minute: 0,
      enabled: true,
      repeatDays: [],
      speakGreeting: true,
      greetingText: "Tes",
      toneKey: "fajar_lembut",
      voiceStyle: "ngamuk",
      createdAt: created,
      updatedAt: created,
    })
  );

  // Reject ghost field / @DocumentId id on create
  await assertFails(
    aliceDb.collection(`users/${ALICE_UID}/alarms`).doc("alarm_2").set({
      id: "alarm_2",
      userId: ALICE_UID,
      label: "Invalid",
      hour: 6,
      minute: 0,
      enabled: true,
      repeatDays: [],
      speakGreeting: false,
      greetingText: "",
      toneKey: "fajar_lembut",
      createdAt: created,
      updatedAt: created,
    })
  );

  // Reject future timestamp
  await assertFails(
    aliceDb.collection(`users/${ALICE_UID}/alarms`).doc("alarm_future").set({
      userId: ALICE_UID,
      label: "Future",
      hour: 7,
      minute: 0,
      enabled: true,
      repeatDays: [],
      speakGreeting: false,
      greetingText: "",
      toneKey: "embun_pagi",
      createdAt: new Date(Date.now() + 60000),
      updatedAt: new Date(Date.now() + 60000),
    })
  );

  // Reject immutable createdAt mutation
  await assertFails(
    aliceDb.collection(`users/${ALICE_UID}/alarms`).doc("alarm_1").update({
      createdAt: new Date(Date.now() - 500),
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject invalid toneKey & out-of-range hour
  await assertFails(
    aliceDb.collection(`users/${ALICE_UID}/alarms`).doc("alarm_bad_hour").set({
      userId: ALICE_UID,
      label: "Bad Hour",
      hour: 25,
      minute: 0,
      enabled: true,
      repeatDays: [],
      speakGreeting: false,
      greetingText: "",
      toneKey: "fajar_lembut",
      createdAt: created,
      updatedAt: created,
    })
  );

  // Cross-user denied
  await assertFails(bobDb.collection(`users/${ALICE_UID}/alarms`).doc("alarm_1").get());
  await assertFails(bobDb.collection(`users/${ALICE_UID}/alarms`).get());
  await assertFails(
    bobDb.collection(`users/${ALICE_UID}/alarms`).doc("alarm_1").update({
      enabled: true,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  await assertSucceeds(aliceDb.collection(`users/${ALICE_UID}/alarms`).doc("alarm_1").delete());
});

test("Owner can log and delete sleep sessions; invalid bounds and cross-user denied", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = new Date(Date.now() - 5000);
  const nowMs = Date.now();
  const bedMs = nowMs - 7 * 60 * 60 * 1000;

  await assertSucceeds(
    aliceDb.collection(`users/${ALICE_UID}/sleepSessions`).doc("sleep_1").set({
      userId: ALICE_UID,
      bedtimeMillis: bedMs,
      wakeTimeMillis: nowMs,
      durationMinutes: 420,
      quality: 4,
      mood: "segar",
      note: "Tidur nyenyak tanpa terbangun.",
      createdAt: created,
      updatedAt: created,
    })
  );

  // Optional note omitted
  await assertSucceeds(
    aliceDb.collection(`users/${ALICE_UID}/sleepSessions`).doc("sleep_2").set({
      userId: ALICE_UID,
      bedtimeMillis: bedMs,
      wakeTimeMillis: nowMs,
      durationMinutes: 420,
      quality: 5,
      mood: "tenang",
      createdAt: created,
      updatedAt: created,
    })
  );

  // Invalid mood rejected
  await assertFails(
    aliceDb.collection(`users/${ALICE_UID}/sleepSessions`).doc("sleep_bad").set({
      userId: ALICE_UID,
      bedtimeMillis: bedMs,
      wakeTimeMillis: nowMs,
      durationMinutes: 420,
      quality: 4,
      mood: "MARAH",
      createdAt: created,
      updatedAt: created,
    })
  );

  // Cross-user rejected
  await assertFails(bobDb.collection(`users/${ALICE_UID}/sleepSessions`).doc("sleep_1").get());
  await assertSucceeds(
    aliceDb.collection(`users/${ALICE_UID}/sleepSessions`).orderBy("wakeTimeMillis", "desc").get()
  );
  await assertSucceeds(aliceDb.collection(`users/${ALICE_UID}/sleepSessions`).doc("sleep_1").delete());
});

test("Owner can save/delete favorite music and manage preferences/settings", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = new Date(Date.now() - 5000);

  await assertSucceeds(
    aliceDb.collection(`users/${ALICE_UID}/savedMusic`).doc("track_1").set({
      userId: ALICE_UID,
      title: "Pagi yang Tenang",
      artist: "Nadia Santoso",
      genre: "Akustik",
      mood: "Bangun Pagi",
      bpm: 82,
      reason: "Tempo lembut membantu transisi bangun lebih segar.",
      searchQuery: "Pagi yang Tenang Nadia Santoso",
      createdAt: created,
      updatedAt: created,
    })
  );
  await assertFails(bobDb.collection(`users/${ALICE_UID}/savedMusic`).doc("track_1").get());

  // Preferences doc id must be 'settings'
  await assertSucceeds(
    aliceDb.collection(`users/${ALICE_UID}/preferences`).doc("settings").set({
      userId: ALICE_UID,
      speechRate: 0.95,
      speechPitch: 1.0,
      targetSleepMinutes: 480,
      displayName: "Alice",
      activeSleepStartMillis: 0,
      createdAt: created,
      updatedAt: created,
    })
  );
  await assertSucceeds(
    aliceDb.collection(`users/${ALICE_UID}/preferences`).doc("settings").update({
      activeSleepStartMillis: Date.now() - 60000,
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertFails(
    aliceDb.collection(`users/${ALICE_UID}/preferences`).doc("other").set({
      userId: ALICE_UID,
      speechRate: 1.0,
      speechPitch: 1.0,
      targetSleepMinutes: 480,
      displayName: "Alice",
      activeSleepStartMillis: 0,
      createdAt: created,
      updatedAt: created,
    })
  );
  await assertFails(bobDb.collection(`users/${ALICE_UID}/preferences`).doc("settings").get());
});
