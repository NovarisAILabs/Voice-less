import { getAdminFirestore } from "./firebaseAuth.js";
import type { McpConnectionDbRow, McpConnectionStore } from "./oauthProvider.js";

const USERS_COLLECTION = "users";
const CONNECTIONS_SUBCOLLECTION = "mcp_connections";

function validateSegment(value: string, label: string): string {
  const clean = value.trim();
  if (!clean || clean.includes("/") || clean.length > 128) {
    throw new Error(`Invalid Firestore ${label} segment.`);
  }
  return clean;
}

function getConnectionDoc(userId: string, provider: string) {
  const safeUid = validateSegment(userId, "userId");
  const safeProvider = validateSegment(provider, "provider");
  return getAdminFirestore()
    .collection(USERS_COLLECTION)
    .doc(safeUid)
    .collection(CONNECTIONS_SUBCOLLECTION)
    .doc(safeProvider);
}

/**
 * Stores AES-256-GCM encrypted OAuth credentials, PKCE verifiers, and single-use
 * CSRF nonces in Firestore at `users/{uid}/mcp_connections/{provider}`.
 * Direct client access to this collection is denied by firestore.rules so only
 * the server-side Firebase Admin SDK can read or write token documents.
 */
export function createFirestoreConnectionStore(): McpConnectionStore {
  return {
    async getRow(userId: string, provider: string): Promise<McpConnectionDbRow | null> {
      const snap = await getConnectionDoc(userId, provider).get();
      if (!snap.exists) {
        return null;
      }
      const data = snap.data() as Partial<McpConnectionDbRow> | undefined;
      if (!data) {
        return null;
      }
      return {
        user_id: data.user_id ?? userId,
        provider: data.provider ?? provider,
        client_info: data.client_info ?? null,
        tokens_encrypted: data.tokens_encrypted ?? null,
        code_verifier_encrypted: data.code_verifier_encrypted ?? null,
        oauth_state_nonce: data.oauth_state_nonce ?? null,
        state_expires_at: data.state_expires_at ?? null,
      };
    },

    async upsertRow(row: Partial<McpConnectionDbRow> & { user_id: string; provider: string }): Promise<void> {
      const payload: Record<string, unknown> = {
        user_id: row.user_id,
        provider: row.provider,
        updated_at: new Date().toISOString(),
      };
      if (row.client_info !== undefined) {
        payload.client_info = row.client_info;
      }
      if (row.tokens_encrypted !== undefined) {
        payload.tokens_encrypted = row.tokens_encrypted;
      }
      if (row.code_verifier_encrypted !== undefined) {
        payload.code_verifier_encrypted = row.code_verifier_encrypted;
      }
      if (row.oauth_state_nonce !== undefined) {
        payload.oauth_state_nonce = row.oauth_state_nonce;
      }
      if (row.state_expires_at !== undefined) {
        payload.state_expires_at = row.state_expires_at;
      }

      await getConnectionDoc(row.user_id, row.provider).set(payload, { merge: true });
    },

    async deleteRow(userId: string, provider: string): Promise<void> {
      await getConnectionDoc(userId, provider).delete();
    },
  };
}
