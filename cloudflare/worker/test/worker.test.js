import test from "node:test";
import assert from "node:assert/strict";
import worker from "../src/index.js";

const request = (body) => new Request("https://voice-less.test/v1/chat", {
  method: "POST",
  headers: { "Content-Type": "application/json" },
  body: JSON.stringify(body)
});

const payload = {
  messages: [{ role: "user", content: "Hello" }],
  systemInstruction: "Be concise."
};

test("uses Gemini as the primary provider", async (t) => {
  const fetchMock = t.mock.method(globalThis, "fetch", async () =>
    new Response(JSON.stringify({
      candidates: [{ content: { parts: [{ text: "Hello from Gemini." }] } }]
    }), { status: 200 })
  );

  const response = await worker.fetch(request(payload), {
    GEMINI_API_KEY: "test-gemini",
    GROQ_API_KEY: "test-groq",
    CHAT_RATE_LIMITER: { limit: async () => ({ success: true }) }
  });
  const body = await response.json();

  assert.equal(response.status, 200);
  assert.equal(body.provider, "gemini");
  assert.equal(body.fallbackUsed, false);
  assert.equal(body.text, "Hello from Gemini.");
  assert.equal(fetchMock.mock.callCount(), 1);
});

test("falls back to Groq when Gemini fails", async (t) => {
  let calls = 0;
  t.mock.method(globalThis, "fetch", async () => {
    calls += 1;
    if (calls === 1) return new Response("Gemini unavailable", { status: 503 });
    return new Response(JSON.stringify({
      choices: [{ message: { content: "Hello from Groq." } }]
    }), { status: 200 });
  });

  const response = await worker.fetch(request(payload), {
    GEMINI_API_KEY: "test-gemini",
    GROQ_API_KEY: "test-groq",
    CHAT_RATE_LIMITER: { limit: async () => ({ success: true }) }
  });
  const body = await response.json();

  assert.equal(response.status, 200);
  assert.equal(body.provider, "groq");
  assert.equal(body.fallbackUsed, true);
  assert.equal(body.text, "Hello from Groq.");
  assert.equal(calls, 2);
});

test("rejects requests over the edge rate limit before provider calls", async (t) => {
  const fetchMock = t.mock.method(globalThis, "fetch", async () => {
    throw new Error("Provider must not be called for rate-limited requests");
  });

  const response = await worker.fetch(request(payload), {
    GEMINI_API_KEY: "test-gemini",
    GROQ_API_KEY: "test-groq",
    CHAT_RATE_LIMITER: { limit: async () => ({ success: false }) }
  });
  const body = await response.json();

  assert.equal(response.status, 429);
  assert.match(body.error, /Too many requests/i);
  assert.equal(fetchMock.mock.callCount(), 0);
});

test("rejects malformed JSON without calling providers", async (t) => {
  const fetchMock = t.mock.method(globalThis, "fetch", async () => {
    throw new Error("Provider must not be called for malformed JSON");
  });
  const response = await worker.fetch(new Request("https://voice-less.test/v1/chat", {
    method: "POST",
    headers: { "Content-Type": "application/json" },
    body: "{"
  }), {
    GEMINI_API_KEY: "test-gemini",
    GROQ_API_KEY: "test-groq",
    CHAT_RATE_LIMITER: { limit: async () => ({ success: true }) }
  });

  assert.equal(response.status, 400);
  assert.equal(fetchMock.mock.callCount(), 0);
});
