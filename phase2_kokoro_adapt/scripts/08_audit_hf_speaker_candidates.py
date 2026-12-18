#!/usr/bin/env python3
"""Audit several candidate speakers in one streaming pass without staging audio."""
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
    p.add_argument("--speaker-ids", required=True, help="Comma-separated exact speaker IDs")
    p.add_argument("--speaker-column", default="speaker_id")
    p.add_argument("--audio-column", default="audio")
    p.add_argument("--max-scan", type=int, default=0, help="0 scans the complete split")
    p.add_argument("--minimum-minutes", type=float, default=60.0)
    p.add_argument("--output", required=True)
    a = p.parse_args()
    ids = [x.strip() for x in a.speaker_ids.split(",") if x.strip()]
    if not ids or len(ids) != len(set(ids)):
        raise SystemExit("--speaker-ids must contain one or more unique IDs")
    if a.max_scan < 0 or a.minimum_minutes <= 0:
        raise SystemExit("--max-scan must be nonnegative and --minimum-minutes positive")
    try:
        from datasets import load_dataset, Audio
    except ImportError as exc:
        raise SystemExit("Install optional dependency: pip install 'datasets[audio]>=3.3'") from exc
    try:
        stream = load_dataset(path=a.dataset, name=a.config, split=a.split, streaming=True)
        stream = stream.cast_column(a.audio_column, Audio(decode=True))
    except Exception as exc:
        raise SystemExit(f"Could not open/configure coverage stream: {exc}") from exc

    stats = {sid: {"matching_rows": 0, "valid_audio_rows": 0, "invalid_audio_rows": 0,
                   "total_valid_duration_seconds": 0.0, "clip_durations": []} for sid in ids}
    scanned = 0
    for row in stream:
        if a.max_scan and scanned >= a.max_scan:
            break
        scanned += 1
        sid = str(row.get(a.speaker_column, "")).strip()
        if sid not in stats:
            continue
        item = stats[sid]
        item["matching_rows"] += 1
        try:
            seconds = duration_seconds(row.get(a.audio_column))
            item["valid_audio_rows"] += 1
            item["total_valid_duration_seconds"] += seconds
            item["clip_durations"].append(seconds)
        except (TypeError, ValueError, RuntimeError):
            item["invalid_audio_rows"] += 1

    complete = not a.max_scan or scanned < a.max_scan
    results = {}
    for sid, item in stats.items():
        clips = np.asarray(item.pop("clip_durations"), dtype=np.float64)
        seconds = item["total_valid_duration_seconds"]
        item["total_valid_duration_seconds"] = round(seconds, 3)
        item["total_valid_duration_minutes"] = round(seconds / 60, 3)
        item["clip_seconds"] = {
            "min": round(float(clips.min()), 3) if len(clips) else None,
            "max": round(float(clips.max()), 3) if len(clips) else None,
            "p50": round(float(np.percentile(clips, 50)), 3) if len(clips) else None,
            "p95": round(float(np.percentile(clips, 95)), 3) if len(clips) else None,
        }
        item["coverage_gate_60min"] = "PASS" if complete and seconds >= a.minimum_minutes * 60 else "FAIL_OR_INCOMPLETE"
        results[sid] = item

    report = {
        "dataset": a.dataset, "config": a.config, "split": a.split,
        "speaker_column": a.speaker_column, "scanned_records": scanned,
        "scan_complete": complete, "minimum_minutes": a.minimum_minutes,
        "candidates": results,
        "note": "Raw decoded duration only. This is not QC-approved usable duration; do not train until gates 01-04 pass. No audio was staged or saved."
    }
    rendered = json.dumps(report, indent=2)
    Path(a.output).parent.mkdir(parents=True, exist_ok=True)
    Path(a.output).write_text(rendered + "\\n", encoding="utf-8")
    print(rendered)

if __name__ == "__main__":
    main()
