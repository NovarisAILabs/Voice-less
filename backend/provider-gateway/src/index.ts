export interface Env {
  AI: { run(model: string, input: Record<string, unknown>): Promise<unknown> };
  FIREBASE_PROJECT_ID: string;
  GOOGLE_API_KEY?: string;
  GROQ_API_KEY?: string;
  OPENROUTER_API_KEY?: string;
}

type ChatMessage = { role: "system" | "user" | "assistant"; content: string };
type ChatBody = { messages: ChatMessage[]; model?: string; temperature?: number; max_tokens?: number };

const CHAT_PROVIDERS = ["gemini", "groq", "workers-ai", "openrouter"] as const;
const RETRYABLE = new Set([408, 409, 425, 429, 500, 502, 503, 504]);

function json(data: unknown, status = 200): Response {
  return new Response(JSON.stringify(data), {
    status,
    headers: { "content-type": "application/json; charset=utf-8", "cache-control": "no-store" },
  });
}

function decodeBase64Url(value: string): Uint8Array {
  const padded = value.replace(/-/g, "+").replace(/_/g, "/") + "===".slice((value.length + 3) % 4);
  const binary = atob(padded);
  return Uint8Array.from(binary, (char) => char.charCodeAt(0));
}

async function verifyFirebaseIdToken(token: string, projectId: string): Promise<boolean> {
  try {
    const parts = token.split(".");
    if (parts.length !== 3) return false;
    const header = JSON.parse(new TextDecoder().decode(decodeBase64Url(parts[0])));
    const claims = JSON.parse(new TextDecoder().decode(decodeBase64Url(parts[1])));
    const now = Math.floor(Date.now() / 1000);
    if (header.alg !== "RS256" || !header.kid || claims.aud !== projectId ||
        claims.iss !== `https://securetoken.google.com/${projectId}` ||
        typeof claims.sub !== "string" || !claims.sub ||
        typeof claims.exp !== "number" || claims.exp <= now ||
        typeof claims.iat !== "number" || claims.iat > now + 60) return false;

    const response = await fetch("https://www.googleapis.com/service_accounts/v1/jwk/securetoken@system.gserviceaccount.com");
    if (!response.ok) return false;
    const jwks = await response.json() as { keys: JsonWebKey[] };
    const jwk = jwks.keys.find((key) => (key as JsonWebKey & { kid?: string }).kid === header.kid);
    if (!jwk) return false;
    const key = await crypto.subtle.importKey("jwk", jwk, { name: "RSASSA-PKCS1-v1_5", hash: "SHA-256" }, false, ["verify"]);
    return crypto.subtle.verify(
      "RSASSA-PKCS1-v1_5",
      key,
      decodeBase64Url(parts[2]),
      new TextEncoder().encode(`${parts[0]}.${parts[1]}`),
    );
  } catch {
    return false;
  }
}

async function openAiCompatible(
  url: string,
  apiKey: string,
  model: string,
  messages: ChatMessage[],
  temperature: number,
  maxTokens: number,
): Promise<string> {
  const response = await fetch(url, {
    method: "POST",
    headers: { authorization: `Bearer ${apiKey}`, "content-type": "application/json" },
    body: JSON.stringify({ model, messages, temperature, max_tokens: maxTokens }),
  });
  if (!response.ok) throw Object.assign(new Error(`provider_http_${response.status}`), { status: response.status });
  const payload = await response.json() as { choices?: Array<{ message?: { content?: string } }> };
  const content = payload.choices?.[0]?.message?.content;
  if (typeof content !== "string" || !content.trim()) throw new Error("provider_empty_response");
  return content;
}

async function callProvider(
  provider: typeof CHAT_PROVIDERS[number],
  env: Env,
  body: ChatBody,
): Promise<string> {
  const messages = body.messages;
  const temperature = Math.min(1.5, Math.max(0, body.temperature ?? 0.7));
  const maxTokens = Math.min(4096, Math.max(64, body.max_tokens ?? 1200));

  if (provider === "gemini") {
    if (!env.GOOGLE_API_KEY) throw new Error("provider_not_configured");
    const contents = messages.filter((m) => m.role !== "system").map((m) => ({
      role: m.role === "assistant" ? "model" : "user",
      parts: [{ text: m.content }],
    }));
    const system = messages.find((m) => m.role === "system")?.content;
    const response = await fetch(
      `https://generativelanguage.googleapis.com/v1beta/models/${encodeURIComponent(body.model || "gemini-2.5-flash")}:generateContent?key=${encodeURIComponent(env.GOOGLE_API_KEY)}`,
      {
        method: "POST",
        headers: { "content-type": "application/json" },
        body: JSON.stringify({
          contents,
          ...(system ? { systemInstruction: { parts: [{ text: system }] } } : {}),
          generationConfig: { temperature, maxOutputTokens: maxTokens },
        }),
      },
    );
    if (!response.ok) throw Object.assign(new Error(`provider_http_${response.status}`), { status: response.status });
    const payload = await response.json() as { candidates?: Array<{ content?: { parts?: Array<{ text?: string }> } }> };
    const content = payload.candidates?.[0]?.content?.parts?.map((part) => part.text || "").join("");
    if (!content?.trim()) throw new Error("provider_empty_response");
    return content;
  }

  if (provider === "groq") {
    if (!env.GROQ_API_KEY) throw new Error("provider_not_configured");
    return openAiCompatible("https://api.groq.com/openai/v1/chat/completions", env.GROQ_API_KEY,
      body.model || "llama-3.3-70b-versatile", messages, temperature, maxTokens);
  }

  if (provider === "openrouter") {
    if (!env.OPENROUTER_API_KEY) throw new Error("provider_not_configured");
    return openAiCompatible("https://openrouter.ai/api/v1/chat/completions", env.OPENROUTER_API_KEY,
      body.model || "openrouter/free", messages, temperature, maxTokens);
  }

  const lastUser = [...messages].reverse().find((m) => m.role === "user")?.content || "";
  const system = messages.find((m) => m.role === "system")?.content || "You are a helpful assistant.";
  const result = await env.AI.run("@cf/meta/llama-3.1-8b-instruct", {
    messages: [{ role: "system", content: system }, ...messages.filter((m) => m.role !== "system")],
    max_tokens: maxTokens,
    temperature,
  }) as { response?: string };
  if (!result.response?.trim()) throw new Error("provider_empty_response");
  return result.response;
}

