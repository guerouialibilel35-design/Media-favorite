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

function validVideoPayload(uid, overrides = {}) {
  const now = new Date(Date.now() - 2000);
  return {
    userId: uid,
    title: "Recette Ramen Maison",
    url: "https://www.youtube.com/watch?v=dQw4w9WgXcQ",
    platform: "YouTube",
    creator: "Chef Atelier",
    genre: "Cuisine",
    notes: "À tester ce week-end #bouillon",
    tags: ["japon", "ramen"],
    durationLabel: "12:40",
    watchStatus: "TO_WATCH",
    favorite: false,
    sortOrder: 0,
    createdAt: now,
    updatedAt: now,
    ...overrides,
  };
}

test("Unauthenticated user cannot read or write any collection", async () => {
  const unauth = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauth.collection("users").doc(ALICE_UID).collection("videos").get());
  await assertFails(
    unauth.collection("users").doc(ALICE_UID).collection("videos").doc("v1").set(validVideoPayload(ALICE_UID))
  );
  await assertFails(unauth.collection("users").doc(ALICE_UID).collection("collections_meta").get());
  await assertFails(unauth.collection("users").doc(ALICE_UID).collection("preferences").doc("appearance").get());
});

test("Owner can create, list, partially update, and delete saved videos", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const ref = aliceDb.collection("users").doc(ALICE_UID).collection("videos").doc("vid_1");

  await assertSucceeds(ref.set(validVideoPayload(ALICE_UID)));
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("videos").get());

  // Partial update: mutate watchStatus, favorite, updatedAt while preserving createdAt
  await assertSucceeds(
    ref.update({
      watchStatus: "WATCHED",
      favorite: true,
      sortOrder: 3,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject ghost field on update
  await assertFails(
    ref.update({
      isAdmin: true,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject immutable createdAt change
  await assertFails(
    ref.update({
      createdAt: new Date(Date.now() - 100),
      updatedAt: new Date(Date.now() - 100),
    })
  );

  // Reject invalid watchStatus enum
  await assertFails(
    ref.update({
      watchStatus: "DELETED",
      updatedAt: new Date(Date.now() - 100),
    })
  );

  await assertSucceeds(ref.delete());
});

test("Video creation rejects @DocumentId id field, invalid URLs, future timestamps, and oversized arrays", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const col = aliceDb.collection("users").doc(ALICE_UID).collection("videos");

  // Extra id field
  await assertFails(col.doc("bad_id_field").set(validVideoPayload(ALICE_UID, { id: "bad_id_field" })));

  // Non-http(s) URL
  await assertFails(col.doc("bad_url").set(validVideoPayload(ALICE_UID, { url: "javascript:alert(1)" })));

  // Future timestamp
  await assertFails(
    col.doc("future_ts").set(validVideoPayload(ALICE_UID, { createdAt: new Date(Date.now() + 60000) }))
  );

  // Too many tags (> 15)
  const manyTags = Array.from({ length: 16 }, (_, i) => `tag${i}`);
  await assertFails(col.doc("too_many_tags").set(validVideoPayload(ALICE_UID, { tags: manyTags })));
});

test("Cross-user isolation blocks Bob from reading or modifying Alice's videos", async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("users").doc(ALICE_UID).collection("videos").doc("alice_v1").set(validVideoPayload(ALICE_UID));
  });

  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("videos").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("videos").doc("alice_v1").get());
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("videos").doc("alice_v1").update({
      title: "Hijacked",
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("videos").doc("alice_v1").delete()
  );
});

test("Owner can manage collections_meta (TAG, GENRE, PLATFORM) and blocks invalid edits", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const now = new Date(Date.now() - 2000);
  const tagRef = aliceDb.collection("users").doc(ALICE_UID).collection("collections_meta").doc("tag_1");

  await assertSucceeds(
    tagRef.set({
      userId: ALICE_UID,
      kind: "TAG",
      name: "inspiration",
      colorHex: "#FF4D6D",
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    tagRef.update({
      name: "design",
      colorHex: "#8B5CF6",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject mutating immutable kind
  await assertFails(
    tagRef.update({
      kind: "GENRE",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject bad hex color
  await assertFails(
    tagRef.update({
      colorHex: "red",
      updatedAt: new Date(Date.now() - 500),
    })
  );
});

test("Owner can save and update appearance preferences exclusively on doc 'appearance'", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const now = new Date(Date.now() - 2000);
  const prefRef = aliceDb.collection("users").doc(ALICE_UID).collection("preferences").doc("appearance");

  await assertSucceeds(
    prefRef.set({
      userId: ALICE_UID,
      themeMode: "DARK",
      colorPalette: "CORAIL",
      viewMode: "CARDS",
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    prefRef.update({
      themeMode: "LIGHT",
      colorPalette: "OCEAN",
      viewMode: "GRID",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject wrong docId
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("preferences").doc("other").set({
      userId: ALICE_UID,
      themeMode: "LIGHT",
      colorPalette: "OCEAN",
      viewMode: "GRID",
      createdAt: now,
      updatedAt: now,
    })
  );
});
