# Voiceless provider gateway

Cloudflare Worker gateway for **Voiceless main**. It keeps provider credentials off the Android APK and validates Firebase Authentication ID tokens before proxying requests.

## Endpoints

- `GET /health` — non-secret health and provider capability summary.
- `POST /v1/chat` — tries Gemini, Groq, Cloudflare Workers AI, then OpenRouter. It records attempted providers in the response and returns the provider that answered.
- `POST /v1/tts` — proxies TTS.ai's anonymous Kokoro MP3 endpoint (up to 500 characters/request, within its daily free allowance). The existing on-device Kokoro engine remains the preferred voice path; cloud is a short-utterance fallback.

Chat request:

```json
{
  "messages": [
    { "role": "system", "content": "You are Voiceless." },
    { "role": "user", "content": "Hello" }
  ]
}
```

Chat response:

```json
{ "content": "Hello!", "provider": "gemini", "fallback": false, "attempted": [] }
```

## Configure secrets (never commit these)

Set these as Cloudflare Worker secrets, not in GitHub, Gradle files, or the Android app:

- `GOOGLE_API_KEY` — Google AI Studio API key (free-tier model availability and quotas are account/model-specific).
- `GROQ_API_KEY` — Groq API key (respect the account's free-plan rate limits).
- `OPENROUTER_API_KEY` — optional; use only free model routes and do not enable paid credits/billing.

Cloudflare Workers AI is bound through the `AI` binding. Set `FIREBASE_PROJECT_ID` in Worker variables to the Firebase project that issues the app's ID tokens.

## Safety and cost behavior

- No paid provider is called by default; configure only free-tier keys/routes.
- The Worker never falls back by cycling multiple keys from the same provider.
- A provider quota/rate-limit, outage, timeout, missing key, or auth/config error causes the next provider to be tried.
- Provider/model quotas change. Do not hardcode assumed request counts.
- Keep a hard $0 budget: do not attach a payment method or enable paid model routing for this gateway.
- TTS.ai's anonymous free endpoint documents up to 5,000 characters/day and 500 characters/request. Its free output is for personal, non-commercial use; treat it as optional and quota-limited. Local Kokoro remains the preferred offline voice.

## Deployment

From this directory with Wrangler authenticated to the correct Cloudflare account:

1. Set `FIREBASE_PROJECT_ID` in `wrangler.toml`.
2. Add the three optional secrets with `wrangler secret put GOOGLE_API_KEY`, `wrangler secret put GROQ_API_KEY`, and `wrangler secret put OPENROUTER_API_KEY`.
3. Run `wrangler deploy`.
4. Test `GET /health`, then test authenticated chat and TTS from a development build.

## Android integration status

The Android client now has an opt-in adapter controlled by the Gradle property `VOICELESS_GATEWAY_URL`. It sends the signed-in user's Firebase ID token; it never embeds provider API keys. Text failover is attempted only after both existing Firebase Gemini routes fail. Cloud Kokoro is attempted only when the local Kokoro model is unavailable/fails and the utterance is at most 500 characters; local Kokoro remains first choice and Android system TTS remains the final fallback.

To enable the client in a build, supply `-PVOICELESS_GATEWAY_URL=https://YOUR-WORKER.workers.dev`. Google Sign-In can optionally be configured with `-PGOOGLE_WEB_CLIENT_ID=YOUR_FIREBASE_WEB_OAUTH_CLIENT_ID`; without it, Google Sign-In reports a clear configuration message and guest mode remains available. A Google AI Studio API key is a separate credential and cannot replace the OAuth web client ID. The gateway must first be deployed with the correct Firebase project ID and optional provider secrets. The app cannot use this adapter until that URL is configured.

The TTS.ai anonymous free tier documents up to 5,000 characters per day per IP and 500 characters per request. Its free-tier output is for personal, non-commercial use. Since requests are proxied through one Worker, all users of that Worker share the upstream IP quota. This is a limited fallback, not a production-scale voice guarantee.
