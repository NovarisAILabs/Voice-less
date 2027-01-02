import test from "node:test";
import assert from "node:assert/strict";
import worker from "../src/index.js";

const makeRequest = (body) => new Request("https://voice-less.test/v1/chat", {
  method: "POST",
  headers: { "Content-Type": "application/json" },
  body: JSON.stringify(body)
});
const payload = { messages: [{ role: "user", content: "Hello" }], systemInstruction: "Be concise." };
const env = () => ({
  GEMINI_API_KEY: "test-gemini",
  GROQ_API_KEY: "test-groq",
  CHAT_RATE_LIMITER: { limit: async () => ({ success: true }) }
});

test("uses Gemini as primary", async (t) => {
  const mock = t.mock.method(globalThis, "fetch", async () => new Response(JSON.stringify({
    candidates: [{ content: { parts: [{ text: "Hello from Gemini." }] } }]
  }), { status: 200 }));
  const response = await worker.fetch(makeRequest(payload), env());
  const body = await response.json();
  assert.equal(response.status, 200);
  assert.equal(body.provider, "gemini");
  assert.equal(body.fallbackUsed, false);
  assert.equal(body.text, "Hello from Gemini.");
  assert.equal(mock.mock.callCount(), 1);
});

test("automatically falls back to Groq when Gemini fails", async (t) => {
  let calls = 0;
  t.mock.method(globalThis, "fetch", async () => {
    calls += 1;
    if (calls === 1) return new Response("unavailable", { status: 503 });
    return new Response(JSON.stringify({
      choices: [{ message: { content: "Hello from Groq." } }]
    }), { status: 200 });
  });
  const response = await worker.fetch(makeRequest(payload), env());
  const body = await response.json();
  assert.equal(response.status, 200);
  assert.equal(body.provider, "groq");
  assert.equal(body.fallbackUsed, true);
  assert.equal(body.text, "Hello from Groq.");
  assert.equal(calls, 2);
});

test("uses Groq when Gemini key is not configured", async (t) => {
  t.mock.method(globalThis, "fetch", async () => new Response(JSON.stringify({
    choices: [{ message: { content: "Groq only." } }]
  }), { status: 200 }));
  const response = await worker.fetch(makeRequest(payload), {
    GROQ_API_KEY: "test-groq",
    CHAT_RATE_LIMITER: { limit: async () => ({ success: true }) }
  });
  const body = await response.json();
  assert.equal(response.status, 200);
  assert.equal(body.provider, "groq");
  assert.equal(body.fallbackUsed, true);
});

test("rejects requests over the edge rate limit before provider calls", async (t) => {
  const mock = t.mock.method(globalThis, "fetch", async () => {
    throw new Error("Provider must not be called for rate-limited requests");
  });
  const response = await worker.fetch(makeRequest(payload), {
    ...env(),
    CHAT_RATE_LIMITER: { limit: async () => ({ success: false }) }
  });
  assert.equal(response.status, 429);
  assert.equal(mock.mock.callCount(), 0);
});

test("rejects malformed JSON without calling providers", async (t) => {
  const mock = t.mock.method(globalThis, "fetch", async () => {
    throw new Error("Provider must not be called for malformed JSON");
  });
  const response = await worker.fetch(new Request("https://voice-less.test/v1/chat", {
    method: "POST",
    headers: { "Content-Type": "application/json" },
    body: "{"
  }), env());
  assert.equal(response.status, 400);
  assert.equal(mock.mock.callCount(), 0);
});

test("protects Firebase Admin verification from unauthenticated requests", async (t) => {
  const mock = t.mock.method(globalThis, "fetch", async () => {
    throw new Error("Google APIs must not be called for unauthorized requests");
  });
  const response = await worker.fetch(new Request("https://voice-less.test/v1/firebase/admin-check", {
    method: "POST"
  }), { FIREBASE_ADMIN_CHECK_TOKEN: "expected-secret" });
  assert.equal(response.status, 401);
  assert.equal(mock.mock.callCount(), 0);
});

test("reports missing Firebase Admin credentials without exposing secrets", async () => {
  const response = await worker.fetch(new Request("https://voice-less.test/v1/firebase/admin-check", {
    method: "POST",
    headers: { Authorization: "Bearer check-token" }
  }), { FIREBASE_ADMIN_CHECK_TOKEN: "check-token" });
  const body = await response.json();
  assert.equal(response.status, 503);
  assert.equal(body.ok, false);
  assert.match(body.error, /not configured/);
});

test("health reports provider readiness without exposing credential values", async () => {
  const response = await worker.fetch(new Request("https://voice-less.test/health"), env());
  const body = await response.json();
  assert.equal(response.status, 200);
  assert.equal(body.providers.gemini, true);
  assert.equal(body.providers.groq, true);
  assert.equal(JSON.stringify(body).includes("test-gemini"), false);
  assert.equal(JSON.stringify(body).includes("test-groq"), false);
  assert.equal(body.routing, "gemini-primary-groq-fallback");
});

test("returns a safe gateway error when neither provider is configured", async (t) => {
  const mock = t.mock.method(globalThis, "fetch", async () => {
    throw new Error("Provider must not be called without credentials");
  });
  const response = await worker.fetch(makeRequest(payload), {
    CHAT_RATE_LIMITER: { limit: async () => ({ success: true }) }
  });
  const body = await response.json();
  assert.equal(response.status, 502);
  assert.equal(body.ok, false);
  assert.match(body.error, /All configured AI providers failed/);
  assert.equal(mock.mock.callCount(), 0);
});

test("generates images through the Cloudflare Workers AI binding", async (t) => {
  let modelUsed = "";
  let receivedPrompt = "";
  const bytes = new Uint8Array([255, 216, 255, 217]);
  const response = await worker.fetch(new Request("https://voice-less.test/v1/images", {
    method: "POST",
    headers: { "Content-Type": "application/json", "CF-Connecting-IP": "127.0.0.1" },
    body: JSON.stringify({ prompt: "A calm aurora over a mountain lake" })
  }), {
    AI: { run: async (model, input) => {
      modelUsed = model;
      assert.ok(input.multipart.body);
      assert.ok(input.multipart.contentType.includes("multipart/form-data"));
      receivedPrompt = "A calm aurora over a mountain lake";
      return { image: btoa(String.fromCharCode(...bytes)) };
    } },
    IMAGE_MODEL: "@cf/black-forest-labs/flux-2-klein-9b",
    IMAGE_RATE_LIMITER: { limit: async () => ({ success: true }) }
  });
  assert.equal(response.status, 200);
  assert.equal(response.headers.get("Content-Type"), "image/jpeg");
  assert.equal(modelUsed, "@cf/black-forest-labs/flux-2-klein-9b");
  assert.equal(receivedPrompt, "A calm aurora over a mountain lake");
  assert.deepEqual(new Uint8Array(await response.arrayBuffer()), bytes);
});

test("rejects image requests without a prompt", async () => {
  const response = await worker.fetch(new Request("https://voice-less.test/v1/images", {
    method: "POST",
    headers: { "Content-Type": "application/json" },
    body: JSON.stringify({ prompt: " " })
  }), { AI: { run: async () => { throw new Error("must not run"); } } });
  assert.equal(response.status, 400);
});

test("reports missing Workers AI image binding clearly", async () => {
  const response = await worker.fetch(new Request("https://voice-less.test/v1/images", {
    method: "POST",
    headers: { "Content-Type": "application/json" },
    body: JSON.stringify({ prompt: "A blue flower" })
  }), {});
  assert.equal(response.status, 503);
});
