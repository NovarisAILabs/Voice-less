# Kokoro Phase 2 — single-speaker data preparation

This directory prepares a human-reviewed corpus. It does **not** train or modify Kokoro weights.

## Hugging Face streaming and coverage

Install optional audio dependencies in the cloud runner:

```bash
python -m pip install -r phase2_kokoro_adapt/requirements.txt
python -m pip install -r phase2_kokoro_adapt/requirements-streaming.txt
```

### 1. Prove training-split coverage before staging

Run the auditor separately for each candidate split. It scans the complete split by default and supports datasets v4+ TorchCodec `AudioDecoder` and legacy decoded dictionaries.

```bash
python phase2_kokoro_adapt/scripts/06_audit_hf_speaker_coverage.py \
  --dataset mythicinfinity/libritts_r --config clean \
  --split train.clean.100 --speaker-id 84 \
  --output phase2_kokoro_adapt/processed/qc/speaker84_train_clean_100_coverage.json

python phase2_kokoro_adapt/scripts/06_audit_hf_speaker_coverage.py \
  --dataset mythicinfinity/libritts_r --config clean \
  --split train.clean.360 --speaker-id 84 \
  --output phase2_kokoro_adapt/processed/qc/speaker84_train_clean_360_coverage.json
```

Do not use `--max-scan` for authoritative coverage. Capped scans are marked incomplete and cannot pass the 60-minute gate. Reports include matching rows, valid audio rows, decoded duration, and min/max/p50/p95 clip lengths. These are raw durations, not QC-approved minutes; recalculate after gates 01–04.

### 2. Smoke-test staging

Only after human review of the dataset card and intended-use terms, stage a small sample from `dev.clean` (smoke test only):

```bash
python phase2_kokoro_adapt/scripts/00_stream_hf_speaker.py \
  --dataset mythicinfinity/libritts_r --config dev --split dev.clean \
  --speaker-id 84 --speaker-column speaker_id --audio-column audio \
  --text-column text_normalized --id-column id --limit 20 \
  --license "CC BY 4.0" \
  --source-url "https://huggingface.co/datasets/mythicinfinity/libritts_r" \
  --reviewer "YOUR_REVIEWER_ID" --permission-confirmed
```

The importer supports `AudioDecoder.get_all_samples()` and legacy `array/sampling_rate` payloads, validates sample rates and finite samples, converts multichannel audio to mono, and writes WAVs at the decoded source rate. Gate 02 performs 24 kHz normalization. Verify actual schema and license; scripts do not independently establish legal permission.

## Preparation gates

1. `01_license_and_manifest.py` — provenance and human permission assertion.
2. `02_qc_and_normalize.py` — audio validation and 24 kHz mono normalization.
3. `03_phonemize.py` — phoneme generation and reviewed lexicon overrides.
4. `04_speaker_gate.py` — single-speaker embedding consistency.
5. `05_make_splits.py` — deterministic train/validation split; probes excluded.

Use one speaker only. If speaker 84 has less than 60 QC-approved minutes in the training split, evaluate another single speaker rather than pooling voices. No training or GPU workflow is included. Raw audio and downloaded data must remain untracked by Git.


## Candidate speaker duration audit

The initial schema inventory found speaker IDs 6209, 3922, 8088, and 8699 among the most frequent IDs (counts are not duration). Run the multi-candidate auditor to measure decoded raw minutes for all candidates in one streaming pass per split:

```bash
python phase2_kokoro_adapt/scripts/08_audit_hf_speaker_candidates.py \
  --dataset mythicinfinity/libritts_r --config clean \
  --split train.clean.100 --speaker-ids 6209,3922,8088,8699 \
  --output phase2_kokoro_adapt/processed/qc/candidates_train_clean_100.json
```

Repeat with `--split train.clean.360`. The branch workflow performs both full scans automatically. Only IDs with a complete scan and at least 60 raw minutes pass this preliminary gate. Raw duration is not QC-approved duration, and this audit does not stage or save audio. Select one speaker only; never combine different speakers or treat counts from separate splits as additive evidence.
