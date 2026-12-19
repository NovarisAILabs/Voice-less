# Companion MCP OAuth Backend (Zero-Credential End-User Sign-In)

Holds your single GitHub OAuth App credentials (`GITHUB_CLIENT_ID`, `GITHUB_CLIENT_SECRET`) on the server, encrypts each user's access token with AES-256-GCM, and proxies GitHub MCP tool calls so **end users only tap "Sign in with GitHub"** inside the Android app.

## Deploy on Render

- **Root Directory:** `backend/mcp-oauth`
- **Build Command:** `npm install && npm run build`
- **Start Command:** `npm start`
- **Health Check Path:** `/health`
- **Port:** binds automatically to `process.env.PORT || 10000` on `0.0.0.0`

## Environment Variables (`.env.example`)

- `APP_URL` — your Render HTTPS URL (e.g., `https://your-service.onrender.com`)
- `TOKEN_ENCRYPTION_KEY` — 32-byte random base64 or 64-char hex string
- `MCP_STATE_SECRET` — random string (16+ chars) for signing CSRF state
- `FIREBASE_PROJECT_ID` — your Firebase project ID
- `FIREBASE_SERVICE_ACCOUNT_JSON` — Firebase Admin service account JSON (single line) for verifying Android ID tokens on Render
- `GITHUB_CLIENT_ID` & `GITHUB_CLIENT_SECRET` — from your GitHub OAuth App (`https://github.com/settings/applications/new`) with callback URL `https://<your-render-url>/api/mcp/github/callback`
- `SUPABASE_URL` & `SUPABASE_SERVICE_ROLE_KEY` — after running `schema.sql` in Supabase SQL Editor

## Connect to Android App

In AI Studio **Secrets**, set `MCP_OAUTH_BACKEND_URL` to your Render HTTPS URL (`https://<your-render-url>`).
