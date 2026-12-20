# Voice-less Gemini/Groq gateway

This Cloudflare Worker provides the Voice-less chat backend.

- Gemini is the primary text-generation provider.
- Groq is called automatically when Gemini is unavailable, fails, or has no configured key.
- Provider keys are never included in the Android APK or source code.
- The existing Worker name is `voice-less`.

## GitHub Actions secrets

Open the repository's **Settings → Secrets and variables → Actions → New repository secret** and add these four secrets:

| Secret name | Purpose |
| --- | --- |
| `GEMINI_API_KEY` | Google AI Studio Gemini API key |
| `GROQ_API_KEY` | Groq API key |
| `CLOUDFLARE_API_TOKEN` | Cloudflare API token with permission to edit/deploy Workers |
| `CLOUDFLARE_ACCOUNT_ID` | Cloudflare account ID that owns the existing Worker |

Do not put key values in commits, workflow YAML, app resources, or chat messages.

On a push to `main` that changes this Worker, or when manually dispatched, GitHub Actions runs the tests, copies the two provider keys into Cloudflare Worker encrypted secrets, and deploys the existing `voice-less` Worker. The provider credentials remain encrypted in GitHub Secrets and Cloudflare Worker secrets.

## Endpoints

- `GET /health` reports service status and whether each provider secret is configured. It never returns key values.
- `POST /v1/chat` accepts `messages` and an optional `systemInstruction`.

Example request:

```json
{
  "messages": [{ "role": "user", "content": "Hello" }],
  "systemInstruction": "You are a helpful assistant."
}
```

The Worker applies an edge rate limit of 20 requests per client IP per 60 seconds when the configured Cloudflare Rate Limiting binding is available.
