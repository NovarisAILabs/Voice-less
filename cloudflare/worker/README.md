# Voice-less AI Gateway

Cloudflare Worker backend for the Voice-less Android app. Gemini is the primary provider; Groq is used only when Gemini is unavailable or returns an error.

## Endpoints

- `GET /health` — reports service status and whether provider secrets are configured (never returns secret values).
- `POST /v1/chat` — accepts a chat request and returns the selected provider and response.

Example request:

```json
{
  "messages": [
    { "role": "user", "content": "Hello" }
  ],
  "systemInstruction": "You are a helpful assistant."
}
```

## Deploy

From the repository root:

```bash
npx wrangler deploy --config cloudflare/worker/wrangler.toml
```

In Cloudflare Workers & Pages, set the Worker secrets:

- `GEMINI_API_KEY`
- `GROQ_API_KEY`

Do not commit API keys or put them in the Android app.

Android integration
-------------------
The Android app's ordinary text-chat path calls the Worker at
`https://voice-less.schoolershubit5.workers.dev/v1/chat`. The app sends
conversation text and a non-secret system instruction; provider credentials
remain in Cloudflare runtime secrets. The Worker tries Gemini first and uses
Groq only if Gemini fails.

Android turns that require native device actions, function calling, spatial
tools, or structured card generation continue through the existing Firebase AI
Logic path. If the Worker request fails, ordinary text chat also falls back to
the app's existing Firebase AI Logic models.

After deployment, verify:

```bash
curl https://voiceless-ai-gateway.<your-subdomain>.workers.dev/health
```

Then test `POST /v1/chat` with a small message. The Worker currently exposes a public endpoint; before broad production use, add abuse protection such as Cloudflare rate limiting and Firebase App Check/token verification.

## Abuse protection

The Worker uses a Cloudflare Rate Limiting binding named `CHAT_RATE_LIMITER` to cap the public chat endpoint at 20 requests per client IP per 60 seconds. Cloudflare's built-in rate limiter is enforced per data-center (colo), so it is a baseline cost-abuse control rather than a globally exact quota. The Worker returns HTTP 429 when the limit is exceeded. Keep provider keys in Worker secrets only.

A live GitHub Actions smoke test sends a small real `POST /v1/chat` request after Worker changes and verifies that a configured provider returns a non-empty response. It retries briefly while the Cloudflare deployment is rolling out.
