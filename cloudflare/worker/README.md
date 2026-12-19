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
