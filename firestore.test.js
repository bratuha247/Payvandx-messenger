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

test("Unauthenticated users are denied across all collections", async () => {
  const unauth = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauth.collection("users").limit(10).get());
  await assertFails(unauth.collection("conversations").get());
  await assertFails(unauth.collection("messages").get());
  await assertFails(unauth.collection("groups").get());
  await assertFails(unauth.collection("stories").get());
  await assertFails(unauth.collection("calls").get());
  await assertFails(unauth.collection("contacts").get());
  await assertFails(unauth.collection("blocked_users").get());
});

test("Users & PII isolation: owner writes profile and private info, other users cannot read private PII", async () => {
  const alice = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bob = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = new Date(Date.now() - 1000);

  await assertSucceeds(
    alice.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      fullName: "Farhod Rustamov",
      username: "farhod_tj",
      usernameLower: "farhod_tj",
      phoneHash: "abc123hash",
      phoneLast4: "4567",
      phoneVerified: true,
      online: true,
      lastSeen: now,
      privacyLastSeen: "everyone",
      privacyStories: "everyone",
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    alice.collection("users").doc(ALICE_UID).collection("private").doc("info").set({
      userId: ALICE_UID,
      phoneNumber: "+992900124567",
      email: "farhod@example.com",
      updatedAt: now,
    })
  );

  // Bob can discover Alice by usernameLower with limit <= 20
  await assertSucceeds(
    bob.collection("users")
      .where("phoneVerified", "==", true)
      .where("usernameLower", "==", "farhod_tj")
      .limit(10)
      .get()
  );

  // Bob CANNOT scrape unlimited users
  await assertFails(bob.collection("users").where("phoneVerified", "==", true).get());

  // Bob CANNOT read Alice's private PII
  await assertFails(
    bob.collection("users").doc(ALICE_UID).collection("private").doc("info").get()
  );

  // Shadow field injection fails
  await assertFails(
    alice.collection("users").doc(ALICE_UID).update({
      isAdmin: true,
      updatedAt: new Date(Date.now() - 500),
    })
  );
});

