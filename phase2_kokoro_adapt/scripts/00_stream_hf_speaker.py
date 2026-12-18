#!/usr/bin/env python3
"""Stream one selected speaker from a Hugging Face audio dataset into local staging."""
import argparse
import csv
import json
import re
from pathlib import Path

def safe_id(value):
    value = re.sub(r"[^A-Za-z0-9_.-]+", "_", str(value)).strip("._")
    return value[:100] or "utterance"

def extract_waveform_and_sr(audio_obj):
    """Support datasets v4+ TorchCodec AudioDecoder and legacy decoded dicts."""
    if hasattr(audio_obj, "get_all_samples"):
        samples = audio_obj.get_all_samples()
        data = samples.data
        if hasattr(data, "detach"):
            data = data.detach().cpu().numpy()
        try:
            sr = int(samples.sample_rate)
        except (TypeError, ValueError, AttributeError):
            sr = 0
        if sr <= 0:
            raise ValueError("AudioDecoder returned no valid positive sample_rate")
        return data, sr
    if isinstance(audio_obj, dict) and audio_obj.get("array") is not None:
        try:
            sr = int(audio_obj.get("sampling_rate") or 0)
        except (TypeError, ValueError):
            sr = 0
        if sr <= 0:
            raise ValueError("Decoded audio is missing a valid positive sampling_rate")
        return audio_obj["array"], sr
    raise TypeError(f"Unsupported audio payload type: {type(audio_obj).__name__}")

def mono_waveform(data):
    import numpy as np
    array = np.asarray(data)
    if array.ndim == 2:
        # AudioDecoder and common HF decoders use [channels, samples].
        if array.shape[0] <= 8:
            array = array.mean(axis=0)
        elif array.shape[1] <= 8:
            array = array.mean(axis=1)
        else:
            raise ValueError(f"Ambiguous multi-channel audio shape: {array.shape}")
    if array.ndim != 1 or not array.size:
        raise ValueError(f"Expected non-empty mono/stereo audio, got shape {array.shape}")
    if not np.isfinite(array).all():
        raise ValueError("Audio contains NaN or infinite samples")
    return array

def main():
    p = argparse.ArgumentParser(description=__doc__)
    p.add_argument("--dataset", required=True)
    p.add_argument("--config", default=None)
    p.add_argument("--split", default="train")
    p.add_argument("--speaker-id", required=True)
    p.add_argument("--speaker-column", default="speaker_id")
    p.add_argument("--audio-column", default="audio")
    p.add_argument("--text-column", default="text")
    p.add_argument("--id-column", default=None)
    p.add_argument("--limit", type=int, default=500)
    p.add_argument("--output-dir", default="phase2_kokoro_adapt/raw/hf_staged")
    p.add_argument("--license", required=True)
    p.add_argument("--source-url", default="")
    p.add_argument("--reviewer", required=True)
    p.add_argument("--permission-confirmed", action="store_true")
    p.add_argument("--max-scan", type=int, default=200000)
    a = p.parse_args()
    if not a.permission_confirmed:
        raise SystemExit("Refusing to stage audio until --permission-confirmed follows human license review.")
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
    try:
        stream = load_dataset(**kwargs).cast_column(a.audio_column, Audio(decode=True))
    except Exception as exc:
        raise SystemExit(f"Could not open/configure streamed dataset audio: {exc}") from exc

    out = Path(a.output_dir)
    out.mkdir(parents=True, exist_ok=True)
    manifest = out / "source_manifest.csv"
    fields = ["utterance_id", "audio_path", "text", "speaker_id", "license",
              "source_url", "permission_confirmed", "reviewer", "recording_notes"]
    written = scanned = 0
    seen = set()
    try:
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
                if not text:
                    continue
                try:
                    data, sample_rate = extract_waveform_and_sr(row.get(a.audio_column))
                    array = mono_waveform(data)
                except (TypeError, ValueError, RuntimeError) as exc:
                    raise SystemExit(f"Invalid audio in matching row {scanned}: {exc}") from exc
                import soundfile as sf
                original_id = row.get(a.id_column) if a.id_column else None
                uid = safe_id(original_id if original_id is not None else f"{a.speaker_id}_{written:07d}")
                if uid in seen:
                    uid = f"{uid}_{written:05d}"
                seen.add(uid)
                target = out / f"{uid}.wav"
                sf.write(str(target), array, sample_rate, subtype="PCM_16")
                writer.writerow({
                    "utterance_id": uid, "audio_path": str(target.resolve()), "text": text,
                    "speaker_id": a.speaker_id, "license": a.license, "source_url": a.source_url,
                    "permission_confirmed": "true", "reviewer": a.reviewer,
                    "recording_notes": f"Streamed from {a.dataset} config={a.config or ''} split={a.split}",
                })
                written += 1
                if written >= a.limit:
                    break
    except Exception:
        manifest.unlink(missing_ok=True)
        raise
    if not written:
        manifest.unlink(missing_ok=True)
        raise SystemExit(f"No matching utterances found for speaker {a.speaker_id!r}; scanned {scanned} records.")
    summary = {"dataset": a.dataset, "config": a.config, "split": a.split,
               "speaker_id": a.speaker_id, "speaker_column": a.speaker_column,
               "audio_column": a.audio_column, "text_column": a.text_column,
               "scanned_records": min(scanned, a.max_scan), "staged_utterances": written,
               "scan_truncated": scanned > a.max_scan, "license": a.license,
               "source_url": a.source_url, "reviewer": a.reviewer,
               "note": "Only selected speaker audio is staged. Verify dataset terms independently."}
    (out / "stream_summary.json").write_text(json.dumps(summary, indent=2), encoding="utf-8")
    print(json.dumps(summary, indent=2))

if __name__ == "__main__":
    main()
