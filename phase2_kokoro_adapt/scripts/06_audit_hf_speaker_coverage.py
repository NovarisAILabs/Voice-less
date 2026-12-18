#!/usr/bin/env python3
"""Measure one speaker's full coverage in a Hugging Face training split.

Scans the entire selected split unless --max-scan is explicitly supplied.
An authoritative coverage decision requires scan_complete=true.
"""
import argparse
import json
from pathlib import Path
import numpy as np

def duration_seconds(audio_obj):
    if hasattr(audio_obj, "get_all_samples"):
        samples = audio_obj.get_all_samples()
        data = samples.data
        if hasattr(data, "detach"):
            data = data.detach().cpu().numpy()
        sr = int(samples.sample_rate)
    elif isinstance(audio_obj, dict) and audio_obj.get("array") is not None:
        data = np.asarray(audio_obj["array"])
        sr = int(audio_obj.get("sampling_rate") or 0)
    else:
        raise TypeError(f"Unsupported audio payload type: {type(audio_obj).__name__}")
    if sr <= 0:
        raise ValueError("Audio has no valid positive sample rate")
    if data.ndim == 1:
        frames = data.shape[0]
    elif data.ndim == 2:
        frames = max(data.shape)
    else:
        raise ValueError(f"Unexpected audio shape: {data.shape}")
    if frames <= 0:
        raise ValueError("Audio has no samples")
    return frames / sr

def main():
    p = argparse.ArgumentParser(description=__doc__)
    p.add_argument("--dataset", required=True)
    p.add_argument("--config", default="clean")
    p.add_argument("--split", required=True)
    p.add_argument("--speaker-id", required=True)
    p.add_argument("--speaker-column", default="speaker_id")
    p.add_argument("--audio-column", default="audio")
    p.add_argument("--max-scan", type=int, default=0, help="0 scans the complete split")
    p.add_argument("--output", default=None)
    a = p.parse_args()
    if a.max_scan < 0:
        raise SystemExit("--max-scan cannot be negative")
    try:
        from datasets import load_dataset, Audio
    except ImportError as exc:
        raise SystemExit("Install optional dependency: pip install 'datasets[audio]>=3.3'") from exc
    try:
        stream = load_dataset(path=a.dataset, name=a.config, split=a.split, streaming=True)
        stream = stream.cast_column(a.audio_column, Audio(decode=True))
    except Exception as exc:
        raise SystemExit(f"Could not open/configure coverage stream: {exc}") from exc
    durations, scanned, matching, invalid = [], 0, 0, 0
    for row in stream:
        if a.max_scan and scanned >= a.max_scan:
            break
        scanned += 1
        if str(row.get(a.speaker_column, "")).strip() != a.speaker_id:
            continue
        matching += 1
        try:
            durations.append(duration_seconds(row.get(a.audio_column)))
        except (TypeError, ValueError, RuntimeError):
            invalid += 1
    complete = not a.max_scan or scanned < a.max_scan
    values = np.asarray(durations, dtype=np.float64)
    total = float(values.sum())
    report = {
        "dataset": a.dataset, "config": a.config, "split": a.split,
        "speaker_id": a.speaker_id, "speaker_column": a.speaker_column,
        "scanned_records": scanned, "scan_complete": complete,
        "matching_rows": matching, "valid_audio_rows": len(durations),
        "invalid_audio_rows": invalid,
        "total_valid_duration_seconds": round(total, 3),
        "total_valid_duration_minutes": round(total / 60, 3),
        "clip_seconds": {
            "min": round(float(values.min()), 3) if len(values) else None,
            "max": round(float(values.max()), 3) if len(values) else None,
            "p50": round(float(np.percentile(values, 50)), 3) if len(values) else None,
            "p95": round(float(np.percentile(values, 95)), 3) if len(values) else None,
        },
        "coverage_gate_60min": "PASS" if complete and total >= 3600 else "FAIL_OR_INCOMPLETE",
        "note": "Raw decoded duration only; QC-approved usable minutes must be recalculated after gates 01-04."
    }
    rendered = json.dumps(report, indent=2)
    if a.output:
        Path(a.output).parent.mkdir(parents=True, exist_ok=True)
        Path(a.output).write_text(rendered + "\n", encoding="utf-8")
    print(rendered)

if __name__ == "__main__":
    main()
