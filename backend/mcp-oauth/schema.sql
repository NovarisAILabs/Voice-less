-- Per-user MCP OAuth connection storage for optional Node.js / Supabase companion backend.
create table if not exists public.user_mcp_connections (
  id uuid primary key default gen_random_uuid(),
  user_id uuid not null references auth.users(id) on delete cascade,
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

-- Users may only inspect non-secret connection status rows; backend service role writes encrypted tokens.
create policy "Users can view own MCP connections"
  on public.user_mcp_connections for select
  using (auth.uid() = user_id);

create policy "Users can delete own MCP connections"
  on public.user_mcp_connections for delete
  using (auth.uid() = user_id);

create index if not exists idx_user_mcp_connections_user_provider
  on public.user_mcp_connections (user_id, provider);
