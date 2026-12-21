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
| `FIREBASE_SERVICE_ACCOUNT_JSON` | (Optional) complete, rotated Firebase Admin service-account JSON, stored as one GitHub secret |
| `FIREBASE_ADMIN_CHECK_TOKEN` | (Optional) long random bearer token protecting the Firebase Admin verification endpoint |

Do not put key values in commits, workflow YAML, app resources, or chat messages. Never use a service-account JSON file in the Android app. If a service-account key has been shared or uploaded, revoke that key in Google Cloud IAM and create a replacement before adding the replacement as a GitHub secret.

On a push to `main` that changes this Worker, or when manually dispatched, GitHub Actions runs the tests, copies the two provider keys into Cloudflare Worker encrypted secrets, and deploys the existing `voice-less` Worker. The provider credentials remain encrypted in GitHub Secrets and Cloudflare Worker secrets. The optional Firebase secrets are also copied to Cloudflare Worker secrets when both are supplied.

## Endpoints

- `GET /health` reports service status and whether each provider secret is configured. It never returns key values.
- `POST /v1/chat` accepts `messages` and an optional `systemInstruction`.
- `POST /v1/firebase/admin-check` verifies the server-side service-account credential and checks Firestore database-list access. It requires `Authorization: Bearer <FIREBASE_ADMIN_CHECK_TOKEN>`. It returns project/service-account metadata only, never the private key or OAuth token. This is a backend verification endpoint, not an Android client configuration endpoint.

Example request:

```json
{
  "messages": [{ "role": "user", "content": "Hello" }],
  "systemInstruction": "You are a helpful assistant."
}
```

The Worker applies an edge rate limit of 20 requests per client IP per 60 seconds when the configured Cloudflare Rate Limiting binding is available.


## Android Firebase client configuration

The Admin SDK service-account JSON is not an Android `google-services.json` file. It does not contain the Android Firebase app ID or client API key. To enable Firebase Authentication, Firestore, and Firebase AI directly in Android, register the exact application ID `com.aistudio.aurora.k7m9xp` in the Firebase project and provide the generated Android `google-services.json` through the app's normal secure build configuration. The app remains able to use guest mode and the Cloudflare Gemini/Groq gateway without it.
