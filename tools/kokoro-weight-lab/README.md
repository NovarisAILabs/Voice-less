# Kokoro Weight Lab

An isolated research tool for **training-free, reversible experiments** on the Hugging Face model
[`hexgrad/Kokoro-82M`](https://huggingface.co/hexgrad/Kokoro-82M). It does not change AURORA's
Android runtime, download model weights automatically, or modify the original checkpoint.

## What this can and cannot do

- Inspect SafeTensors checkpoints and report tensor shapes, dtypes, parameter counts, numeric ranges and SHA-256.
- Blend two compatible voice-embedding files using linear interpolation.
- Interpolate two compatible full-model checkpoints using `(1 - alpha) * base + alpha * target`.
- Export every result to a new file; source files are never overwritten.
- Reject incompatible keys, shapes, dtypes, non-finite values and ambiguous integer-tensor changes.

**Important scientific limitation:** interpolation is not training and does not create new learned knowledge. A mathematically valid weight blend is not automatically a better model. The official Kokoro checkpoint alone does not provide a second independently trained checkpoint to blend with. The voice blend is a controlled embedding experiment, not a claim of a new trained voice. Every output requires audio listening tests and objective regression checks before it is used.

## Why SafeTensors

The official model card identifies Kokoro-82M as Apache-2.0 and documents its StyleTTS 2 / iSTFTNet architecture. The original repository includes PyTorch `.pth` checkpoints. This lab intentionally accepts only SafeTensors to avoid executing pickle-based checkpoint payloads.

A community repack, [ranvier-labs/Kokoro-82M-safetensors](https://huggingface.co/ranvier-labs/Kokoro-82M-safetensors), documents that its `model.safetensors` and voice files contain the tensors from the official checkpoint. Verify the source revision and file hashes yourself before using any downloaded artifact; this repack is a convenience, not an official Hexgrad release.

## Setup

Python 3.10+ is required. Use a virtual environment.

```bash
python -m venv .venv
# Linux/macOS
source .venv/bin/activate
# Windows PowerShell: .venv\Scripts\Activate.ps1
python -m pip install -e ".[test]"
```

Obtain model and voice SafeTensors files from a source you have reviewed. Keep large weights outside Git; do not commit model binaries or personal voice recordings.

## Commands

Inspect a model checkpoint:

```bash
kokoro-weight-lab inspect ./model.safetensors
kokoro-weight-lab inspect ./model.safetensors --json
```

Blend two compatible voice embedding files (alpha is the contribution of voice B):

```bash
kokoro-weight-lab blend-voices \
  --voice-a ./voices/af_heart.safetensors \
  --voice-b ./voices/af_bella.safetensors \
  --alpha 0.35 \
  --output ./experiments/aurora-voice-035.safetensors
```

Interpolate two compatible full checkpoints:

```bash
kokoro-weight-lab blend \
  --base ./baseline/model.safetensors \
  --target ./candidate/model.safetensors \
  --alpha 0.10 \
  --output ./experiments/kokoro-interpolated.safetensors
```

Run tests:

```bash
pytest
```

## Experiment protocol

1. Record source model revision, SHA-256, voice files, and exact command.
2. Keep a baseline sample set with identical text, language, voice, speed and runtime.
3. Generate baseline and candidate audio using the same Kokoro inference stack.
4. Compare listening quality, intelligibility, pronunciation, speaker consistency, clipping, duration and latency.
5. Reject candidates with regressions. Keep the baseline as the default.
6. Only integrate a validated output after confirming the target runtime supports its format.

## Scope

This package is deliberately separate from `app/src/main` and does not alter Firebase, authentication,
Android dependencies, the current Sherpa-ONNX Kokoro runtime, or any production voice selection.

## Cloud voice-blend experiment

The repository includes an isolated GitHub Actions workflow at
`.github/workflows/kokoro-voice-blend.yml`. It downloads only the two selected
voice embedding files from the **unofficial** community repack, resolves the
current Hugging Face repository revision and pins that revision for the run,
checks each file is a valid SafeTensors voice tensor with shape
`[510, 1, 256]`, blends the embeddings, and uploads the output plus SHA-256
and provenance manifests as a 14-day workflow artifact. No model weights are
committed to Git.

To run it, open the repository's **Actions → Kokoro Voice Blend Experiment →
Run workflow**. Defaults are `af_heart`, `af_bella`, and alpha `0.35`.
Alpha is the contribution of voice B; try a few values in separate runs rather
than assuming one blend is better. The workflow can also be started by the
first push that adds or changes its workflow file on this feature branch.

This is an embedding-only experiment. It does **not** synthesize audio or prove
the blended voice sounds better. A separate compatible Kokoro inference setup
and a controlled listening comparison are required before considering any
runtime integration. The workflow artifact is experimental and must not
replace the production voice.

## Listening comparison artifact

The cloud workflow now goes beyond embedding interpolation. After blending,
it installs the Kokoro inference stack and generates three WAV files from the
same fixed English test sentence:

- `audio/original-af_heart.wav` — baseline A
- `audio/original-af_bella.wav` — baseline B
- `audio/blended-af_heart-af_bella-0.35.wav` — interpolated voice

The exact filenames follow the workflow inputs. Download the
`kokoro-voice-blend-audio-...` artifact from the successful GitHub Actions
run, extract it, and play the WAV files in order. The workflow uses the
official Kokoro inference package with the community SafeTensors voice
embeddings; it does not alter the Android app or claim the blend is better.
The audio is a listening sample, not a formal quality evaluation.

## Phase 2: prosody and blend stability benchmark

Run **Actions → Kokoro Prosody and Stability Benchmark → Run workflow** on
`feat/kokoro-training-free-weight-lab`. The default pair is `af_heart` and
`af_bella`. This benchmark creates four training-free blends with B
contributions of **0.25, 0.35, 0.45 and 0.55**, then compares both source
voices and all four blends against the same three test passages:

- `neutral_long`: multi-sentence narration and pacing.
- `expressive`: questions, excitement and conversational transitions.
- `punctuation`: commas, colon, question, ellipsis and pause punctuation.

Each combination is saved twice: untouched WAVs in `raw/` and loudness-matched
WAVs in `normalized/`. The normalization target is -18 LUFS with a -1.5 dBFS
sample-peak ceiling. If the peak guard engages, final loudness can be lower;
the metrics report both loudness and the applied gain so the comparison stays
transparent. This is sample-peak protection, not a true-peak guarantee.

The artifact also includes `metrics.json`, the exact prompts,
`provenance.json`, the input/output SHA-256 manifests, and the generated
blend embeddings. Metrics cover duration, integrated loudness and normalized
sample peak. They do not score naturalness or emotion: listen to the matched
WAVs in the same playback environment before choosing a winner.

This workflow is research-only. It does not update the Android app, Sherpa-ONNX
runtime, production voice, or any model weights in the repository. A higher
alpha is not inherently better, and no candidate is promoted automatically.

## Listening refinement (no model training)

The prosody benchmark now produces a separate `listening-refined/` set alongside the untouched raw WAVs:

- **Narration profile:** `neutral_long` (the explainer-style sample corresponding to the preferred Clip 4 feedback).
- **Assistant-prompt profile:** `punctuation` (the checklist/instruction sample corresponding to preferred Clip 6 feedback).
- **Expressive profile:** keeps the original reaction take and adds an optional A/B copy with gentle level-dependent de-essing in the 5–8 kHz band plus a -2 dB high shelf from about 6.5 kHz.
- All listening copies are loudness-matched toward **-18 LUFS**, with a **-1.5 dBFS sample-peak ceiling**. If the peak guard engages, final LUFS may land below target; the report records the actual values.

The source WAVs are never overwritten. The processed reaction is an experiment, not an automatic production default: compare original and softened versions at matched loudness, and reject the filter if it dulls consonants or creates artifacts. Clip/profile preferences come from human listening feedback; numeric loudness and filter metrics do not rank voice quality or prove parity with a commercial service.

Run the listening benchmark from GitHub Actions using **Kokoro Prosody and Stability Benchmark**. The artifact includes raw audio, the existing normalized set, the new `listening-refined/` A/B files, and `listening-refinement-report.json`.
