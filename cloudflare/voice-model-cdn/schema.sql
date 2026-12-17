CREATE TABLE IF NOT EXISTS voice_models (
  model_id TEXT PRIMARY KEY,
  version TEXT NOT NULL,
  archive_key TEXT NOT NULL,
  archive_bytes INTEGER NOT NULL,
  archive_sha256 TEXT NOT NULL,
  lexicon_key TEXT NOT NULL,
  lexicon_bytes INTEGER NOT NULL,
  lexicon_sha256 TEXT NOT NULL,
  enabled INTEGER NOT NULL DEFAULT 1,
  updated_at TEXT NOT NULL DEFAULT CURRENT_TIMESTAMP
);

INSERT OR IGNORE INTO voice_models (
  model_id, version, archive_key, archive_bytes, archive_sha256,
  lexicon_key, lexicon_bytes, lexicon_sha256, enabled
) VALUES (
  'kokoro-en-v0_19', '0.19',
  'kokoro/kokoro-en-v0_19.tar.bz2', 0, '', 
  'kokoro/lexicon-en-us.txt', 0, '', 1
);
