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

function base64UrlEncode(value) {
  const bytes = typeof value === "string" ? new TextEncoder().encode(value) : value;
  let binary = "";
  for (const byte of bytes) binary += String.fromCharCode(byte);
  return btoa(binary).replace(/=/g, "").replace(/\+/g, "-").replace(/\//g, "_");
}

async function firebaseAdminAccess(serviceAccountJson) {
  const account = JSON.parse(serviceAccountJson);
  if (!account.project_id || !account.client_email || !account.private_key) {
    throw new Error("Service-account JSON is missing required fields.");
  }
  const now = Math.floor(Date.now() / 1000);
  const unsigned = base64UrlEncode(JSON.stringify({ alg: "RS256", typ: "JWT" })) + "." +
    base64UrlEncode(JSON.stringify({
      iss: account.client_email,
      scope: "https://www.googleapis.com/auth/cloud-platform",
      aud: "https://oauth2.googleapis.com/token",
      iat: now,
      exp: now + 3600
    }));
  const pem = account.private_key.replace(/-----BEGIN PRIVATE KEY-----|-----END PRIVATE KEY-----|\s/g, "");
  const keyBytes = Uint8Array.from(atob(pem), (char) => char.charCodeAt(0));
  const key = await crypto.subtle.importKey(
    "pkcs8", keyBytes, { name: "RSASSA-PKCS1-v1_5", hash: "SHA-256" }, false, ["sign"]
  );
  const signature = await crypto.subtle.sign("RSASSA-PKCS1-v1_5", key, new TextEncoder().encode(unsigned));
  const assertion = unsigned + "." + base64UrlEncode(new Uint8Array(signature));
  const response = await fetch("https://oauth2.googleapis.com/token", {
    method: "POST",
    headers: { "Content-Type": "application/x-www-form-urlencoded" },
    body: new URLSearchParams({
      grant_type: "urn:ietf:params:oauth:grant-type:jwt-bearer",
      assertion
    }),
    signal: AbortSignal.timeout(15000)
  });
  if (!response.ok) throw new Error("Google OAuth rejected the service-account credential.");
  const token = await response.json();
  if (!token.access_token) throw new Error("Google OAuth returned no access token.");
  return { accessToken: token.access_token, projectId: account.project_id, clientEmail: account.client_email };
}

async function verifyFirebaseAdmin(env) {
  if (!env.FIREBASE_SERVICE_ACCOUNT_JSON) {
    return json({ ok: false, error: "Firebase Admin is not configured on the server." }, 503);
  }
  try {
    const account = await firebaseAdminAccess(env.FIREBASE_SERVICE_ACCOUNT_JSON);
    const response = await fetch(
      "https://firestore.googleapis.com/v1/projects/" + encodeURIComponent(account.projectId) + "/databases",
      {
        headers: { Authorization: "Bearer " + account.accessToken },
        signal: AbortSignal.timeout(15000)
      }
    );
    if (!response.ok) {
      console.warn("Firebase Admin Firestore verification returned HTTP", response.status);
      return json({
        ok: false,
        projectId: account.projectId,
        error: "Credential accepted, but Firestore access was not verified. Check the Firestore API and service-account IAM permissions."
      }, 502);
    }
    const data = await response.json();
    return json({
      ok: true,
      projectId: account.projectId,
      serviceAccount: account.clientEmail,
      firestoreAccessible: true,
      databases: (data.databases || []).map((database) => database.name)
    });
  } catch (error) {
    console.error("Firebase Admin verification failed:", error?.message || "unknown error");
    return json({ ok: false, error: "Firebase Admin verification failed. Check the server-side credential and Google Cloud configuration." }, 502);
  }
}

async function askGemini(env, messages, systemInstruction) {
  const model = env.GEMINI_MODEL || "gemini-2.5-flash";
  const contents = messages.map((message) => ({
    role: message.role === "assistant" ? "model" : "user",
    parts: [{ text: message.content }]
  }));
  const payload = { contents };
  if (systemInstruction) payload.systemInstruction = { parts: [{ text: systemInstruction }] };

  const response = await fetch(
    `https://generativelanguage.googleapis.com/v1beta/models/${encodeURIComponent(model)}:generateContent?key=${encodeURIComponent(env.GEMINI_API_KEY)}`,
    {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify(payload),
      signal: AbortSignal.timeout(25000)
    }
  );

  if (!response.ok) throw new Error(`Gemini HTTP ${response.status}`);
  const data = await response.json();
  const text = data.candidates?.[0]?.content?.parts?.map((part) => part.text || "").join("").trim();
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

  if (!response.ok) throw new Error(`Groq HTTP ${response.status}`);
  const data = await response.json();
  const text = data.choices?.[0]?.message?.content?.trim();
  if (!text) throw new Error("Groq returned an empty response.");
  return { text, provider: "groq", model };
}

export default {
  async fetch(request, env) {
    if (request.method === "OPTIONS") return new Response(null, { status: 204, headers: corsHeaders });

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

    if (request.method === "POST" && url.pathname === "/v1/firebase/admin-check") {
      const expected = env.FIREBASE_ADMIN_CHECK_TOKEN;
      const supplied = request.headers.get("Authorization") || "";
      if (!expected || supplied !== "Bearer " + expected) {
        return json({ error: "Unauthorized." }, 401);
      }
      return verifyFirebaseAdmin(env);
    }

    // Image generation is server-side so the Android app never needs provider credentials.
    if (request.method === "POST" && url.pathname === "/v1/images") {
      const clientIp = request.headers.get("CF-Connecting-IP") || "unknown";
      if (env.IMAGE_RATE_LIMITER) {
        const { success } = await env.IMAGE_RATE_LIMITER.limit({ key: clientIp });
        if (!success) return json({ error: "Image generation is rate-limited. Please wait and try again." }, 429);
      }
      if (!env.AI || typeof env.AI.run !== "function") {
        return json({ error: "Cloudflare Workers AI is not configured for image generation." }, 503);
      }
      let body;
      try { body = await request.json(); }
      catch { return json({ error: "Request body must be valid JSON." }, 400); }
      const prompt = typeof body.prompt === "string" ? body.prompt.trim() : "";
      if (!prompt || prompt.length > 1200) {
        return json({ error: "An image prompt of 1–1200 characters is required." }, 400);
      }
      try {
        const form = new FormData();
        form.append("prompt", prompt);
        form.append("width", "768");
        form.append("height", "768");
        const serialized = new Response(form);
        const generated = await env.AI.run(
          env.IMAGE_MODEL || "@cf/black-forest-labs/flux-2-klein-9b",
          { multipart: { body: serialized.body, contentType: serialized.headers.get("content-type") } }
        );
        if (typeof generated?.image !== "string" || !generated.image) {
          throw new Error("Workers AI returned no base64 image data.");
        }
        const binary = atob(generated.image);
        const imageBytes = Uint8Array.from(binary, (character) => character.charCodeAt(0));
        return new Response(imageBytes, {
          status: 200,
          headers: {
            ...corsHeaders,
            "Content-Type": "image/jpeg",
            "Cache-Control": "no-store",
            "X-AURORA-Image-Provider": "cloudflare-workers-ai"
          }
        });
      } catch (error) {
        console.error("Cloudflare image generation failed:", error?.message || "unknown error");
        return json({ error: "Cloudflare image generation failed. Please retry later." }, 502);
      }
    }

    if (request.method !== "POST" || url.pathname !== "/v1/chat") {
      return json({ error: "Not found." }, 404);
    }

    const clientIp = request.headers.get("CF-Connecting-IP") || "unknown";
    if (env.CHAT_RATE_LIMITER) {
      const { success } = await env.CHAT_RATE_LIMITER.limit({ key: clientIp });
      if (!success) return json({ error: "Too many requests. Please wait a minute and try again." }, 429);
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

    let primaryFailure = null;
    if (env.GEMINI_API_KEY) {
      try {
        const result = await askGemini(env, messages, systemInstruction);
        return json({ ok: true, ...result, fallbackUsed: false });
      } catch (error) {
        primaryFailure = error;
        console.warn("Gemini primary provider failed; trying Groq fallback.", error?.message || "unknown error");
      }
    }

    if (env.GROQ_API_KEY) {
      try {
        const result = await askGroq(env, messages, systemInstruction);
        return json({ ok: true, ...result, fallbackUsed: true });
      } catch (error) {
        console.error("Groq fallback provider failed.", error?.message || "unknown error");
      }
    }

    const missing = [];
    if (!env.GEMINI_API_KEY) missing.push("Gemini is not configured.");
    if (!env.GROQ_API_KEY) missing.push("Groq is not configured.");
    return json({
      ok: false,
      error: "All configured AI providers failed.",
      details: missing.length ? missing : ["Please retry later."]
    }, 502);
  }
};
