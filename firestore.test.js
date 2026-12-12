const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");
const crypto = require("node:crypto");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_uid_123";
const BOB_UID = "bob_uid_456";
const CHARLIE_UID = "charlie_uid_789";

const [emulatorHost, emulatorPortStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function sha256(str) {
  return crypto.createHash("sha256").update(str.trim().toLowerCase()).digest("hex");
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

test("Unauthenticated user cannot read or write directory, users, or conversations", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(unauthDb.collection("directory").limit(10).get());
  await assertFails(unauthDb.collection("conversations").where("memberUids", "array-contains", ALICE_UID).get());
});

test("Private /users/{uid} enforces strict owner isolation", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = new Date(Date.now() - 1000);
  const hash = sha256("alice@example.com");

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      uid: ALICE_UID,
      emailHash: hash,
      userNumber: "482910",
      nickname: "Alice",
      publicKeyBase64: "MFkwEwYHKoZIzj0CAQYIKoZIzj0DAQcDQgAE1234567890abcdef1234567890abcdef",
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).update({
      nickname: "Hijacked",
      updatedAt: new Date(Date.now() - 500),
    })
  );
});

test("Directory supports borders, banners, emailVerified, email hash, and 6-digit number lookup without listing", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = new Date(Date.now() - 1000);
  const aliceEmailHash = sha256("eyediamond89@gmail.com");

  await assertSucceeds(
    aliceDb.collection("directory").doc(ALICE_UID).set({
      uid: ALICE_UID,
      userNumber: "482910",
      nickname: "Alice",
      nicknameLower: "alice",
      avatarEmoji: "",
      avatarColorIndex: 0,
      avatarBorderId: "diamond_prism",
      bannerThumbnailBase64: "AQIDBA==",
      emailVerified: true,
      publicKeyBase64: "MFkwEwYHKoZIzj0CAQYIKoZIzj0DAQcDQgAE1234567890abcdef1234567890abcdef",
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    aliceDb.collection("email_lookup").doc(aliceEmailHash).set({
      uid: ALICE_UID,
      userNumber: "482910",
      nickname: "Alice",
      avatarEmoji: "",
      avatarColorIndex: 0,
      avatarBorderId: "diamond_prism",
      emailVerified: true,
      publicKeyBase64: "MFkwEwYHKoZIzj0CAQYIKoZIzj0DAQcDQgAE1234567890abcdef1234567890abcdef",
      updatedAt: now,
    })
  );

  await assertSucceeds(
    aliceDb.collection("number_lookup").doc("482910").set({
      uid: ALICE_UID,
      userNumber: "482910",
      nickname: "Alice",
      avatarEmoji: "",
      avatarColorIndex: 0,
      avatarBorderId: "diamond_prism",
      bannerThumbnailBase64: "AQIDBA==",
      emailVerified: true,
      publicKeyBase64: "MFkwEwYHKoZIzj0CAQYIKoZIzj0DAQcDQgAE1234567890abcdef1234567890abcdef",
      updatedAt: now,
    })
  );

  // Invalid border ID is rejected
  await assertFails(
    bobDb.collection("directory").doc(BOB_UID).set({
      uid: BOB_UID,
      userNumber: "987654",
      nickname: "Bob",
      nicknameLower: "bob",
      avatarColorIndex: 1,
      avatarBorderId: "hacked_border",
      publicKeyBase64: "MFkwEwYHKoZIzj0CAQYIKoZIzj0DAQcDQgAEfedcba0987654321fedcba0987654321",
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    bobDb.collection("directory")
      .where("nicknameLower", ">=", "ali")
      .where("nicknameLower", "<=", "ali\uf8ff")
      .limit(20)
      .get()
  );

  await assertFails(bobDb.collection("directory").get());
  await assertSucceeds(bobDb.collection("email_lookup").doc(aliceEmailHash).get());
  await assertFails(bobDb.collection("email_lookup").get());
  await assertSucceeds(bobDb.collection("number_lookup").doc("482910").get());
  await assertFails(bobDb.collection("number_lookup").get());
});

test("Conversations, VOICE/STICKER messages, and member-only readByUids updates enforce isolation", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const charlieDb = testEnv.authenticatedContext(CHARLIE_UID).firestore();
  const now = new Date(Date.now() - 1000);

  const convId = "inet_alice_bob";
  await assertSucceeds(
    aliceDb.collection("conversations").doc(convId).set({
      type: "DIRECT",
      title: "Encrypted Chat",
      creatorUid: ALICE_UID,
      memberUids: [ALICE_UID, BOB_UID],
      memberNicknames: { [ALICE_UID]: "Alice", [BOB_UID]: "Bob" },
      memberEmojis: { [ALICE_UID]: "", [BOB_UID]: "" },
      memberColors: { [ALICE_UID]: 0, [BOB_UID]: 1 },
      memberBorders: { [ALICE_UID]: "diamond_prism", [BOB_UID]: "classic" },
      memberPublicKeys: {
        [ALICE_UID]: "MFkwEwYHKoZIzj0CAQYIKoZIzj0DAQcDQgAE1234567890abcdef1234567890abcdef",
        [BOB_UID]: "MFkwEwYHKoZIzj0CAQYIKoZIzj0DAQcDQgAEfedcba0987654321fedcba0987654321",
      },
      wrappedRoomKeys: {},
      ephemeralTtlSeconds: 0,
      lastMessagePreview: "Encrypted chat started",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Alice sends encrypted VOICE message
  await assertSucceeds(
    aliceDb.collection("conversations").doc(convId).collection("messages").doc("msg_voice_1").set({
      memberUids: [ALICE_UID, BOB_UID],
      senderUid: ALICE_UID,
      senderName: "Alice",
      senderAvatarEmoji: "",
      senderAvatarColorIndex: 0,
      senderBorderId: "diamond_prism",
      type: "VOICE",
      ciphertextBase64: "ZW5jcnlwdGVkX3ZvaWNl",
      ivBase64: "MTIzNDU2Nzg5MDEy",
      mediaCiphertextBase64: "QVVESU9fQllURVM=",
      mediaIvBase64: "MTIzNDU2Nzg5MDEy",
      readByUids: [ALICE_UID],
      ttlSeconds: 0,
      createdAt: now,
    })
  );

  // Bob sends encrypted STICKER message
  await assertSucceeds(
    bobDb.collection("conversations").doc(convId).collection("messages").doc("msg_sticker_1").set({
      memberUids: [ALICE_UID, BOB_UID],
      senderUid: BOB_UID,
      senderName: "Bob",
      senderAvatarColorIndex: 1,
      senderBorderId: "cyber_gold",
      type: "STICKER",
      ciphertextBase64: "ZW5jcnlwdGVkX3N0aWNrZXI=",
      ivBase64: "MTIzNDU2Nzg5MDEy",
      readByUids: [BOB_UID],
      ttlSeconds: 0,
      createdAt: now,
    })
  );

  // Bob marks Alice's message as read by appending BOB_UID
  await assertSucceeds(
    bobDb.collection("conversations").doc(convId).collection("messages").doc("msg_voice_1").update({
      readByUids: [ALICE_UID, BOB_UID],
    })
  );

  // Bob CANNOT remove Alice from readByUids or tamper ciphertext
  await assertFails(
    bobDb.collection("conversations").doc(convId).collection("messages").doc("msg_voice_1").update({
      readByUids: [BOB_UID],
    })
  );
  await assertFails(
    bobDb.collection("conversations").doc(convId).collection("messages").doc("msg_voice_1").update({
      ciphertextBase64: "dGFtcGVyZWQ=",
      readByUids: [ALICE_UID, BOB_UID],
    })
  );

  // Charlie cannot read or mark read
  await assertFails(
    charlieDb.collection("conversations").doc(convId).collection("messages").doc("msg_voice_1").update({
      readByUids: [ALICE_UID, BOB_UID, CHARLIE_UID],
    })
  );
  await assertFails(
    charlieDb.collection("conversations").doc(convId).collection("messages")
      .where("memberUids", "array-contains", ALICE_UID).get()
  );
});

test("Group room invite lookup lets a new member join without reading all invites", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const charlieDb = testEnv.authenticatedContext(CHARLIE_UID).firestore();
  const now = new Date(Date.now() - 1000);
  const convId = "inet_room_AB12CD";

  await assertSucceeds(
    aliceDb.collection("conversations").doc(convId).set({
      type: "GROUP_ROOM",
      title: "Trail Team",
      roomCode: "AB12CD",
      creatorUid: ALICE_UID,
      memberUids: [ALICE_UID],
      memberNicknames: { [ALICE_UID]: "Alice" },
      memberEmojis: { [ALICE_UID]: "" },
      memberColors: { [ALICE_UID]: 0 },
      memberBorders: { [ALICE_UID]: "diamond_prism" },
      memberPublicKeys: { [ALICE_UID]: "MFkwEwYHKoZIzj0CAQYIKoZIzj0DAQcDQgAE1234567890abcdef1234567890abcdef" },
      wrappedRoomKeys: { [ALICE_UID]: "d3JhcHBlZF9rZXk=" },
      ephemeralTtlSeconds: 0,
      lastMessagePreview: "Room created",
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    aliceDb.collection("room_invites").doc("AB12CD").set({
      roomCode: "AB12CD",
      conversationId: convId,
      title: "Trail Team",
      creatorUid: ALICE_UID,
      createdAt: now,
    })
  );

  await assertSucceeds(charlieDb.collection("room_invites").doc("AB12CD").get());
  await assertFails(charlieDb.collection("room_invites").get());

  await assertSucceeds(
    charlieDb.collection("conversations").doc(convId).update({
      memberUids: [ALICE_UID, CHARLIE_UID],
      memberNicknames: { [ALICE_UID]: "Alice", [CHARLIE_UID]: "Charlie" },
      memberEmojis: { [ALICE_UID]: "", [CHARLIE_UID]: "" },
      memberColors: { [ALICE_UID]: 0, [CHARLIE_UID]: 2 },
      memberBorders: { [ALICE_UID]: "diamond_prism", [CHARLIE_UID]: "classic" },
      memberPublicKeys: {
        [ALICE_UID]: "MFkwEwYHKoZIzj0CAQYIKoZIzj0DAQcDQgAE1234567890abcdef1234567890abcdef",
        [CHARLIE_UID]: "MFkwEwYHKoZIzj0CAQYIKoZIzj0DAQcDQgAEabcdef1234567890abcdef1234567890",
      },
      updatedAt: new Date(Date.now() - 500),
    })
  );
});
