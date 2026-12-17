# AURORA Kokoro model hosting (Hugging Face Hub)

AURORA downloads the official Sherpa-ONNX Kokoro English v0.19 package from a public Hugging Face model repository. The Android app verifies the manifest's exact byte lengths and SHA-256 hashes before extracting the assets. Speech inference then runs locally on the device; no hosted speech API is called.

## Hosting and cost notes

- Model files and the generated manifest are stored in a public Hugging Face model repository.
- This does not require Cloudflare R2, a D1 database, a Worker, or Cloudflare billing.
- The app downloads anonymously over HTTPS; the Hugging Face write token is used only by GitHub Actions during publishing.
- Hugging Face storage and bandwidth have account limits and fair-use rules. This is not an unlimited or guaranteed zero-cost CDN.
- The model is a one-time download per device. After installation, synthesis works offline.

## Publish from an Android phone using GitHub Actions

1. Open the `NovarisAILabs/Voice-less` GitHub repository.
2. Go to **Settings → Secrets and variables → Actions → New repository secret**.
3. Create a secret named exactly `HF_TOKEN` and paste your Hugging Face **write** token into GitHub's secret field. Never put the token in source code or chat.
4. Ensure the Hugging Face account/token can create a **public model repository** in the target namespace.
5. Open **Actions → Publish Kokoro model to Hugging Face** and run the workflow if the manual action is available. The feature-branch workflow also runs on a push to `feat/aurora-22-feature-suite`; if it reports that the secret is missing, add the secret and rerun that workflow.
6. The default target is `AuroraFoundation/aurora-voice-model`. If that namespace is not yours or the token cannot create repositories there, set the workflow's `HF_REPO_ID` input to a public model repository you control when manually dispatching it.

The publisher downloads the official upstream archive and lexicon, calculates their actual byte sizes and SHA-256 checksums, uploads both assets, and publishes the manifest last. A manifest is not published before both model assets are uploaded.

## Android behavior

- Model preparation is explicit: the app downloads only when `prepareKokoroVoiceModel()` is called.
- Downloads stream to disk, support HTTP Range resume where the host allows it, and verify byte length and SHA-256 when manifest metadata is available.
- Only the required model files are extracted.
- Keep approximately 700 MB of free internal storage during installation for the archive, extracted model and working space.
- If the Hugging Face manifest/assets are unavailable, the engine can fall back to the official Sherpa-ONNX GitHub release URLs.
- The app does not embed or transmit the Hugging Face write token.

## Repository layout

The publisher is `scripts/publish_kokoro_to_huggingface.py`; the workflow is `.github/workflows/publish-kokoro-huggingface.yml`.
