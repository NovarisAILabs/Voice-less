#!/usr/bin/env python3
"""CPU-friendly audio QC, mono conversion, silence trim, resample and peak ceiling."""
import argparse, csv, json, math
from pathlib import Path
import numpy as np
import soundfile as sf
from scipy.signal import resample_poly
from math import gcd

def dbfs(x):
    peak = float(np.max(np.abs(x))) if x.size else 0.0
    return 20 * math.log10(max(peak, 1e-12))

def process(path, out, sr, min_sec, max_sec, trim_db, ceiling_db):
    audio, source_sr = sf.read(str(path), dtype="float32", always_2d=True)
    if not np.isfinite(audio).all(): return None, "non_finite_audio"
    mono = audio.mean(axis=1)
    if mono.size == 0: return None, "empty_audio"
    peak = float(np.max(np.abs(mono)))
    if peak >= 0.999: return None, "clipped_source"
    threshold = 10 ** (trim_db / 20)
    active = np.flatnonzero(np.abs(mono) >= threshold)
    if active.size == 0: return None, "silent_audio"
    # retain a small 50 ms margin around speech
    margin = max(1, int(source_sr * 0.05))
    mono = mono[max(0, active[0]-margin):min(len(mono), active[-1]+margin+1)]
    if source_sr != sr:
        g = gcd(source_sr, sr)
        mono = resample_poly(mono, sr // g, source_sr // g).astype(np.float32)
    duration = len(mono) / sr
    if duration < min_sec or duration > max_sec: return None, f"duration_out_of_range:{duration:.3f}"
    target_peak = 10 ** (ceiling_db / 20)
    current_peak = float(np.max(np.abs(mono)))
    if current_peak > target_peak: mono *= target_peak / current_peak
    out.parent.mkdir(parents=True, exist_ok=True)
    sf.write(str(out), mono, sr, subtype="PCM_16")
    return {"duration": round(duration, 3), "sample_rate": sr, "channels": 1,
            "source_sample_rate": source_sr, "source_peak_dbfs": round(dbfs(audio), 3),
            "output_peak_dbfs": round(dbfs(mono), 3)}, None

def main():
    p=argparse.ArgumentParser()
    p.add_argument("--input",required=True); p.add_argument("--output-dir",required=True); p.add_argument("--report",required=True)
    p.add_argument("--sample-rate",type=int,default=24000); p.add_argument("--min-sec",type=float,default=1.0)
    p.add_argument("--max-sec",type=float,default=15.0); p.add_argument("--trim-db",type=float,default=-45.0)
    p.add_argument("--peak-ceiling-dbfs",type=float,default=-1.5)
    a=p.parse_args(); src=Path(a.input); outdir=Path(a.output_dir)
    rows=[]; accepted=[]; rejected=[]
    with src.open(encoding="utf-8",newline="") as f:
        for row in csv.DictReader(f):
            dest=outdir/(row["utterance_id"]+".wav")
            try: meta,reason=process(Path(row["audio_path"]),dest,a.sample_rate,a.min_sec,a.max_sec,a.trim_db,a.peak_ceiling_dbfs)
            except Exception as e: meta,reason=None,f"audio_read_or_process_error:{type(e).__name__}"
            if reason: rejected.append({"utterance_id":row["utterance_id"],"reason":reason}); continue
            accepted.append({**row,"audio_path":str(dest.resolve()),**meta})
    if not accepted: raise SystemExit("No audio passed QC.")
    manifest=Path(a.report).with_name("normalized_manifest.csv"); manifest.parent.mkdir(parents=True,exist_ok=True)
    with manifest.open("w",encoding="utf-8",newline="") as f:
        w=csv.DictWriter(f,fieldnames=list(accepted[0])); w.writeheader(); w.writerows(accepted)
    report=Path(a.report); report.parent.mkdir(parents=True,exist_ok=True)
    report.write_text(json.dumps({"accepted":len(accepted),"rejected":rejected,"target_sample_rate":a.sample_rate,
        "target_channels":1,"note":"Peak-limited only; not LUFS normalization or source restoration."},indent=2),encoding="utf-8")
    print(f"accepted={len(accepted)} rejected={len(rejected)} manifest={manifest}")

if __name__=="__main__": main()
