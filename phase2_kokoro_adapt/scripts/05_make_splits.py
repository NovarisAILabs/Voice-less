#!/usr/bin/env python3
"""Stable utterance split; listening probes are deliberately outside this manifest."""
import argparse, csv, hashlib
from pathlib import Path

def bucket(speaker, uid, seed):
    raw=f"{seed}::{speaker}::{uid}".encode()
    return int(hashlib.sha256(raw).hexdigest()[:8],16)/0x100000000

def main():
    p=argparse.ArgumentParser(); p.add_argument("--input",required=True); p.add_argument("--output-dir",required=True)
    p.add_argument("--val-ratio",type=float,default=0.05); p.add_argument("--seed",default="voice-less-phase2-v1")
    p.add_argument("--min-sec",type=float,default=1.0); p.add_argument("--max-sec",type=float,default=15.0); a=p.parse_args()
    if not 0<a.val_ratio<1: raise SystemExit("--val-ratio must be between 0 and 1")
    with Path(a.input).open(encoding="utf-8",newline="") as f: rows=list(csv.DictReader(f))
    if not rows: raise SystemExit("Input manifest is empty.")
    speakers={r["speaker_id"] for r in rows}
    if len(speakers)!=1: raise SystemExit(f"Single-speaker run requires exactly one speaker_id; found {len(speakers)}")
    train=[]; val=[]; rejected=[]
    for row in rows:
        try: duration=float(row["duration"]); sr=int(row["sample_rate"]); channels=int(row["channels"])
        except (KeyError,ValueError): rejected.append({**row,"reason":"missing_audio_metadata"}); continue
        if sr!=24000 or channels!=1 or not a.min_sec<=duration<=a.max_sec:
            rejected.append({**row,"reason":"audio_metadata_out_of_range"}); continue
        (val if bucket(row["speaker_id"],row["utterance_id"],a.seed)<a.val_ratio else train).append(row)
    if len(rows)>1 and not val:
        chosen=min(train,key=lambda r:hashlib.sha256((a.seed+r["utterance_id"]).encode()).hexdigest()); train.remove(chosen); val.append(chosen)
    if not train or not val: raise SystemExit("Need at least one training and one validation utterance.")
    out=Path(a.output_dir); out.mkdir(parents=True,exist_ok=True)
    for name,items in [("train.csv",train),("val.csv",val),("rejected.csv",rejected)]:
        if not items and name=="rejected.csv": continue
        with (out/name).open("w",encoding="utf-8",newline="") as f:
            w=csv.DictWriter(f,fieldnames=list(items[0]) if items else list(rows[0])); w.writeheader(); w.writerows(items)
    print(f"train={len(train)} val={len(val)} rejected={len(rejected)}")

if __name__=="__main__": main()