async function handleChat(request: Request, env: Env): Promise<Response> {
  let body: ChatBody;
  try { body = await request.json() as ChatBody; } catch { return json({ error: "invalid_json" }, 400); }
  if (!Array.isArray(body.messages) || body.messages.length === 0 ||
      body.messages.some((m) => !m || !["system", "user", "assistant"].includes(m.role) ||
        typeof m.content !== "string" || m.content.length > 20000)) {
    return json({ error: "invalid_messages" }, 400);
  }

  const errors: Array<{ provider: string; reason: string }> = [];
  for (const provider of CHAT_PROVIDERS) {
    try {
      const content = await callProvider(provider, env, body);
      return json({ content, provider, fallback: errors.length > 0, attempted: errors.map((e) => e.provider) });
    } catch (error) {
      const status = (error as { status?: number }).status;
      const reason = error instanceof Error ? error.message : "provider_error";
      errors.push({ provider, reason });
      // A quota, outage, timeout or configuration problem should move to the next provider.
      // Invalid user input is rejected before provider calls and is never retried here.
      if (status && !RETRYABLE.has(status) && status !== 401 && status !== 403 && status !== 404) {
        continue;
      }
    }
  }
  return json({ error: "all_providers_unavailable", attempted: errors }, 503);
}

async function handleTts(request: Request): Promise<Response> {
  let body: { input?: string; voice?: string; model?: string };
  try { body = await request.json() as typeof body; } catch { return json({ error: "invalid_json" }, 400); }
  if (typeof body.input !== "string" || !body.input.trim() || body.input.length > 500) {
    return json({ error: "tts_input_must_be_1_to_500_characters" }, 400);
  }
  // TTS.ai currently documents anonymous free Kokoro streaming. The app retains
  // its on-device Kokoro engine as the no-network fallback.
  const upstream = await fetch("https://api.tts.ai/v1/tts/stream/", {
    method: "POST",
    headers: { "content-type": "application/json" },
    body: JSON.stringify({ input: body.input, model: body.model || "kokoro", voice: body.voice || "af_heart" }),
  });
  if (!upstream.ok) return json({ error: "tts_provider_unavailable", status: upstream.status }, 503);
  return new Response(upstream.body, {
    status: 200,
    headers: {
      "content-type": upstream.headers.get("content-type") || "text/event-stream",
      "cache-control": "no-store",
      "x-voice-provider": "tts.ai-kokoro",
    },
  });
}

export default {
  async fetch(request: Request, env: Env): Promise<Response> {
    const url = new URL(request.url);
    if (request.method === "OPTIONS") {
      return new Response(null, { status: 204, headers: {
        "access-control-allow-origin": "*",
        "access-control-allow-methods": "GET, POST, OPTIONS",
        "access-control-allow-headers": "authorization, content-type",
      }});
    }
    if (url.pathname === "/health" && request.method === "GET") {
      return json({ ok: true, service: "voiceless-provider-gateway", chatProviders: CHAT_PROVIDERS,
        tts: ["tts.ai-kokoro", "on-device-kokoro-fallback"] });
    }
    if (!["/v1/chat", "/v1/tts"].includes(url.pathname) || request.method !== "POST") {
      return json({ error: "not_found" }, 404);
    }
    const auth = request.headers.get("authorization") || "";
    const token = auth.startsWith("Bearer ") ? auth.slice(7) : "";
    if (!token || !await verifyFirebaseIdToken(token, env.FIREBASE_PROJECT_ID)) {
      return json({ error: "unauthorized" }, 401);
    }
    if (url.pathname === "/v1/chat") return handleChat(request, env);
    return handleTts(request);
  },
};
