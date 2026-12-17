# AURORA Voice Model CDN

This Worker serves the Kokoro model from Cloudflare R2, with version/checksum metadata in D1. The Android app downloads the files as a resumable byte stream; the model is installed locally and inference runs offline.

## One-time Cloudflare setup

1. Create an R2 bucket named `aurora-voice-models`.
2. Create a D1 database named `aurora-voice-models`.
3. Copy its database ID into `wrangler.toml`.
4. Apply the schema: `npx wrangler d1 execute aurora-voice-models --remote --file=./schema.sql`.
5. Deploy this Worker: `npx wrangler deploy`.
6. Upload the official Sherpa-ONNX Kokoro English v0.19 archive and lexicon to the R2 keys below:
   - `kokoro/kokoro-en-v0_19.tar.bz2`
   - `kokoro/lexicon-en-us.txt`

Example upload commands (run from this directory):
```sh
npx wrangler r2 object put aurora-voice-models/kokoro/kokoro-en-v0_19.tar.bz2 --file=/path/to/kokoro-en-v0_19.tar.bz2
npx wrangler r2 object put aurora-voice-models/kokoro/lexicon-en-us.txt --file=/path/to/lexicon-en-us.txt
```

After upload, calculate SHA-256 and exact byte sizes locally, then update the D1 row. Replace the sample values with the actual values; never guess checksums or sizes:
```sql
UPDATE voice_models
SET archive_bytes = <ARCHIVE_BYTES>,
    archive_sha256 = '<64_CHAR_ARCHIVE_SHA256>',
    lexicon_bytes = <LEXICON_BYTES>,
    lexicon_sha256 = '<64_CHAR_LEXICON_SHA256>',
    updated_at = CURRENT_TIMESTAMP
WHERE model_id = 'kokoro-en-v0_19';
```

The manifest becomes available at:
`https://<worker-subdomain>.workers.dev/v1/voice/kokoro-en-v0_19/manifest`

The Worker supports HTTP byte ranges (206/Content-Range), so interrupted Android downloads can resume. R2 stores the binary objects; D1 stores only metadata. Public model assets do not require user API keys. The bucket is private: access is mediated by the Worker.

## Cost and ownership notes

R2 and D1 are Cloudflare services with plan limits and possible charges beyond included allowances. This setup does not create a paid voice inference API, but hosting and bandwidth are not guaranteed to remain free. Check the Cloudflare account's current pricing and usage before enabling public distribution.
