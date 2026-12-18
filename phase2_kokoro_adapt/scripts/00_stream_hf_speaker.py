#!/usr/bin/env python3
"""Stream one selected speaker from a Hugging Face audio dataset into a local staging folder.

This downloads only matching utterances as the stream is iterated; it does not
download or commit the complete corpus. Dataset column names and config are
explicit because community dataset schemas vary.
"""
import argparse
import csv
import json
import re
from pathlib import Path

def safe_id(value):
    value = re.sub(r"[^A-Za-z0-9_.-]+", "_", str(value)).strip("._")
    return value[:100] or "utterance"

def audio_sample_rate(audio):
    """Return a valid positive sample rate or fail with a useful message."""
    try:
        rate = int(audio.get("sampling_rate") or 0)
    except (TypeError, ValueError):
        rate = 0
    if rate <= 0:
        raise ValueError("Decoded audio is missing a valid positive sampling_rate")
    return rate

def main():
    p = argparse.ArgumentParser(description=__doc__)
    p.add_argument("--dataset", required=True, help="Hugging Face dataset ID, e.g. org/name")
    p.add_argument("--config", default=None, help="Dataset config/subset, if required")
    p.add_argument("--split", default="train")
    p.add_argument("--speaker-id", required=True, help="Exact speaker value to retain")
    p.add_argument("--speaker-column", default="speaker_id")
    p.add_argument("--audio-column", default="audio")
    p.add_argument("--text-column", default="text")
    p.add_argument("--id-column", default=None, help="Optional stable utterance ID column")
    p.add_argument("--limit", type=int, default=500, help="Maximum matching utterances to stage")
    p.add_argument("--output-dir", default="phase2_kokoro_adapt/raw/hf_staged")
    p.add_argument("--license", required=True, help="License label from dataset documentation")
    p.add_argument("--source-url", default="", help="Dataset card or license URL")
    p.add_argument("--reviewer", required=True, help="Human reviewer who approved this source")
    p.add_argument("--permission-confirmed", action="store_true",
                   help="Explicitly confirm the dataset/license permission review")
    p.add_argument("--max-scan", type=int, default=200000,
                   help="Safety cap on streamed records inspected")
    a = p.parse_args()

    if not a.permission_confirmed:
        raise SystemExit("Refusing to stage audio until --permission-confirmed is supplied after human license review.")
    if a.limit < 1 or a.max_scan < 1:
        raise SystemExit("--limit and --max-scan must be positive.")
    if not a.source_url.strip():
        raise SystemExit("--source-url is required for provenance.")
    try:
        from datasets import load_dataset, Audio
    except ImportError as exc:
        raise SystemExit("Install optional dependency: pip install 'datasets[audio]>=3.3'") from exc

    kwargs = {"path": a.dataset, "split": a.split, "streaming": True}
    if a.config:
        kwargs["name"] = a.config
    stream = load_dataset(**kwargs)
    # Decode lazily. Dataset audio can be stored at different source rates.
    try:
        stream = stream.cast_column(a.audio_column, Audio(decode=True))
    except Exception as exc:
        raise SystemExit(f"Could not configure audio column {a.audio_column!r}: {exc}") from exc

    out = Path(a.output_dir)
    out.mkdir(parents=True, exist_ok=True)
    manifest = out / "source_manifest.csv"
    fields = ["utterance_id", "audio_path", "text", "speaker_id", "license",
              "source_url", "permission_confirmed", "reviewer", "recording_notes"]
    written = 0
    scanned = 0
    seen = set()
    with manifest.open("w", encoding="utf-8", newline="") as f:
        writer = csv.DictWriter(f, fieldnames=fields)
        writer.writeheader()
        for row in stream:
            scanned += 1
            if scanned > a.max_scan:
                break
            if str(row.get(a.speaker_column, "")).strip() != a.speaker_id:
                continue
            text = str(row.get(a.text_column, "") or "").strip()
            audio = row.get(a.audio_column)
            if not text or not isinstance(audio, dict) or audio.get("array") is None:
                continue
            import numpy as np
            import soundfile as sf
            array = np.asarray(audio["array"])
            if array.ndim == 2:
                # Datasets commonly provide [channels, samples], but tolerate [samples, channels].
                if array.shape[0] <= 8:
                    array = array.mean(axis=0)
                else:
                    array = array.mean(axis=1)
            if array.ndim != 1 or not array.size:
                continue
            original_id = row.get(a.id_column) if a.id_column else None
            uid = safe_id(original_id if original_id is not None else f"{a.speaker_id}_{written:07d}")
            if uid in seen:
                uid = f"{uid}_{written:05d}"
            seen.add(uid)
            target = out / f"{uid}.wav"
            try:
                sample_rate = audio_sample_rate(audio)
            except ValueError as exc:
                raise SystemExit(f"Invalid audio for utterance {uid!r}: {exc}") from exc
            sf.write(str(target), array, sample_rate, subtype="PCM_16")
            writer.writerow({
                "utterance_id": uid,
                "audio_path": str(target.resolve()),
                "text": text,
                "speaker_id": a.speaker_id,
                "license": a.license,
                "source_url": a.source_url,
                "permission_confirmed": "true",
                "reviewer": a.reviewer,
                "recording_notes": f"Streamed from {a.dataset} config={a.config or ''} split={a.split}",
            })
            written += 1
            if written >= a.limit:
                break
    if not written:
        manifest.unlink(missing_ok=True)
        raise SystemExit(f"No matching utterances found for speaker {a.speaker_id!r}; scanned {scanned} records. Check dataset schema/columns.")
    summary = {"dataset": a.dataset, "config": a.config, "split": a.split,
               "speaker_id": a.speaker_id, "speaker_column": a.speaker_column,
               "audio_column": a.audio_column, "text_column": a.text_column,
               "scanned_records": min(scanned, a.max_scan), "staged_utterances": written,
               "license": a.license, "source_url": a.source_url,
               "reviewer": a.reviewer,
               "note": "Streaming is sequential; only selected speaker audio is written locally. Verify dataset card and terms independently."}
    (out / "stream_summary.json").write_text(json.dumps(summary, indent=2), encoding="utf-8")
    print(json.dumps(summary, indent=2))

if __name__ == "__main__":
    main()
