# Kokoro Phase 2 — single-speaker data preparation

This directory is isolated from the Android app and Kokoro inference runtime. It prepares a human-reviewed corpus; it does **not** train or modify Kokoro weights.

## Layout
- `raw/`: supplied audio/transcripts or streamed selected-speaker audio; keep originals untouched.
- `processed/wav_24k_mono/`: normalized audio.
- `processed/qc/`: provenance and audio-QC reports.
- `processed/phonemes/`: cached phoneme sequences and overrides.
- `splits/`: deterministic train/validation CSVs.
- `splits/probes/`: frozen listening probes, never ingested by the scripts.
- `configs/`: English single-speaker defaults and lexicon overrides.

## Option A — stream one speaker from Hugging Face

Install the optional streaming dependencies in a cloud runner (not required on the phone/laptop):

```bash
python -m pip install -r phase2_kokoro_adapt/requirements.txt
python -m pip install -r phase2_kokoro_adapt/requirements-streaming.txt
```

Example; first verify the dataset card, config, column names, and license:

```bash
python phase2_kokoro_adapt/scripts/00_stream_hf_speaker.py \
  --dataset blabble-io/libritts_r --split train \
  --speaker-id YOUR_SPEAKER_ID \
  --speaker-column speaker_id --audio-column audio --text-column text \
  --limit 500 --license "CC BY 4.0" \
  --source-url "https://huggingface.co/datasets/blabble-io/libritts_r" \
  --reviewer "YOUR_REVIEWER_ID" --permission-confirmed
```

Use `--config`, `--split`, and the three column options to match the actual dataset schema. Streaming is sequential; `--max-scan` caps records inspected. Only matching utterances are written to `raw/hf_staged/`; the complete corpus is not cloned and audio is gitignored. The importer writes `source_manifest.csv` and `stream_summary.json`.

The importer records the license and human-review assertion but does not independently establish legal permission. Do not pass `--permission-confirmed` until you have reviewed the dataset card and terms for your intended use. A dataset ID is an input, not proof of a particular license or schema.

## Option B — provide a reviewed local manifest

Create a CSV with these columns:

`utterance_id,audio_path,text,speaker_id,license,source_url,permission_confirmed,reviewer,recording_notes`

Audio paths may be absolute or relative to the manifest. Keep one consistent speaker ID for this single-speaker run. Raw and processed audio are excluded from Git.

## CPU-friendly preparation pipeline

For the streaming example:

```bash
python phase2_kokoro_adapt/scripts/01_license_and_manifest.py --input phase2_kokoro_adapt/raw/hf_staged/source_manifest.csv --output phase2_kokoro_adapt/processed/qc/manifest_licensed.csv
python phase2_kokoro_adapt/scripts/02_qc_and_normalize.py --input phase2_kokoro_adapt/processed/qc/manifest_licensed.csv --output-dir phase2_kokoro_adapt/processed/wav_24k_mono --report phase2_kokoro_adapt/processed/qc/audio_qc.json
python phase2_kokoro_adapt/scripts/03_phonemize.py --input phase2_kokoro_adapt/processed/qc/normalized_manifest.csv --output phase2_kokoro_adapt/processed/phonemes/phonemes.jsonl --overrides phase2_kokoro_adapt/configs/lexicon_overrides.csv
python phase2_kokoro_adapt/scripts/04_speaker_gate.py --input phase2_kokoro_adapt/processed/qc/normalized_manifest.csv --embeddings phase2_kokoro_adapt/processed/qc/speaker_embeddings.npz --report phase2_kokoro_adapt/processed/qc/speaker_gate.json
python phase2_kokoro_adapt/scripts/05_make_splits.py --input phase2_kokoro_adapt/processed/qc/normalized_manifest.csv --output-dir phase2_kokoro_adapt/splits
```

The speaker gate accepts precomputed embeddings in an NPZ file with arrays `utterance_id` and `embedding`; it does not download a speaker model. It compares each vector with the normalized centroid and flags outliers for human review. The default cosine threshold is 0.80.

The phonemizer supports Misaki or the `espeak-ng` executable. If neither is available, it exits rather than silently substituting graphemes. Use the same phonemizer rules at training and inference; apply custom lexicon overrides before phonemization.

The split is deterministic by SHA-256 of speaker ID + utterance ID. It is utterance-level for this single-speaker dataset. Inspect the validation set and do not tune on it. Frozen listening probes stay outside both splits.

## Scope and safeguards
- No training command or GPU workflow is included yet.
- The optional importer streams and stages only selected utterances; it does not fetch a complete archive.
- Originals are never overwritten; third-party audio is never committed.
- Only explicit human-reviewed provenance rows pass stage 1.
- The output is a preparation artifact, not proof that the model is ready to train.
