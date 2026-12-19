import crypto from "node:crypto";
import { Client } from "@modelcontextprotocol/sdk/client/index.js";
import { StreamableHTTPClientTransport } from "@modelcontextprotocol/sdk/client/streamableHttp.js";
import type { Request, Response, Router } from "express";
import {
  OFFICIAL_MCP_REGISTRY,
  UserDbOAuthProvider,
  type McpConnectionStore,
} from "./oauthProvider.js";
import { decryptSecret, encryptSecret, signOAuthState, verifyOAuthState } from "./tokenCrypto.js";

const STATE_TTL_MS = 10 * 60 * 1000;
const ALLOWED_PROXY_METHODS = new Set(["tools/list", "tools/call"]);

function getRequiredEnv(name: string): string {
  const val = process.env[name]?.trim() ?? "";
  if (!val) throw new Error(`Missing required environment variable: ${name}`);
  return val;
}

function getSafeAuthUrl(req: Request, res: Response, err: unknown) {
  const msg = err instanceof Error ? err.message : "Unauthorized";
  const status = msg.toLowerCase().includes("token") || msg.toLowerCase().includes("bearer") ? 401 : 500;
  return res.status(status).json({ error: msg });
}

/**
 * Mounts zero-credential backend OAuth + MCP proxy endpoints:
 *   POST   /api/mcp/connect                (Firebase Auth verified)
 *   GET    /api/mcp/oauth/callback         (Signed state + single-use nonce)
 *   POST   /api/mcp/github/connect         (Firebase Auth verified; uses GITHUB_CLIENT_ID)
 *   GET    /api/mcp/github/callback        (Uses GITHUB_CLIENT_SECRET; redirects without tokens)
 *   GET    /api/mcp/connections/status     (Firebase Auth verified; non-secret status only)
 *   POST   /api/mcp/proxy                  (Firebase Auth verified; tools/list & tools/call proxy)
 *   DELETE /api/mcp/connections/:provider  (Firebase Auth verified; deletes encrypted user token)
 */
