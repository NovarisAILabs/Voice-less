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

The helper script downloads the official assets, uploads them to R2, calculates SHA-256 and exact byte sizes, and registers those real values in D1:
```sh
chmod +x ./upload-model.sh
./upload-model.sh
```

The script requires Wrangler to be authenticated to the intended Cloudflare account. It does not embed credentials.

The manifest becomes available at:
`https://<worker-subdomain>.workers.dev/v1/voice/kokoro-en-v0_19/manifest`

Configure the Android build with that exact URL using either an environment variable or Gradle property:
`AURORA_VOICE_MODEL_MANIFEST_URL=https://<worker-subdomain>.workers.dev/v1/voice/kokoro-en-v0_19/manifest`

or build with `-PAURORA_VOICE_MODEL_MANIFEST_URL=https://<worker-subdomain>.workers.dev/v1/voice/kokoro-en-v0_19/manifest`. If it is blank, the app retains the upstream official model download fallback.

The Worker supports HTTP byte ranges (206/Content-Range), so interrupted Android downloads can resume. R2 stores the binary objects; D1 stores only metadata. Public model assets do not require user API keys. The bucket is private: access is mediated by the Worker.

## Cost and ownership notes

R2 and D1 are Cloudflare services with plan limits and possible charges beyond included allowances. This setup does not create a paid voice inference API, but hosting and bandwidth are not guaranteed to remain free. Check the Cloudflare account's current pricing and usage before enabling public distribution.
