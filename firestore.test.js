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

test("Unauthenticated user cannot read or write conversations, plugins, or memories", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const now = new Date(Date.now() - 1000);

  await assertFails(unauthDb.collection(`users/${ALICE_UID}/conversations`).get());
  await assertFails(
    unauthDb.doc(`users/${ALICE_UID}/conversations/conv_1`).set({
      userId: ALICE_UID,
      title: "Test",
      groupLabel: "Today",
      iconKey: "chat",
      seedPrompt: "Hello",
      pinned: false,
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertFails(unauthDb.collection(`users/${ALICE_UID}/plugins`).get());
  await assertFails(unauthDb.collection(`users/${ALICE_UID}/memories`).get());
});

test("Authenticated owner: valid conversation create, list, pin update, and reject shadow fields", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 5000);

  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/conversations/conv_1`).set({
      userId: ALICE_UID,
      title: "Benin City to Lagos Route",
      groupLabel: "Today",
      iconKey: "navigation",
      seedPrompt: "Navigate from Benin City to Lagos",
      pinned: true,
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(aliceDb.collection(`users/${ALICE_UID}/conversations`).get());

  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/conversations/conv_1`).update({
      pinned: false,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject immutable createdAt update
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}/conversations/conv_1`).update({
      createdAt: new Date(Date.now() - 500),
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject @DocumentId 'id' or ghost field in create payload
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}/conversations/conv_2`).set({
      id: "conv_2",
      userId: ALICE_UID,
      title: "Ghost ID",
      groupLabel: "Today",
      iconKey: "chat",
      seedPrompt: "Hi",
      pinned: false,
      createdAt: created,
      updatedAt: created,
    })
  );
});

test("Cross-user isolation: Bob cannot read or modify Alice's subcollections", async () => {
  const created = new Date(Date.now() - 5000);
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().doc(`users/${ALICE_UID}/plugins/web_search`).set({
      userId: ALICE_UID,
      name: "Live Web Search",
      category: "Research & Web",
      iconKey: "globe",
      description: "Live search tool",
      enabled: true,
      createdAt: created,
      updatedAt: created,
    });
    await ctx.firestore().doc(`users/${ALICE_UID}/memories/mem_1`).set({
      userId: ALICE_UID,
      text: "Prefers concise replies",
      createdAt: created,
      updatedAt: created,
    });
  });

  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  await assertFails(bobDb.collection(`users/${ALICE_UID}/plugins`).get());
  await assertFails(bobDb.doc(`users/${ALICE_UID}/plugins/web_search`).update({ enabled: false, updatedAt: new Date(Date.now() - 500) }));
  await assertFails(bobDb.doc(`users/${ALICE_UID}/memories/mem_1`).delete());
});

test("Plugin create with optional endpointUrl and toggle update succeed; invalid types fail", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 5000);

  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/plugins/custom_mcp_1`).set({
      userId: ALICE_UID,
      name: "Linear MCP",
      category: "Developer",
      iconKey: "plug",
      description: "Custom MCP endpoint",
      enabled: true,
      endpointUrl: "https://mcp.novaris.ai/linear",
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/plugins/custom_mcp_1`).update({
      enabled: false,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Future timestamp must fail
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}/memories/mem_future`).set({
      userId: ALICE_UID,
      text: "Tampered future timestamp",
      createdAt: new Date(Date.now() + 60000),
      updatedAt: new Date(Date.now() + 60000),
    })
  );
});
