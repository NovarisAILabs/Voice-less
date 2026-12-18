#!/usr/bin/env python3
"""Gate single-speaker consistency using precomputed embeddings; no model downloads."""
import argparse, csv, json
from pathlib import Path
import numpy as np

def main():
    p=argparse.ArgumentParser(); p.add_argument("--input",required=True); p.add_argument("--embeddings",required=True)
    p.add_argument("--report",required=True); p.add_argument("--threshold",type=float,default=0.80); a=p.parse_args()
    data=np.load(a.embeddings,allow_pickle=False)
    ids=data["utterance_id"].astype(str); vectors=np.asarray(data["embedding"],dtype=np.float64)
    if vectors.ndim!=2 or len(ids)!=len(vectors) or not np.isfinite(vectors).all(): raise SystemExit("Invalid embedding matrix.")
    norms=np.linalg.norm(vectors,axis=1)
    if np.any(norms==0): raise SystemExit("Zero-length speaker embedding found.")
    vectors=vectors/norms[:,None]; centroid=vectors.mean(axis=0); centroid/=np.linalg.norm(centroid)
    scores=vectors@centroid
    by_id={uid:float(score) for uid,score in zip(ids,scores)}
    with Path(a.input).open(encoding="utf-8",newline="") as f: rows=list(csv.DictReader(f))
    missing=[r["utterance_id"] for r in rows if r["utterance_id"] not in by_id]
    results=[{"utterance_id":uid,"cosine_to_centroid":round(score,6),"pass":score>=a.threshold}
             for uid,score in by_id.items()]
    payload={"threshold":a.threshold,"matched":len(results)-len(missing),"missing_embeddings":missing,
             "outliers":[r for r in results if not r["pass"]],"results":results,
             "note":"Embedding outliers require human review; this gate does not identify a real person's identity."}
    out=Path(a.report); out.parent.mkdir(parents=True,exist_ok=True); out.write_text(json.dumps(payload,indent=2),encoding="utf-8")
    print(f"matched={len(results)-len(missing)} missing={len(missing)} outliers={len(payload['outliers'])}")
    if missing or payload["outliers"]: raise SystemExit("Speaker gate requires review; see report.")

if __name__=="__main__": main()