test("Conversations & Messages: participants only, read receipts & delete for all enforced", async () => {
  const alice = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bob = testEnv.authenticatedContext(BOB_UID).firestore();
  const charlie = testEnv.authenticatedContext(CHARLIE_UID).firestore();
  const now = new Date(Date.now() - 2000);

  await assertSucceeds(
    alice.collection("conversations").doc("conv_1").set({
      type: "private",
      participantIds: [ALICE_UID, BOB_UID],
      lastMessageText: "Салом!",
      lastMessageType: "text",
      lastMessageSenderId: ALICE_UID,
      lastMessageAt: now,
      typingUsers: [],
      createdBy: ALICE_UID,
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    alice.collection("messages").doc("msg_1").set({
      conversationId: "conv_1",
      senderId: ALICE_UID,
      participantIds: [ALICE_UID, BOB_UID],
      type: "text",
      text: "Салом дӯст!",
      readBy: [ALICE_UID],
      deletedFor: [],
      deletedForAll: false,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Charlie (non-participant) cannot read conversation or messages
  await assertFails(charlie.collection("conversations").doc("conv_1").get());
  await assertFails(
    charlie.collection("messages").where("participantIds", "array-contains", ALICE_UID).get()
  );

  // Bob can query his conversations & mark message read
  await assertSucceeds(
    bob.collection("conversations").where("participantIds", "array-contains", BOB_UID).get()
  );
  await assertSucceeds(
    bob.collection("messages").doc("msg_1").update({
      readBy: [ALICE_UID, BOB_UID],
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Bob cannot delete Alice's message for all
  await assertFails(
    bob.collection("messages").doc("msg_1").update({
      deletedForAll: true,
      text: "",
      updatedAt: new Date(Date.now() - 500),
    })
  );
});

test("Calls & WebRTC ICE Candidates: caller/callee signaling & terminal state lock", async () => {
  const alice = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bob = testEnv.authenticatedContext(BOB_UID).firestore();
  const charlie = testEnv.authenticatedContext(CHARLIE_UID).firestore();
  const now = new Date(Date.now() - 2000);

  await assertSucceeds(
    alice.collection("calls").doc("call_1").set({
      callerId: ALICE_UID,
      calleeId: BOB_UID,
      callerName: "Alice",
      calleeName: "Bob",
      participantIds: [ALICE_UID, BOB_UID],
      callType: "video",
      status: "ringing",
      offerSdp: "v=0...",
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    alice.collection("calls").doc("call_1").collection("candidates").doc("cand_1").set({
      senderId: ALICE_UID,
      participantIds: [ALICE_UID, BOB_UID],
      sdpMid: "0",
      sdpMLineIndex: 0,
      candidate: "candidate:123",
      createdAt: now,
    })
  );

  // Charlie cannot eavesdrop on call or candidates
  await assertFails(charlie.collection("calls").doc("call_1").get());
  await assertFails(
    charlie.collection("calls").doc("call_1").collection("candidates").doc("cand_1").get()
  );

  // Bob accepts and then ends call
  await assertSucceeds(
    bob.collection("calls").doc("call_1").update({
      answerSdp: "v=0ans...",
      status: "accepted",
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertSucceeds(
    bob.collection("calls").doc("call_1").update({
      status: "ended",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Terminal state lock: cannot reopen an ended call
  await assertFails(
    alice.collection("calls").doc("call_1").update({
      status: "accepted",
      updatedAt: new Date(Date.now() - 100),
    })
  );
});

test("Groups, Stories, Contacts, Blocked Users, Notifications enforce ownership & membership", async () => {
  const alice = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bob = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = new Date(Date.now() - 2000);
  const expires = new Date(Date.now() + 86400000);

  await assertSucceeds(
    alice.collection("groups").doc("grp_1").set({
      name: "Тоҷикистон",
      createdBy: ALICE_UID,
      adminIds: [ALICE_UID],
      memberIds: [ALICE_UID, BOB_UID],
      conversationId: "conv_grp_1",
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    alice.collection("stories").doc("story_1").set({
      ownerId: ALICE_UID,
      ownerName: "Alice",
      mediaUrl: "https://example.com/photo.jpg",
      mediaType: "image",
      privacy: "everyone",
      viewerIds: [ALICE_UID, BOB_UID],
      reactions: {},
      expiresAt: expires,
      createdAt: now,
    })
  );

  // Bob can react to Alice's story
  await assertSucceeds(
    bob.collection("stories").doc("story_1").update({
      reactions: { [BOB_UID]: "🔥" },
    })
  );

  // Bob cannot delete Alice's story
  await assertFails(bob.collection("stories").doc("story_1").delete());

  // Contacts & Blocked Users are strictly owner-scoped
  await assertSucceeds(
    alice.collection("contacts").doc("c_1").set({
      ownerId: ALICE_UID,
      contactUserId: BOB_UID,
      alias: "Боб",
      createdAt: now,
    })
  );
  await assertFails(bob.collection("contacts").doc("c_1").get());

  await assertSucceeds(
    alice.collection("blocked_users").doc("b_1").set({
      ownerId: ALICE_UID,
      blockedUserId: CHARLIE_UID,
      createdAt: now,
    })
  );
  await assertFails(bob.collection("blocked_users").doc("b_1").get());

  await assertSucceeds(
    alice.collection("notifications").doc("n_1").set({
      recipientId: BOB_UID,
      senderId: ALICE_UID,
      type: "message",
      title: "Alice",
      body: "Салом!",
      targetId: "conv_1",
      read: false,
      createdAt: now,
    })
  );
  await assertSucceeds(
    bob.collection("notifications").doc("n_1").update({ read: true })
  );
  await assertFails(alice.collection("notifications").doc("n_1").get());
});
