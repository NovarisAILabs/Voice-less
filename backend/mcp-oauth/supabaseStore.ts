import { createClient, type SupabaseClient } from "@supabase/supabase-js";
import type { McpConnectionDbRow, McpConnectionStore } from "./oauthProvider.js";

const TABLE = "user_mcp_connections";

export function createSupabaseConnectionStore(): McpConnectionStore {
  let client: SupabaseClient | null = null;

  function getClient(): SupabaseClient {
    if (!client) {
      const url = process.env.SUPABASE_URL?.trim() ?? "";
      const serviceKey = process.env.SUPABASE_SERVICE_ROLE_KEY?.trim() ?? "";
      if (!url || !serviceKey) {
        throw new Error("SUPABASE_URL and SUPABASE_SERVICE_ROLE_KEY must be configured.");
      }
      client = createClient(url, serviceKey, {
        auth: {
          autoRefreshToken: false,
          persistSession: false,
        },
      });
    }
    return client;
  }

  return {
    async getRow(userId: string, provider: string): Promise<McpConnectionDbRow | null> {
      const { data, error } = await getClient()
        .from(TABLE)
        .select(
          "user_id, provider, client_info, tokens_encrypted, code_verifier_encrypted, oauth_state_nonce, state_expires_at"
        )
        .eq("user_id", userId)
        .eq("provider", provider)
        .maybeSingle();
      if (error) {
        throw new Error(`Database read failed: ${error.message}`);
      }
      return (data as McpConnectionDbRow | null) ?? null;
    },

    async upsertRow(row: Partial<McpConnectionDbRow> & { user_id: string; provider: string }): Promise<void> {
      const payload = {
        ...row,
        updated_at: new Date().toISOString(),
      };
      const { error } = await getClient()
        .from(TABLE)
        .upsert(payload, { onConflict: "user_id,provider" });
      if (error) {
        throw new Error(`Database write failed: ${error.message}`);
      }
    },

    async deleteRow(userId: string, provider: string): Promise<void> {
      const { error } = await getClient()
        .from(TABLE)
        .delete()
        .eq("user_id", userId)
        .eq("provider", provider);
      if (error) {
        throw new Error(`Database delete failed: ${error.message}`);
      }
    },
  };
}