export function registerMcpOAuthRoutes(
  router: Router,
  db: McpConnectionStore,
  requireAuthUserId: (req: Request) => Promise<string>
) {
  router.post("/api/mcp/connect", async (req: Request, res: Response) => {
    try {
      const userId = await requireAuthUserId(req);
      const provider = String(req.body?.provider ?? "").trim().toLowerCase();
      const endpointUrl = OFFICIAL_MCP_REGISTRY[provider];
      if (!endpointUrl) {
        return res.status(400).json({ error: "Unsupported MCP provider." });
      }
      const appUrl = getRequiredEnv("APP_URL");
      const nonce = crypto.randomBytes(16).toString("base64url");
      await db.upsertRow({
        user_id: userId,
        provider,
        oauth_state_nonce: nonce,
        state_expires_at: new Date(Date.now() + STATE_TTL_MS).toISOString(),
      });

      let redirectUrl: string | null = null;
      const authProvider = new UserDbOAuthProvider(db, userId, provider, appUrl, (authUrl) => {
        const parsed = new URL(authUrl);
        parsed.searchParams.set(
          "state",
          signOAuthState({ uid: userId, provider, nonce, exp: Date.now() + STATE_TTL_MS })
        );
        redirectUrl = parsed.toString();
      });

      const transport = new StreamableHTTPClientTransport(new URL(endpointUrl), { authProvider });
      const client = new Client({ name: "aurora-jarvis-backend", version: "1.0.0" });
      try {
        await client.connect(transport);
        const tools = await client.listTools();
        return res.json({ status: "connected", provider, toolsCount: tools.tools.length });
      } catch {
        if (redirectUrl) {
          return res.json({ status: "oauth_required", provider, authorizationUrl: redirectUrl });
        }
        throw new Error("MCP endpoint did not return an OAuth authorization URL.");
      } finally {
        await client.close().catch(() => {});
      }
    } catch (err) {
      return getSafeAuthUrl(req, res, err);
    }
  });

  router.get("/api/mcp/oauth/callback", async (req: Request, res: Response) => {
    try {
      const code = String(req.query.code ?? "").trim();
      const rawState = String(req.query.state ?? "").trim();
      if (!code || !rawState) {
        return res.status(400).send("Missing code or state parameter.");
      }

      const verified = verifyOAuthState(rawState);
      const endpointUrl = OFFICIAL_MCP_REGISTRY[verified.provider];
      if (!endpointUrl) {
        return res.status(400).send("Unknown MCP provider.");
      }

      const row = await db.getRow(verified.uid, verified.provider);
      if (
        !row?.oauth_state_nonce ||
        !row.state_expires_at ||
        Date.now() > Date.parse(row.state_expires_at)
      ) {
        return res.status(400).send("OAuth session expired or already used.");
      }
      const nonceA = Buffer.from(verified.nonce, "utf8");
      const nonceB = Buffer.from(row.oauth_state_nonce, "utf8");
      if (nonceA.length !== nonceB.length || !crypto.timingSafeEqual(nonceA, nonceB)) {
        return res.status(403).send("OAuth nonce mismatch.");
      }

      // Consume single-use nonce before exchanging authorization code
      await db.upsertRow({
        user_id: verified.uid,
        provider: verified.provider,
        oauth_state_nonce: null,
        state_expires_at: null,
      });

      const appUrl = getRequiredEnv("APP_URL");
      const authProvider = new UserDbOAuthProvider(
        db,
        verified.uid,
        verified.provider,
        appUrl,
        () => {}
      );
      const transport = new StreamableHTTPClientTransport(new URL(endpointUrl), { authProvider });
      await transport.finishAuth(code);

      return res.redirect(`aurora://mcp-oauth/callback?provider=${encodeURIComponent(verified.provider)}&status=connected`);
    } catch (err) {
      return res.status(400).send(err instanceof Error ? err.message : "OAuth callback failed.");
    }
  });

  router.post("/api/mcp/github/connect", async (req: Request, res: Response) => {
    try {
      const userId = await requireAuthUserId(req);
      const clientId = getRequiredEnv("GITHUB_CLIENT_ID");
      const appUrl = getRequiredEnv("APP_URL").replace(/\/$/, "");
      const nonce = crypto.randomBytes(16).toString("base64url");
      await db.upsertRow({
        user_id: userId,
        provider: "github",
        oauth_state_nonce: nonce,
        state_expires_at: new Date(Date.now() + STATE_TTL_MS).toISOString(),
      });
      const state = signOAuthState({ uid: userId, provider: "github", nonce, exp: Date.now() + STATE_TTL_MS });
      const authUrl = new URL("https://github.com/login/oauth/authorize");
      authUrl.searchParams.set("client_id", clientId);
      authUrl.searchParams.set("redirect_uri", `${appUrl}/api/mcp/github/callback`);
      authUrl.searchParams.set("scope", "repo read:org read:user");
      authUrl.searchParams.set("state", state);
      return res.json({ status: "oauth_required", provider: "github", authorizationUrl: authUrl.toString() });
    } catch (err) {
      return getSafeAuthUrl(req, res, err);
    }
  });

  router.get("/api/mcp/github/callback", async (req: Request, res: Response) => {
    try {
      const code = String(req.query.code ?? "").trim();
      const rawState = String(req.query.state ?? "").trim();
      if (!code || !rawState) {
        return res.redirect("aurora://mcp-oauth/callback?provider=github&error=missing_code");
      }

      const verified = verifyOAuthState(rawState);
      if (verified.provider !== "github") {
        return res.redirect("aurora://mcp-oauth/callback?provider=github&error=invalid_provider");
      }
      const row = await db.getRow(verified.uid, "github");
      if (!row?.oauth_state_nonce || !row.state_expires_at || Date.now() > Date.parse(row.state_expires_at)) {
        return res.redirect("aurora://mcp-oauth/callback?provider=github&error=session_expired");
      }
      const nonceA = Buffer.from(verified.nonce, "utf8");
      const nonceB = Buffer.from(row.oauth_state_nonce, "utf8");
      if (nonceA.length !== nonceB.length || !crypto.timingSafeEqual(nonceA, nonceB)) {
        return res.redirect("aurora://mcp-oauth/callback?provider=github&error=state_mismatch");
      }

      // Consume single-use nonce before exchanging authorization code
      await db.upsertRow({
        user_id: verified.uid,
        provider: "github",
        oauth_state_nonce: null,
        state_expires_at: null,
      });

      const tokenResp = await fetch("https://github.com/login/oauth/access_token", {
        method: "POST",
        headers: { Accept: "application/json", "Content-Type": "application/json" },
        body: JSON.stringify({
          client_id: getRequiredEnv("GITHUB_CLIENT_ID"),
          client_secret: getRequiredEnv("GITHUB_CLIENT_SECRET"),
          code,
          redirect_uri: `${getRequiredEnv("APP_URL").replace(/\/$/, "")}/api/mcp/github/callback`,
        }),
      });
      const tokenJson = (await tokenResp.json()) as {
        access_token?: string;
        token_type?: string;
        scope?: string;
        error_description?: string;
      };
      if (!tokenResp.ok || !tokenJson.access_token) {
        return res.redirect("aurora://mcp-oauth/callback?provider=github&error=token_exchange_failed");
      }

      await db.upsertRow({
        user_id: verified.uid,
        provider: "github",
        tokens_encrypted: encryptSecret(
          JSON.stringify({
            access_token: tokenJson.access_token,
            token_type: tokenJson.token_type ?? "bearer",
            scope: tokenJson.scope ?? "",
          })
        ),
        oauth_state_nonce: null,
        state_expires_at: null,
      });

      return res.redirect("aurora://mcp-oauth/callback?provider=github&status=connected");
    } catch {
      return res.redirect("aurora://mcp-oauth/callback?provider=github&error=oauth_callback_failed");
    }
  });

  router.get("/api/mcp/connections/status", async (req: Request, res: Response) => {
    try {
      const userId = await requireAuthUserId(req);
      const providers = Object.keys(OFFICIAL_MCP_REGISTRY);
      const connections = await Promise.all(
        providers.map(async (provider) => {
          const row = await db.getRow(userId, provider);
          return { provider, connected: Boolean(row?.tokens_encrypted) };
        })
      );
      return res.json({ connections });
    } catch (err) {
      return getSafeAuthUrl(req, res, err);
    }
  });

  router.post("/api/mcp/proxy", async (req: Request, res: Response) => {
    try {
      const userId = await requireAuthUserId(req);
      const provider = String(req.body?.provider ?? "").trim().toLowerCase();
      const method = String(req.body?.method ?? "").trim();
      const params = (req.body?.params && typeof req.body.params === "object") ? req.body.params : {};

      const endpointUrl = OFFICIAL_MCP_REGISTRY[provider];
      if (!endpointUrl) {
        return res.status(400).json({ error: "Unsupported MCP provider." });
      }
      if (!ALLOWED_PROXY_METHODS.has(method)) {
        return res.status(400).json({ error: "Method not permitted through proxy." });
      }

      const row = await db.getRow(userId, provider);
      if (!row?.tokens_encrypted) {
        return res.status(401).json({ error: `Not signed in to ${provider}.` });
      }

      const tokenObj = JSON.parse(decryptSecret(row.tokens_encrypted)) as {
        access_token?: string;
        token_type?: string;
      };
      if (!tokenObj.access_token) {
        return res.status(401).json({ error: `Stored credentials missing for ${provider}.` });
      }

      const mcpResp = await fetch(endpointUrl, {
        method: "POST",
        headers: {
          "Content-Type": "application/json",
          Accept: "application/json, text/event-stream",
          Authorization: `Bearer ${tokenObj.access_token}`,
        },
        body: JSON.stringify({
          jsonrpc: "2.0",
          id: 1,
          method,
          params,
        }),
      });

      if (mcpResp.status === 401 || mcpResp.status === 403) {
        return res.status(401).json({ error: `${provider} authorization expired. Please sign in again.` });
      }
      if (!mcpResp.ok) {
        return res.status(502).json({ error: `${provider} MCP returned HTTP ${mcpResp.status}.` });
      }

      const raw = (await mcpResp.text()).trim();
      const jsonText = raw.startsWith("{")
        ? raw
        : raw
            .split("\n")
            .map((l) => l.trim())
            .filter((l) => l.startsWith("data:"))
            .pop()
            ?.slice(5)
            .trim() ?? "{}";
      const parsed = JSON.parse(jsonText) as Record<string, unknown>;
      return res.json(parsed);
    } catch (err) {
      return getSafeAuthUrl(req, res, err);
    }
  });

  router.delete("/api/mcp/connections/:provider", async (req: Request, res: Response) => {
    try {
      const userId = await requireAuthUserId(req);
      const provider = String(req.params.provider ?? "").trim().toLowerCase();
      if (!OFFICIAL_MCP_REGISTRY[provider]) {
        return res.status(400).json({ error: "Unsupported MCP provider." });
      }
      await db.deleteRow(userId, provider);
      return res.json({ status: "disconnected", provider });
    } catch (err) {
      return getSafeAuthUrl(req, res, err);
    }
  });
}
