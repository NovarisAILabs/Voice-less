# Companion MCP OAuth Backend (Zero-Credential End-User Sign-In)

Holds your single GitHub OAuth App credentials (`GITHUB_CLIENT_ID`, `GITHUB_CLIENT_SECRET`) on the server, encrypts each user's access token with AES-256-GCM, and proxies GitHub MCP tool calls so **end users only tap "Sign in with GitHub"** inside the Android app.

## 3-Step One-Time Setup

1. **Create a GitHub OAuth App** at `https://github.com/settings/applications/new`
   - Set **Authorization callback URL** to:
     `https://<YOUR_BACKEND_DOMAIN>/api/mcp/github/callback`
2. **Deploy this backend** (Cloud Run, Railway, Render, Fly.io, or Supabase) with the variables in `.env.example`:
   - `APP_URL` — `https://<YOUR_BACKEND_DOMAIN>`
   - `TOKEN_ENCRYPTION_KEY` — 32-byte random base64 or 64-char hex string
   - `MCP_STATE_SECRET` — random string (16+ chars) for signing CSRF state
   - `FIREBASE_PROJECT_ID` — your Firebase project ID (verifies Android user ID tokens)
   - `GITHUB_CLIENT_ID` & `GITHUB_CLIENT_SECRET` — from step 1
   - `SUPABASE_URL` & `SUPABASE_SERVICE_ROLE_KEY` — run `schema.sql` first
3. **Connect the Android app**
   - In AI Studio **Secrets**, set `MCP_OAUTH_BACKEND_URL` to `https://<YOUR_BACKEND_DOMAIN>`.
   - Users now simply tap **Connect & Sign In** on GitHub, approve access in their browser, and return automatically to `aurora://mcp-oauth/callback?provider=github&status=connected` with zero tokens or secrets ever sent to the device.

## Endpoints
- `POST /api/mcp/github/connect` (Firebase Auth verified) — starts GitHub OAuth login.
- `GET /api/mcp/github/callback` — validates signed state + single-use nonce, exchanges code with `GITHUB_CLIENT_SECRET`, stores encrypted token, redirects back to the app without tokens.
- `GET /api/mcp/connections/status` (Firebase Auth verified) — returns non-secret connection status.
- `POST /api/mcp/proxy` (Firebase Auth verified) — proxies allowlisted `tools/list` and `tools/call` calls against official hosted MCP URLs.
- `DELETE /api/mcp/connections/:provider` (Firebase Auth verified) — deletes the user's encrypted credentials.
- `POST /api/mcp/connect` & `GET /api/mcp/oauth/callback` — OAuth 2.1 + DCR flow for Notion, Linear, Vercel, Supabase, and Cloudflare.
