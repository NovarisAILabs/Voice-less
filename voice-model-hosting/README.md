# AURORA Kokoro model hosting (Hugging Face Hub)

AURORA downloads the official Sherpa-ONNX Kokoro English v0.19 package from a public Hugging Face model repository. The app verifies byte length and SHA-256 before extracting or using the files. Model inference remains on-device and offline after installation.

## Why this replaces R2/D1

- The model archive, lexicon and generated manifest are stored as files in a Hugging Face model repository.
- No Cloudflare R2 bucket, D1 database, Worker, or Cloudflare billing setup is required.
- The Android app downloads directly from Hugging Face over HTTPS, follows the Hub's CDN redirects, and supports byte-range resume.
- A public model repository lets app installs download without embedding a Hugging Face token. The write token is used only by the publisher script.

Hugging Face free usage is subject to current account storage, bandwidth, and fair-use limits; it is not unlimited or a guaranteed zero-cost CDN. Check the current account limits before distributing to many users.

## Publish the model once

Create/use a Hugging Face account with permission to publish under the target namespace. The default repository is `AuroraFoundation/aurora-voice-model`. The script creates it as public if it does not exist. If the namespace is not accessible to your token, set `HF_REPO_ID` to a public model repo you control.

Install the publisher dependencies:

```bash
python -m pip install -U "huggingface_hub[hf_xet]"
```

Set a Hugging Face write token in your terminal environment (do not commit it):

```bash
export HF_TOKEN="hf_your_write_token"
# Optional: use a different public repository you control
export HF_REPO_ID="AuroraFoundation/aurora-voice-model"
python scripts/publish_kokoro_to_huggingface.py
```

The script downloads the official Sherpa-ONNX release assets, computes their actual sizes and SHA-256 hashes, uploads the archive and lexicon, then publishes the manifest last. It does not upload credentials or put the token in the Android app.

If the target repository already exists but is private, change its visibility to public in Hugging Face settings. AURORA's public app downloads do not send an HF token.

## Android configuration

The app defaults to:

```
https://huggingface.co/AuroraFoundation/aurora-voice-model/resolve/main/aurora-kokoro-manifest.json
```

To use another repository, set `AURORA_VOICE_MODEL_MANIFEST_URL` in the local `.env`, as a Gradle property, or as a build environment variable. The manifest includes direct HTTPS `resolve/main` URLs, exact byte sizes and SHA-256 checksums.

If the Hugging Face manifest or assets are unavailable, the Android engine falls back to the official Sherpa-ONNX GitHub release URLs. It never calls a paid speech inference API.

## Device behavior

- The model is downloaded only when `prepareKokoroVoiceModel()` is explicitly called.
- Downloads stream to disk, resume from a partial file when the host supports HTTP Range, and verify the manifest's size and SHA-256.
- The app extracts only the required model files and runs inference locally.
- Once installed, speech generation works offline.
- Keep at least about 700 MB of free internal storage during installation (archive + extracted model + working space).
