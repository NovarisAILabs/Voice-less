-- Per-user MCP OAuth connection storage for Node.js / Supabase companion backend.
-- Uses text user_id so Firebase Auth UIDs are stored cleanly without UUID cast errors.
create table if not exists public.user_mcp_connections (
  id uuid primary key default gen_random_uuid(),
  user_id text not null check (user_id ~ '^[A-Za-z0-9_-]{1,128}$'),
  provider text not null check (provider ~ '^[a-z0-9_-]{1,64}$'),
  client_info jsonb,
  tokens_encrypted text, -- AES-256-GCM envelope: v1:<iv_b64>:<tag_b64>:<cipher_b64>
  code_verifier_encrypted text,
  oauth_state_nonce text,
  state_expires_at timestamptz,
  updated_at timestamptz not null default now(),
  unique (user_id, provider)
);

alter table public.user_mcp_connections enable row level security;

-- Service role key on the backend manages all rows exclusively; direct anon/client access is denied.
create index if not exists idx_user_mcp_connections_user_provider
  on public.user_mcp_connections (user_id, provider);
