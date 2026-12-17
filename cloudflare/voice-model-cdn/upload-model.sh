#!/usr/bin/env bash
set -euo pipefail

BUCKET="aurora-voice-models"
DATABASE="aurora-voice-models"
WORKDIR="${TMPDIR:-/tmp}/aurora-kokoro-v0_19"
mkdir -p "$WORKDIR"

ARCHIVE="$WORKDIR/kokoro-en-v0_19.tar.bz2"
LEXICON="$WORKDIR/lexicon-en-us.txt"
ARCHIVE_URL="https://github.com/k2-fsa/sherpa-onnx/releases/download/tts-models/kokoro-en-v0_19.tar.bz2"
LEXICON_URL="https://github.com/k2-fsa/sherpa-onnx/releases/download/tts-models/lexicon-en-us.txt"

command -v curl >/dev/null || { echo "curl is required"; exit 1; }
command -v sha256sum >/dev/null || { echo "sha256sum is required"; exit 1; }
command -v npx >/dev/null || { echo "Node.js/npm (for Wrangler) is required"; exit 1; }

echo "Downloading official Kokoro English v0.19 model archive..."
curl --fail --location --retry 3 --retry-delay 2 "$ARCHIVE_URL" -o "$ARCHIVE"
echo "Downloading official Kokoro English lexicon..."
curl --fail --location --retry 3 --retry-delay 2 "$LEXICON_URL" -o "$LEXICON"

ARCHIVE_BYTES="$(wc -c < "$ARCHIVE" | tr -d ' ')"
LEXICON_BYTES="$(wc -c < "$LEXICON" | tr -d ' ')"
ARCHIVE_SHA="$(sha256sum "$ARCHIVE" | awk '{print $1}')"
LEXICON_SHA="$(sha256sum "$LEXICON" | awk '{print $1}')"

echo "Uploading model assets to private R2 bucket..."
npx wrangler r2 object put "$BUCKET/kokoro/kokoro-en-v0_19.tar.bz2" --file="$ARCHIVE"
npx wrangler r2 object put "$BUCKET/kokoro/lexicon-en-us.txt" --file="$LEXICON"

echo "Registering verified metadata in D1..."
SQL="UPDATE voice_models SET archive_bytes=$ARCHIVE_BYTES, archive_sha256='$ARCHIVE_SHA', lexicon_bytes=$LEXICON_BYTES, lexicon_sha256='$LEXICON_SHA', updated_at=CURRENT_TIMESTAMP WHERE model_id='kokoro-en-v0_19';"
npx wrangler d1 execute "$DATABASE" --remote --command "$SQL"

echo
echo "Upload complete."
echo "Archive: $ARCHIVE_BYTES bytes / SHA-256 $ARCHIVE_SHA"
echo "Lexicon: $LEXICON_BYTES bytes / SHA-256 $LEXICON_SHA"
echo "Next: deploy the Worker and set AURORA_VOICE_MODEL_MANIFEST_URL in the Android build."
