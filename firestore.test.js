const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_uid_01";
const BOB_UID = "bob_uid_02";
const PHONE_KEY = "6281234567890";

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

test("Unauthenticated user cannot read or write any collection", async () => {
  const unauth = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauth.collection("users").doc(ALICE_UID).get());
  await assertFails(unauth.collection("directory_entries").doc(PHONE_KEY).get());
  await assertFails(
    unauth
      .collection("directory_entries")
      .doc(PHONE_KEY)
      .collection("tags")
      .where("targetPhoneKey", "==", PHONE_KEY)
      .get()
  );
});

test("User profile isolation and strict schema validation", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = new Date(Date.now() - 2000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Alice",
      claimedPhoneKey: PHONE_KEY,
      claimedPhoneDisplay: "+62 812-3456-7890",
      autoBlockUnknown: true,
      silentModeNoNotif: true,
      dndProtectWhatsApp: true,
      realtimeTagAlerts: true,
      contactsOptInSynced: false,
      syncedContactsCount: 0,
      unknownCallMode: "AI_VOICE_ANSWER",
      aiAnswerScript: "Mohon maaf, orangnya sudah tidak ada.",
      blockUnknownWhatsApp: true,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Partial update succeeds
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      autoBlockUnknown: false,
      unknownCallMode: "SILENT_BLOCK",
      blockUnknownWhatsApp: false,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Ghost field rejected
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      isAdmin: true,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Cross-user read & write rejected
  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).update({
      displayName: "Hacked",
      updatedAt: new Date(Date.now() - 500),
    })
  );
});

test("Blocked calls, whitelist, and tag_alerts are strictly owner-scoped", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = new Date(Date.now() - 2000);

  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("blocked_calls")
      .doc("call_01")
      .set({
        userId: ALICE_UID,
        phoneKey: "62899990001",
        displayNumber: "+62 899-9900-01",
        action: "BLOCKED_SILENT",
        reason: "Nomor tidak tersimpan di kontak",
        silentNoNotif: true,
        callSource: "CELLULAR",
        createdAt: now,
        updatedAt: now,
      })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("blocked_calls").get()
  );
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("blocked_calls").get()
  );

  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("whitelist")
      .doc(PHONE_KEY)
      .set({
        userId: ALICE_UID,
        phoneKey: PHONE_KEY,
        label: "Kurir Langganan",
        createdAt: now,
        updatedAt: now,
      })
  );

  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("tag_alerts")
      .doc("alert_01")
      .set({
        userId: ALICE_UID,
        targetPhoneKey: PHONE_KEY,
        tagName: "Budi Kantor",
        category: "BUSINESS",
        readStatus: "UNREAD",
        createdAt: now,
        updatedAt: now,
      })
  );
});

test("Directory entry exact lookup, anti-scraping, claim lock, and community tags", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = new Date(Date.now() - 2000);

  // Alice creates directory entry and claims it
  await assertSucceeds(
    aliceDb.collection("directory_entries").doc(PHONE_KEY).set({
      phoneKey: PHONE_KEY,
      maskedNumber: "+62 812-••••-7890",
      topTag: "Rizky Developer",
      topCategory: "PERSONAL",
      recentTags: ["Rizky Developer"],
      tagCount: 1,
      spamReports: 0,
      safeReports: 1,
      lastContributorUid: ALICE_UID,
      claimedByUid: ALICE_UID,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Listing all directory_entries is forbidden (anti-scraping)
  await assertFails(bobDb.collection("directory_entries").get());

  // Exact get succeeds
  await assertSucceeds(bobDb.collection("directory_entries").doc(PHONE_KEY).get());

  // Bob can add a community tag and update summary without hijacking claimedByUid
  await assertSucceeds(
    bobDb.collection("directory_entries").doc(PHONE_KEY).update({
      topTag: "Mas Rizky Android",
      topCategory: "BUSINESS",
      recentTags: ["Mas Rizky Android", "Rizky Developer"],
      tagCount: 2,
      safeReports: 2,
      spamReports: 0,
      lastContributorUid: BOB_UID,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Bob CANNOT hijack claimedByUid
  await assertFails(
    bobDb.collection("directory_entries").doc(PHONE_KEY).update({
      claimedByUid: BOB_UID,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Bob adds a tag document in subcollection
  await assertSucceeds(
    bobDb
      .collection("directory_entries")
      .doc(PHONE_KEY)
      .collection("tags")
      .doc(`${BOB_UID}_tag1`)
      .set({
        targetPhoneKey: PHONE_KEY,
        tagName: "Mas Rizky Android",
        category: "BUSINESS",
        spamFlag: false,
        sourcePlatform: "IOS",
        authorUid: BOB_UID,
        createdAt: now,
        updatedAt: now,
      })
  );

  // Filtered query matching rule succeeds
  await assertSucceeds(
    aliceDb
      .collection("directory_entries")
      .doc(PHONE_KEY)
      .collection("tags")
      .where("targetPhoneKey", "==", PHONE_KEY)
      .get()
  );

  // Alice cannot delete Bob's tag
  await assertFails(
    aliceDb
      .collection("directory_entries")
      .doc(PHONE_KEY)
      .collection("tags")
      .doc(`${BOB_UID}_tag1`)
      .delete()
  );
});
