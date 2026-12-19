const corsHeaders = {
  "Access-Control-Allow-Origin": "*",
  "Access-Control-Allow-Methods": "GET, POST, OPTIONS",
  "Access-Control-Allow-Headers": "Content-Type, Authorization",
  "Access-Control-Max-Age": "86400"
};

function json(data, status = 200) {
  return new Response(JSON.stringify(data), {
    status,
    headers: { ...corsHeaders, "Content-Type": "application/json; charset=utf-8" }
  });
}

function normalizeMessages(body) {
  const input = Array.isArray(body.messages)
    ? body.messages
    : (typeof body.message === "string" ? [{ role: "user", content: body.message }] : []);

  if (!input.length || input.length > 30) {
    throw new Error("Send between 1 and 30 messages.");
  }

  return input.map((item) => {
    const role = item?.role === "assistant" || item?.role === "model" ? "assistant" : "user";
    const content = typeof item?.content === "string" ? item.content.trim() : "";
    if (!content || content.length > 12000) {
      throw new Error("Each message must contain 1–12000 characters.");
    }
    return { role, content };
  });
}

async function askGemini(env, messages, systemInstruction) {
  const model = env.GEMINI_MODEL || "gemini-2.5-flash";
  const contents = messages.map((m) => ({
    role: m.role === "assistant" ? "model" : "user",
    parts: [{ text: m.content }]
  }));
  const payload = { contents };
  if (systemInstruction) {
    payload.systemInstruction = { parts: [{ text: systemInstruction }] };
  }

  const response = await fetch(
    `https://generativelanguage.googleapis.com/v1beta/models/${encodeURIComponent(model)}:generateContent?key=${encodeURIComponent(env.GEMINI_API_KEY)}`,
    {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify(payload),
      signal: AbortSignal.timeout(25000)
    }
  );

  if (!response.ok) {
    const detail = await response.text();
    throw new Error(`Gemini returned HTTP ${response.status}: ${detail.slice(0, 400)}`);
  }
  const data = await response.json();
  const text = data.candidates?.[0]?.content?.parts
    ?.map((part) => part.text || "")
    .join("")
    .trim();
  if (!text) throw new Error("Gemini returned an empty response.");
  return { text, provider: "gemini", model };
}

async function askGroq(env, messages, systemInstruction) {
  const model = env.GROQ_MODEL || "llama-3.3-70b-versatile";
  const groqMessages = [];
  if (systemInstruction) groqMessages.push({ role: "system", content: systemInstruction });
  groqMessages.push(...messages);
  const response = await fetch("https://api.groq.com/openai/v1/chat/completions", {
    method: "POST",
    headers: {
      "Authorization": `Bearer ${env.GROQ_API_KEY}`,
      "Content-Type": "application/json"
    },
    body: JSON.stringify({ model, messages: groqMessages, temperature: 0.7 }),
    signal: AbortSignal.timeout(25000)
  });

  if (!response.ok) {
    const detail = await response.text();
    throw new Error(`Groq returned HTTP ${response.status}: ${detail.slice(0, 400)}`);
  }
  const data = await response.json();
  const text = data.choices?.[0]?.message?.content?.trim();
  if (!text) throw new Error("Groq returned an empty response.");
  return { text, provider: "groq", model };
}

export default {
  async fetch(request, env) {
    if (request.method === "OPTIONS") {
      return new Response(null, { status: 204, headers: corsHeaders });
    }

    const url = new URL(request.url);
    if (request.method === "GET" && url.pathname === "/health") {
      return json({
        ok: true,
        service: "voiceless-ai-gateway",
        providers: {
          gemini: Boolean(env.GEMINI_API_KEY),
          groq: Boolean(env.GROQ_API_KEY)
        },
        routing: "gemini-primary-groq-fallback"
      });
    }

    if (request.method !== "POST" || url.pathname !== "/v1/chat") {
      return json({ error: "Not found." }, 404);
    }

    // Apply a conservative per-IP request budget before parsing or calling paid providers.
    // Cloudflare Rate Limiting bindings are enforced at the edge and are scoped per colo.
    const clientIp = request.headers.get("CF-Connecting-IP") || "unknown";
    if (env.CHAT_RATE_LIMITER) {
      const { success } = await env.CHAT_RATE_LIMITER.limit({ key: clientIp });
      if (!success) {
        return json({ error: "Too many requests. Please wait a minute and try again." }, 429);
      }
    }

    const length = Number(request.headers.get("Content-Length") || 0);
    if (length > 64000) return json({ error: "Request is too large." }, 413);

    let body;
    try {
      body = await request.json();
    } catch {
      return json({ error: "Request body must be valid JSON." }, 400);
    }

    let messages;
    try {
      messages = normalizeMessages(body);
    } catch (error) {
      return json({ error: error.message }, 400);
    }

    const systemInstruction = typeof body.systemInstruction === "string"
      ? body.systemInstruction.slice(0, 6000)
      : "";

    const failures = [];
    if (env.GEMINI_API_KEY) {
      try {
        const result = await askGemini(env, messages, systemInstruction);
        return json({ ok: true, ...result, fallbackUsed: false });
      } catch (error) {
        failures.push(error.message);
      }
    } else {
      failures.push("Gemini is not configured.");
    }

    if (env.GROQ_API_KEY) {
      try {
        const result = await askGroq(env, messages, systemInstruction);
        return json({ ok: true, ...result, fallbackUsed: true });
      } catch (error) {
        failures.push(error.message);
      }
    } else {
      failures.push("Groq is not configured.");
    }

    return json({
      ok: false,
      error: "All configured AI providers failed.",
      details: failures
    }, 502);
  }
};
