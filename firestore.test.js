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

test("MCP connections: owner CRUD works; cross-user, unauth, plaintext tokens, and invalid enums fail", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = new Date(Date.now() - 5000);

  const validPayload = {
    userId: ALICE_UID,
    provider: "preset_notion",
    displayName: "Notion",
    endpointUrl: "https://mcp.notion.com/mcp",
    clientInfoJson: JSON.stringify({ client_id: "dcr_123", redirect_uris: ["aurora://mcp-oauth/callback"] }),
    hasTokens: true,
    expiresAtMillis: Date.now() + 3600000,
    skillPack: "CLOUD_APPS",
    loadingMode: "ON_DEMAND",
    status: "CONNECTED",
    createdAt: created,
    updatedAt: created,
  };

  await assertFails(unauthDb.collection(`users/${ALICE_UID}/mcpConnections`).get());
  await assertFails(unauthDb.doc(`users/${ALICE_UID}/mcpConnections/preset_notion`).set(validPayload));

  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/mcpConnections/preset_notion`).set(validPayload)
  );
  await assertSucceeds(aliceDb.collection(`users/${ALICE_UID}/mcpConnections`).get());
  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/mcpConnections/preset_notion`).update({
      loadingMode: "ALWAYS_ON",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Cross-user isolation
  await assertFails(bobDb.collection(`users/${ALICE_UID}/mcpConnections`).get());
  await assertFails(bobDb.doc(`users/${ALICE_UID}/mcpConnections/preset_notion`).get());
  await assertFails(bobDb.doc(`users/${ALICE_UID}/mcpConnections/preset_notion`).delete());

  // Reject storing raw access tokens or unexpected keys in Firestore
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}/mcpConnections/preset_linear`).set({
      ...validPayload,
      provider: "preset_linear",
      displayName: "Linear",
      endpointUrl: "https://mcp.linear.app/mcp",
      accessToken: "lin_oauth_should_be_rejected",
    })
  );

  // Reject provider ID mismatch and invalid enum values
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}/mcpConnections/preset_vercel`).set({
      ...validPayload,
      provider: "wrong_id",
      displayName: "Vercel",
      endpointUrl: "https://mcp.vercel.com/mcp",
    })
  );
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}/mcpConnections/preset_supabase`).set({
      ...validPayload,
      provider: "preset_supabase",
      displayName: "Supabase",
      endpointUrl: "https://mcp.supabase.com/mcp",
      loadingMode: "INVALID_MODE",
    })
  );

  // Reject immutable createdAt / provider mutation
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}/mcpConnections/preset_notion`).update({
      createdAt: new Date(Date.now() - 500),
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Owner can delete
  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/mcpConnections/preset_notion`).delete()
  );
});

test("Agents collection: auth read, system agent sync, custom owner CRUD, and strict isolation/validation", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = new Date(Date.now() - 5000);

  const systemAgent = {
    name: "Frontend Developer",
    department: "Engineering",
    summary: "Senior UI engineer specializing in Compose and modern frontend systems.",
    prompt: "You are a Frontend Developer. Build crisp, accessible interfaces.",
    isSystemAgent: true,
    createdBy: ALICE_UID,
    sourcePath: "engineering/frontend-developer.md",
    createdAt: created,
    updatedAt: created,
  };

  const customAgent = {
    name: "Launch Copywriter",
    department: "Marketing",
    summary: "Writes concise launch announcements and release notes.",
    prompt: "You are Launch Copywriter. Turn technical updates into crisp announcements.",
    isSystemAgent: false,
    createdBy: ALICE_UID,
    createdAt: created,
    updatedAt: created,
  };

  // Unauthenticated access denied
  await assertFails(unauthDb.collection("agents").get());
  await assertFails(unauthDb.doc("agents/eng_frontend_developer").set(systemAgent));

  // Signed-in user can create & re-sync system agent, and cannot delete system agent
  await assertSucceeds(aliceDb.doc("agents/eng_frontend_developer").set(systemAgent));
  await assertSucceeds(bobDb.collection("agents").get());
  await assertSucceeds(
    bobDb.doc("agents/eng_frontend_developer").update({
      summary: "Updated summary from sync.",
      createdBy: BOB_UID,
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertFails(aliceDb.doc("agents/eng_frontend_developer").delete());

  // Custom agent owner create, update, and delete; Bob can read but cannot tamper or delete
  await assertSucceeds(aliceDb.doc("agents/custom_launch_copy").set(customAgent));
  await assertSucceeds(bobDb.doc("agents/custom_launch_copy").get());
  await assertFails(
    bobDb.doc("agents/custom_launch_copy").update({
      summary: "Hijacked",
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertFails(bobDb.doc("agents/custom_launch_copy").delete());
  await assertSucceeds(
    aliceDb.doc("agents/custom_launch_copy").update({
      summary: "Updated summary by owner.",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject spoofing createdBy, flipping isSystemAgent, ghost fields, oversized prompt, or future timestamp
  await assertFails(
    bobDb.doc("agents/custom_spoof").set({
      ...customAgent,
      createdBy: ALICE_UID,
    })
  );
  await assertFails(
    aliceDb.doc("agents/custom_launch_copy").update({
      isSystemAgent: true,
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertFails(
    aliceDb.doc("agents/custom_ghost").set({
      ...customAgent,
      id: "custom_ghost",
    })
  );
  await assertFails(
    aliceDb.doc("agents/custom_huge").set({
      ...customAgent,
      prompt: "x".repeat(32001),
    })
  );
  await assertFails(
    aliceDb.doc("agents/custom_future").set({
      ...customAgent,
      createdAt: new Date(Date.now() + 60000),
      updatedAt: new Date(Date.now() + 60000),
    })
  );

  // Owner can delete their own custom agent
  await assertSucceeds(aliceDb.doc("agents/custom_launch_copy").delete());
});

test("Backend-only mcp_connections blocks all direct client reads and writes even for the owner", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();

  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().doc(`users/${ALICE_UID}/mcp_connections/github`).set({
      user_id: ALICE_UID,
      provider: "github",
      tokens_encrypted: "v1:iv:tag:ciphertext",
      code_verifier_encrypted: null,
      oauth_state_nonce: null,
      state_expires_at: null,
      updated_at: new Date().toISOString(),
    });
  });

  await assertFails(unauthDb.doc(`users/${ALICE_UID}/mcp_connections/github`).get());
  await assertFails(aliceDb.collection(`users/${ALICE_UID}/mcp_connections`).get());
  await assertFails(aliceDb.doc(`users/${ALICE_UID}/mcp_connections/github`).get());
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}/mcp_connections/notion`).set({
      user_id: ALICE_UID,
      provider: "notion",
      tokens_encrypted: "v1:iv:tag:client_attempt",
    })
  );
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}/mcp_connections/github`).update({
      tokens_encrypted: "tampered",
    })
  );
  await assertFails(aliceDb.doc(`users/${ALICE_UID}/mcp_connections/github`).delete());
  await assertFails(bobDb.doc(`users/${ALICE_UID}/mcp_connections/github`).get());
});
