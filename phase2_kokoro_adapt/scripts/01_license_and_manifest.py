#!/usr/bin/env python3
"""Validate human-reviewed provenance metadata and create a clean input manifest."""
import argparse, csv, json
from pathlib import Path

REQUIRED = ["utterance_id", "audio_path", "text", "speaker_id", "license", "source_url",
            "permission_confirmed", "reviewer", "recording_notes"]

def truthy(value):
    return str(value).strip().lower() in {"true", "yes", "1"}

def main():
    p = argparse.ArgumentParser()
    p.add_argument("--input", required=True); p.add_argument("--output", required=True)
    args = p.parse_args()
    src = Path(args.input).resolve()
    with src.open(encoding="utf-8", newline="") as f:
        reader = csv.DictReader(f)
        missing = [x for x in REQUIRED if x not in (reader.fieldnames or [])]
        if missing: raise SystemExit(f"Missing required columns: {', '.join(missing)}")
        accepted, rejected, seen = [], [], set()
        for line, row in enumerate(reader, 2):
            reason = None
            uid = row["utterance_id"].strip()
            audio = Path(row["audio_path"].strip())
            if not audio.is_absolute(): audio = (src.parent / audio).resolve()
            if not uid or uid in seen: reason = "missing_or_duplicate_utterance_id"
            elif not row["text"].strip(): reason = "missing_transcript"
            elif not row["speaker_id"].strip(): reason = "missing_speaker_id"
            elif not row["license"].strip() or not row["source_url"].strip(): reason = "missing_license_or_source"
            elif not truthy(row["permission_confirmed"]) or not row["reviewer"].strip(): reason = "permission_not_human_confirmed"
            elif not audio.is_file(): reason = "audio_file_missing"
            if reason: rejected.append({"line": line, "utterance_id": uid, "reason": reason}); continue
            seen.add(uid)
            accepted.append({**row, "audio_path": str(audio), "permission_confirmed": "true"})
    out = Path(args.output); out.parent.mkdir(parents=True, exist_ok=True)
    if not accepted: raise SystemExit("No rows passed provenance gate; see rejected report.")
    with out.open("w", encoding="utf-8", newline="") as f:
        w = csv.DictWriter(f, fieldnames=REQUIRED); w.writeheader(); w.writerows(accepted)
    report = out.with_name("license_gate.json")
    report.write_text(json.dumps({"accepted": len(accepted), "rejected": rejected,
        "note": "Human-supplied permission metadata is recorded, not independently legally verified."}, indent=2), encoding="utf-8")
    print(f"accepted={len(accepted)} rejected={len(rejected)} report={report}")

if __name__ == "__main__": main()
