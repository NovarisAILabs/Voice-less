#!/usr/bin/env python3
"""Inspect a streamed dataset split's schema and speaker-ID inventory without decoding audio.

This is a discovery pass: it identifies the actual speaker column and observed
speaker identifiers before any expensive audio decode or staging step.
"""
import argparse
import json
from collections import Counter
from pathlib import Path

def main():
    p = argparse.ArgumentParser(description=__doc__)
    p.add_argument("--dataset", required=True)
    p.add_argument("--config", default=None)
    p.add_argument("--split", required=True)
    p.add_argument("--speaker-id", default="84")
    p.add_argument("--max-scan", type=int, default=0, help="0 scans the complete split")
    p.add_argument("--output", required=True)
    a = p.parse_args()
    if a.max_scan < 0:
        raise SystemExit("--max-scan cannot be negative")
    try:
        from datasets import load_dataset
    except ImportError as exc:
        raise SystemExit("Install optional dependency: pip install 'datasets>=3.3'") from exc

    kwargs = {"path": a.dataset, "split": a.split, "streaming": True}
    if a.config:
        kwargs["name"] = a.config
    try:
        stream = load_dataset(**kwargs)
    except Exception as exc:
        raise SystemExit(f"Could not open streamed dataset: {exc}") from exc

    feature_schema = getattr(stream, "features", None)
    feature_schema = feature_schema.to_dict() if hasattr(feature_schema, "to_dict") else str(feature_schema)
    columns = list(getattr(stream, "column_names", []) or [])
    speaker_columns = [
        name for name in columns
        if any(token in name.lower() for token in ("speaker", "spk", "client", "voice"))
    ]
    counts = {name: Counter() for name in speaker_columns}
    scanned = 0
    for row in stream:
        if a.max_scan and scanned >= a.max_scan:
            break
        scanned += 1
        if not columns:
            columns = list(row.keys())
            speaker_columns = [
                name for name in columns
                if any(token in name.lower() for token in ("speaker", "spk", "client", "voice"))
            ]
            counts = {name: Counter() for name in speaker_columns}
        for name in speaker_columns:
            value = row.get(name)
            if value is not None:
                counts[name][str(value).strip()] += 1

    complete = not a.max_scan or scanned < a.max_scan
    inventory = {}
    for name, counter in counts.items():
        inventory[name] = {
            "unique_values": len(counter),
            "requested_id_count": counter.get(str(a.speaker_id).strip(), 0),
            "top_values": [
                {"id": key, "rows": value}
                for key, value in counter.most_common(100)
            ],
        }
    report = {
        "dataset": a.dataset,
        "config": a.config,
        "split": a.split,
        "scanned_records": scanned,
        "scan_complete": complete,
        "columns": columns,
        "features": feature_schema,
        "speaker_candidate_columns": speaker_columns,
        "speaker_inventory": inventory,
        "requested_speaker_id": str(a.speaker_id),
        "requested_id_found": any(
            data["requested_id_count"] > 0 for data in inventory.values()
        ),
        "note": "Inventory only; no audio decoded, staged, or used for training.",
    }
    rendered = json.dumps(report, indent=2)
    target = Path(a.output)
    target.parent.mkdir(parents=True, exist_ok=True)
    target.write_text(rendered + "\n", encoding="utf-8")
    print(rendered)

if __name__ == "__main__":
    main()
