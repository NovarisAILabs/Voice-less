#!/usr/bin/env python3
"""Audit speaker duration in one streaming pass without staging audio."""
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
    selection = p.add_mutually_exclusive_group(required=True)
    selection.add_argument("--speaker-ids", help="Comma-separated exact speaker IDs")
    selection.add_argument("--all-speakers", action="store_true",
                           help="Audit every speaker; decode every audio row")
    p.add_argument("--top-n", type=int, default=50,
                   help="Maximum ranked speakers in all-speakers report (default: 50)")
    p.add_argument("--speaker-column", default="speaker_id")
    p.add_argument("--audio-column", default="audio")
    p.add_argument("--max-scan", type=int, default=0, help="0 scans the complete split")
    p.add_argument("--minimum-minutes", type=float, default=60.0)
    p.add_argument("--output", required=True)
    a = p.parse_args()

    ids = None
    if a.speaker_ids is not None:
        ids = [x.strip() for x in a.speaker_ids.split(",") if x.strip()]
        if not ids or len(ids) != len(set(ids)):
            raise SystemExit("--speaker-ids must contain one or more unique IDs")
    if a.max_scan < 0 or a.minimum_minutes <= 0 or a.top_n <= 0:
        raise SystemExit("--max-scan must be nonnegative; --minimum-minutes and --top-n must be positive")

    try:
        from datasets import load_dataset, Audio
    except ImportError as exc:
        raise SystemExit("Install optional dependency: pip install 'datasets[audio]>=3.3'") from exc
    try:
        stream = load_dataset(path=a.dataset, name=a.config, split=a.split, streaming=True)
        stream = stream.cast_column(a.audio_column, Audio(decode=True))
    except Exception as exc:
        raise SystemExit(f"Could not open/configure coverage stream: {exc}") from exc

    stats = {}
    scanned = 0
    for row in stream:
        if a.max_scan and scanned >= a.max_scan:
            break
        scanned += 1
        sid = str(row.get(a.speaker_column, "")).strip()
        if not sid or (ids is not None and sid not in ids):
            continue
        item = stats.setdefault(sid, {
            "matching_rows": 0, "valid_audio_rows": 0, "invalid_audio_rows": 0,
            "total_valid_duration_seconds": 0.0
        })
        item["matching_rows"] += 1
        try:
            seconds = duration_seconds(row.get(a.audio_column))
            item["valid_audio_rows"] += 1
            item["total_valid_duration_seconds"] += seconds
        except (TypeError, ValueError, RuntimeError):
            item["invalid_audio_rows"] += 1

    complete = not a.max_scan or scanned < a.max_scan
    ranked = []
    for sid, item in stats.items():
        seconds = item["total_valid_duration_seconds"]
        item["total_valid_duration_seconds"] = round(seconds, 3)
        item["total_valid_duration_minutes"] = round(seconds / 60, 3)
        item["coverage_gate_60min"] = (
            "PASS_RAW_ONLY" if complete and seconds >= a.minimum_minutes * 60
            else "FAIL_OR_INCOMPLETE"
        )
        ranked.append((seconds, sid, item))
    ranked.sort(reverse=True)

    if a.all_speakers:
        candidates = {
            sid: item for _, sid, item in ranked[:a.top_n]
        }
    else:
        candidates = {sid: item for _, sid, item in ranked}

    report = {
        "dataset": a.dataset, "config": a.config, "split": a.split,
        "speaker_column": a.speaker_column, "scanned_records": scanned,
        "scan_complete": complete, "minimum_minutes": a.minimum_minutes,
        "selection_mode": "all_speakers" if a.all_speakers else "selected_speakers",
        "speakers_with_audio_rows": len(stats),
        "ranked_speakers_returned": len(candidates),
        "candidates": candidates,
        "note": (
            "Raw decoded duration only. PASS_RAW_ONLY is not QC approval. "
            "QC-approved usable duration must independently pass the gate. "
            "Do not pool speakers. No audio was staged or saved. "
            "All-speakers mode decodes every scanned audio row and can be compute-intensive."
        )
    }
    rendered = json.dumps(report, indent=2)
    Path(a.output).parent.mkdir(parents=True, exist_ok=True)
    Path(a.output).write_text(rendered + "\n", encoding="utf-8")
    print(rendered)


if __name__ == "__main__":
    main()
