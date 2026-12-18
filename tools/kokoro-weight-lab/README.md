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
