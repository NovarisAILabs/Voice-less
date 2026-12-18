# Kokoro Phase 2 — single-speaker data preparation

This directory is isolated from the Android app and the Kokoro inference runtime. It prepares a human-reviewed corpus; it does **not** train or modify Kokoro weights.

## Layout
- `raw/`: place your supplied audio and transcript files here. Keep originals untouched.
- `processed/wav_24k_mono/`: generated normalized audio.
- `processed/qc/`: accepted/rejected reports.
- `processed/phonemes/`: cached phoneme sequences and override records.
- `splits/`: deterministic train/validation CSVs.
- `splits/probes/`: keep the three existing listening probes here; the scripts never ingest this folder.
- `configs/single_voice_en.yaml`: preparation defaults.

## Install
```bash
python -m pip install -r phase2_kokoro_adapt/requirements.txt
```

## Input manifest
Create `phase2_kokoro_adapt/raw/source_manifest.csv` with these columns:

`utterance_id,audio_path,text,speaker_id,license,source_url,permission_confirmed,reviewer,recording_notes`

- `audio_path` may be absolute or relative to the manifest file.
- `permission_confirmed` must be `true` for each row. The script records supplied human-review metadata; it cannot independently verify legal rights.
- Keep one consistent speaker ID for this single-speaker run.
- Do not place third-party audio in Git. The raw/processed folders are gitignored.

## Pipeline (CPU-friendly)
Run from the repository root:

```bash
python phase2_kokoro_adapt/scripts/01_license_and_manifest.py --input phase2_kokoro_adapt/raw/source_manifest.csv --output phase2_kokoro_adapt/processed/qc/manifest_licensed.csv
python phase2_kokoro_adapt/scripts/02_qc_and_normalize.py --input phase2_kokoro_adapt/processed/qc/manifest_licensed.csv --output-dir phase2_kokoro_adapt/processed/wav_24k_mono --report phase2_kokoro_adapt/processed/qc/audio_qc.json
python phase2_kokoro_adapt/scripts/03_phonemize.py --input phase2_kokoro_adapt/processed/qc/normalized_manifest.csv --output phase2_kokoro_adapt/processed/phonemes/phonemes.jsonl --overrides phase2_kokoro_adapt/configs/lexicon_overrides.csv
python phase2_kokoro_adapt/scripts/04_speaker_gate.py --input phase2_kokoro_adapt/processed/qc/normalized_manifest.csv --embeddings phase2_kokoro_adapt/processed/qc/speaker_embeddings.npz --report phase2_kokoro_adapt/processed/qc/speaker_gate.json
python phase2_kokoro_adapt/scripts/05_make_splits.py --input phase2_kokoro_adapt/processed/qc/normalized_manifest.csv --output-dir phase2_kokoro_adapt/splits
```

The speaker gate accepts externally computed utterance embeddings in an NPZ file with arrays `utterance_id` and `embedding`. This keeps heavyweight speaker models optional and prevents silently downloading a model on a low-memory device. It compares each vector to the normalized centroid; review flagged outliers manually. The default cosine threshold is 0.80 and is configurable.

The phonemizer supports `misaki` when installed, otherwise the `espeak-ng` executable. If neither is available, it exits with a clear error rather than silently substituting graphemes. Install the phonemizer you intend to use for both training and inference. Lexicon overrides are applied before phonemization.

The split is stable by SHA-256 of speaker ID + utterance ID. It is utterance-level, not speaker-level, because this is deliberately a single-speaker dataset. Inspect the resulting validation set; do not tune on it. The three listening probes remain separate and are not copied into either split.

## Safety / scope gates
- No training command or GPU workflow is included yet.
- No external corpus is downloaded by these scripts.
- Originals are never overwritten.
- Only explicit human-reviewed permission rows pass stage 1.
- The output is a preparation artifact, not proof that the model is ready to train.
