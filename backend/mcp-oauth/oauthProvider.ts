import type { OAuthClientProvider } from "@modelcontextprotocol/sdk/client/auth.js";
import type { OAuthClientInformation, OAuthClientMetadata, OAuthTokens } from "@modelcontextprotocol/sdk/shared/auth.js";
import { decryptSecret, encryptSecret } from "./tokenCrypto.js";

export const OFFICIAL_MCP_REGISTRY: Record<string, string> = {
  notion: "https://mcp.notion.com/mcp",
  linear: "https://mcp.linear.app/mcp",
  vercel: "https://mcp.vercel.com/mcp",
  supabase: "https://mcp.supabase.com/mcp",
  cloudflare: "https://mcp.cloudflare.com/mcp",
  cloudflare_docs: "https://docs.mcp.cloudflare.com/mcp",
  context7: "https://mcp.context7.com/mcp",
  github: "https://api.githubcopilot.com/mcp/",
};

export interface McpConnectionDbRow {
  user_id: string;
  provider: string;
  client_info: OAuthClientInformation | null;
  tokens_encrypted: string | null;
  code_verifier_encrypted: string | null;
  oauth_state_nonce: string | null;
  state_expires_at: string | null;
}

export interface McpConnectionStore {
  getRow(userId: string, provider: string): Promise<McpConnectionDbRow | null>;
  upsertRow(row: Partial<McpConnectionDbRow> & { user_id: string; provider: string }): Promise<void>;
  deleteRow(userId: string, provider: string): Promise<void>;
}

export class UserDbOAuthProvider implements OAuthClientProvider {
  constructor(
    private readonly db: McpConnectionStore,
    private readonly userId: string,
    private readonly provider: string,
    private readonly appUrl: string,
    private readonly onRedirect: (authorizationUrl: string) => void
  ) {}

  get redirectUrl(): string {
    return `${this.appUrl.replace(/\/$/, "")}/api/mcp/oauth/callback`;
  }

  get clientMetadata(): OAuthClientMetadata {
    return {
      client_name: "AURORA / Jarvis AI",
      redirect_uris: [this.redirectUrl],
      grant_types: ["authorization_code", "refresh_token"],
      response_types: ["code"],
      token_endpoint_auth_method: "none",
    };
  }

  async clientInformation(): Promise<OAuthClientInformation | undefined> {
    const row = await this.db.getRow(this.userId, this.provider);
    return row?.client_info ?? undefined;
  }

  async saveClientInformation(info: OAuthClientInformation): Promise<void> {
    await this.db.upsertRow({
      user_id: this.userId,
      provider: this.provider,
      client_info: info,
    });
  }

  async tokens(): Promise<OAuthTokens | undefined> {
    const row = await this.db.getRow(this.userId, this.provider);
    if (!row?.tokens_encrypted) return undefined;
    return JSON.parse(decryptSecret(row.tokens_encrypted)) as OAuthTokens;
  }

  async saveTokens(tokens: OAuthTokens): Promise<void> {
    await this.db.upsertRow({
      user_id: this.userId,
      provider: this.provider,
      tokens_encrypted: encryptSecret(JSON.stringify(tokens)),
      code_verifier_encrypted: null,
      oauth_state_nonce: null,
      state_expires_at: null,
    });
  }

  async codeVerifier(): Promise<string> {
    const row = await this.db.getRow(this.userId, this.provider);
    if (!row?.code_verifier_encrypted) {
      throw new Error("Missing PKCE code_verifier for OAuth callback.");
    }
    return decryptSecret(row.code_verifier_encrypted);
  }

  async saveCodeVerifier(verifier: string): Promise<void> {
    await this.db.upsertRow({
      user_id: this.userId,
      provider: this.provider,
      code_verifier_encrypted: encryptSecret(verifier),
    });
  }

  redirectToAuthorization(authorizationUrl: URL): void {
    this.onRedirect(authorizationUrl.toString());
  }
}
