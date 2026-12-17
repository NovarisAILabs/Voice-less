#!/usr/bin/env python3
"""Publish the official Sherpa-ONNX Kokoro English v0.19 assets to a public HF model repo.

Required environment:
  HF_TOKEN   Hugging Face write token (used only by this publishing script)
Optional:
  HF_REPO_ID Target model repo; defaults to AuroraFoundation/aurora-voice-model
"""
from __future__ import annotations

import hashlib
import json
import os
import sys
import tempfile
import urllib.request
from datetime import datetime, timezone
from pathlib import Path

from huggingface_hub import HfApi

REPO_ID = os.environ.get("HF_REPO_ID", "AuroraFoundation/aurora-voice-model").strip()
TOKEN = os.environ.get("HF_TOKEN", "").strip()
WORKDIR = Path(tempfile.gettempdir()) / "aurora-kokoro-en-v0_19"
ARCHIVE_NAME = "kokoro-en-v0_19.tar.bz2"
LEXICON_NAME = "lexicon-en-us.txt"
ASSETS = {
    ARCHIVE_NAME: "https://github.com/k2-fsa/sherpa-onnx/releases/download/tts-models/kokoro-en-v0_19.tar.bz2",
    LEXICON_NAME: "https://github.com/k2-fsa/sherpa-onnx/releases/download/tts-models/lexicon-en-us.txt",
}
MAX_ARCHIVE_BYTES = 420 * 1024 * 1024
MAX_LEXICON_BYTES = 8 * 1024 * 1024


def download_and_hash(url: str, destination: Path, max_bytes: int) -> dict:
    request = urllib.request.Request(url, headers={"User-Agent": "AURORA-Voice-Model-Publisher/1.0"})
    digest = hashlib.sha256()
    total = 0
    with urllib.request.urlopen(request, timeout=60) as response, destination.open("wb") as output:
        while True:
            chunk = response.read(1024 * 1024)
            if not chunk:
                break
            total += len(chunk)
            if total > max_bytes:
                raise RuntimeError(f"Asset exceeded safety limit: {destination.name}")
            digest.update(chunk)
            output.write(chunk)
    if total <= 0:
        raise RuntimeError(f"Empty model asset: {destination.name}")
    return {"bytes": total, "sha256": digest.hexdigest()}


def main() -> int:
    if not TOKEN:
        print("Set HF_TOKEN to a Hugging Face write token. It is not embedded in the app.", file=sys.stderr)
        return 2
    if not REPO_ID or "/" not in REPO_ID:
        print("HF_REPO_ID must be in namespace/repository form.", file=sys.stderr)
        return 2

    WORKDIR.mkdir(parents=True, exist_ok=True)
    metadata = {}
    for name, url in ASSETS.items():
        print(f"Downloading official {name}...")
        metadata[name] = download_and_hash(
            url, WORKDIR / name,
            MAX_ARCHIVE_BYTES if name == ARCHIVE_NAME else MAX_LEXICON_BYTES
        )

    api = HfApi(token=TOKEN)
    try:
        info = api.repo_info(repo_id=REPO_ID, repo_type="model")
    except Exception:
        api.create_repo(repo_id=REPO_ID, repo_type="model", private=False, exist_ok=True)
        info = api.repo_info(repo_id=REPO_ID, repo_type="model")

    if getattr(info, "private", False):
        raise RuntimeError(
            f"{REPO_ID} is private. Make it public in Hugging Face settings so the Android app can download without a token."
        )

    archive = metadata[ARCHIVE_NAME]
    lexicon = metadata[LEXICON_NAME]
    base = f"https://huggingface.co/{REPO_ID}/resolve/main"
    manifest = {
        "schema_version": 1,
        "id": "kokoro-en-v0_19",
        "version": "0.19",
        "source": "k2-fsa/sherpa-onnx official tts-models release",
        "published_at": datetime.now(timezone.utc).isoformat(),
        "archive": {
            "url": f"{base}/{ARCHIVE_NAME}",
            "bytes": archive["bytes"],
            "sha256": archive["sha256"],
        },
        "lexicon": {
            "url": f"{base}/{LEXICON_NAME}",
            "bytes": lexicon["bytes"],
            "sha256": lexicon["sha256"],
        },
    }
    manifest_path = WORKDIR / "aurora-kokoro-manifest.json"
    manifest_path.write_text(json.dumps(manifest, indent=2) + "\n", encoding="utf-8")

    # Publish the manifest last: clients never see metadata pointing at missing assets.
    for name in (ARCHIVE_NAME, LEXICON_NAME):
        print(f"Uploading {name} to {REPO_ID}...")
        api.upload_file(
            path_or_fileobj=str(WORKDIR / name),
            path_in_repo=name,
            repo_id=REPO_ID,
            repo_type="model",
            commit_message=f"Add Kokoro English v0.19 asset: {name}",
        )
    print("Publishing verified manifest...")
    api.upload_file(
        path_or_fileobj=str(manifest_path),
        path_in_repo="aurora-kokoro-manifest.json",
        repo_id=REPO_ID,
        repo_type="model",
        commit_message="Publish AURORA Kokoro model manifest with SHA-256 metadata",
    )

    print("\nPublished successfully.")
    print(f"Manifest URL: {base}/aurora-kokoro-manifest.json")
    print(f"Archive: {archive['bytes']} bytes, SHA-256 {archive['sha256']}")
    print(f"Lexicon: {lexicon['bytes']} bytes, SHA-256 {lexicon['sha256']}")
    print("Keep this repository public for anonymous Android downloads.")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
