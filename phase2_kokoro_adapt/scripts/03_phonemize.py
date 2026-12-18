#!/usr/bin/env python3
"""Cache phonemes with explicit backend selection and user lexicon overrides."""
import argparse, csv, json, shutil, subprocess
from pathlib import Path

def load_overrides(path):
    result={}
    with Path(path).open(encoding="utf-8",newline="") as f:
        for row in csv.DictReader(f):
            if row.get("text","").strip() and row.get("phonemes","").strip():
                result[row["text"].strip()]=row["phonemes"].strip()
    return result

def phonemize(text, backend, language):
    if backend == "espeak-ng":
        exe=shutil.which("espeak-ng")
        if not exe: raise RuntimeError("espeak-ng executable not found")
        proc=subprocess.run([exe,"-q","--ipa=3","-v",language,text],capture_output=True,text=True,check=True)
        return proc.stdout.strip()
    try:
        from misaki import en
    except ImportError as e: raise RuntimeError("Install misaki or select --backend espeak-ng") from e
    g2p=en.G2P()
    result=g2p(text)
    return str(result[0] if isinstance(result,tuple) else result)

def main():
    p=argparse.ArgumentParser(); p.add_argument("--input",required=True); p.add_argument("--output",required=True)
    p.add_argument("--overrides",required=True); p.add_argument("--backend",choices=["misaki","espeak-ng"],default="misaki")
    p.add_argument("--language",default="en-us"); a=p.parse_args()
    overrides=load_overrides(a.overrides); out=Path(a.output); out.parent.mkdir(parents=True,exist_ok=True)
    count=0
    with Path(a.input).open(encoding="utf-8",newline="") as src, out.open("w",encoding="utf-8") as dst:
        for row in csv.DictReader(src):
            text=row["text"].strip()
            phones=overrides.get(text)
            if phones is None: phones=phonemize(text,a.backend,a.language)
            dst.write(json.dumps({"utterance_id":row["utterance_id"],"text":text,"phonemes":phones,
                "backend":"lexicon_override" if text in overrides else a.backend},ensure_ascii=False)+"\n")
            count+=1
    print(f"phonemized={count} backend={a.backend}")

if __name__=="__main__": main()
