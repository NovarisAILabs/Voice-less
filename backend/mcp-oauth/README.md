# Companion MCP OAuth Backend (Zero-Credential End-User Sign-In)

Holds your single GitHub OAuth App credentials (`GITHUB_CLIENT_ID`, `GITHUB_CLIENT_SECRET`) on the server, encrypts each user's OAuth tokens with AES-256-GCM, stores them directly in Firebase Firestore at `users/{uid}/mcp_connections/{provider}` via the Firebase Admin SDK (blocked from direct client reads/writes in `firestore.rules`), and proxies MCP tool calls so **end users only tap "Sign in with GitHub"** inside the Android app.

## Deploy on Render

- **Root Directory:** `backend/mcp-oauth`
- **Build Command:** `npm install && npm run build`
- **Start Command:** `npm start`
- **Health Check Path:** `/health`
- **Port:** binds automatically to `process.env.PORT || 10000` on `0.0.0.0`

## Required Environment Variables (`.env.example`)

- `APP_URL` — your Render HTTPS URL (e.g., `https://your-service.onrender.com`)
- `FIREBASE_PROJECT_ID` — `gen-lang-client-0073311522`
- `FIREBASE_SERVICE_ACCOUNT_JSON` — single-line JSON key downloaded from **Firebase Console → Project settings → Service accounts → Generate new private key**
- `GITHUB_CLIENT_ID` & `GITHUB_CLIENT_SECRET` — from your GitHub OAuth App (`https://github.com/settings/applications/new`) with callback URL `https://<your-render-url>/api/mcp/github/callback`
- `TOKEN_ENCRYPTION_KEY` — 32-byte random base64 or 64-char hex string for AES-256-GCM encryption
- `MCP_STATE_SECRET` — random string (16+ chars) for signing CSRF state tokens

## Optional Environment Variables

- `FIRESTORE_DATABASE_ID` — defaults automatically to `ai-studio-android-aurora-99217c72-d5cd-45d0-9b15-34073b1d8f66`
- `PORT` — defaults automatically to `10000`

## Connect to Android App

In AI Studio **Secrets**, set `MCP_OAUTH_BACKEND_URL` to your Render HTTPS URL (`https://<your-render-url>`).
