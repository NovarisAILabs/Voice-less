"""Deterministic, training-free sweep of compatible Kokoro voice embeddings.

This creates isolated candidate embeddings and a provenance manifest. It does
not train model parameters or score subjective speech quality.
"""
from __future__ import annotations

import argparse
import hashlib
import json
import math
from pathlib import Path

import torch
from safetensors.torch import load_file, save_file


def sha256_file(path: Path) -> str:
    digest = hashlib.sha256()
    with path.open("rb") as stream:
        for chunk in iter(lambda: stream.read(1024 * 1024), b""):
            digest.update(chunk)
    return digest.hexdigest()


def parse_alphas(value: str) -> list[float]:
    try:
        alphas = [float(part.strip()) for part in value.split(",") if part.strip()]
    except ValueError as exc:
        raise ValueError("Alphas must be comma-separated numbers") from exc
    if len(alphas) < 2:
        raise ValueError("Provide at least two alpha values")
    if any(not math.isfinite(a) or a < 0.0 or a > 1.0 for a in alphas):
        raise ValueError("Every alpha must be finite and between 0 and 1")
    if len(set(alphas)) != len(alphas):
        raise ValueError("Alpha values must be unique")
    return sorted(alphas)


def _load_voice(path: Path, tensor_key: str) -> torch.Tensor:
    if path.suffix.lower() != ".safetensors" or not path.is_file():
        raise ValueError(f"Expected an existing .safetensors voice file: {path}")
    tensors = load_file(str(path), device="cpu")
    if tensor_key not in tensors:
        raise ValueError(f"{path.name} does not contain tensor {tensor_key!r}")
    tensor = tensors[tensor_key]
    if not tensor.is_floating_point():
        raise ValueError(f"{path.name}:{tensor_key} must be floating point")
    if not torch.isfinite(tensor.float()).all():
        raise ValueError(f"{path.name}:{tensor_key} contains non-finite values")
    return tensor.contiguous()


def _tensor_summary(tensor: torch.Tensor, reference: torch.Tensor) -> dict:
    flat = tensor.float().reshape(-1)
    ref = reference.float().reshape(-1)
    denom = torch.linalg.vector_norm(flat) * torch.linalg.vector_norm(ref)
    cosine = float(torch.dot(flat, ref) / denom) if float(denom) > 0 else None
    return {
        "shape": list(tensor.shape),
        "dtype": str(tensor.dtype),
        "l2_norm": float(torch.linalg.vector_norm(flat)),
        "cosine_to_voice_a": cosine,
        "finite": bool(torch.isfinite(flat).all()),
    }


def sweep_voices(
    voice_a_path: str | Path,
    voice_b_path: str | Path,
    output_dir: str | Path,
    alphas: list[float],
    tensor_key: str = "voice",
) -> dict:
    a_path, b_path = Path(voice_a_path), Path(voice_b_path)
    destination = Path(output_dir)
    if a_path.resolve() == b_path.resolve():
        raise ValueError("Choose two distinct source voice files")
    if destination.resolve() in {a_path.resolve(), b_path.resolve()}:
        raise ValueError("Output directory cannot be a source file")
    if destination.exists() and any(destination.iterdir()):
        raise FileExistsError(f"Output directory must be empty: {destination}")
    if len(alphas) < 2 or len(set(alphas)) != len(alphas):
        raise ValueError("Provide at least two unique alpha values")
    if any(not math.isfinite(x) or x < 0 or x > 1 for x in alphas):
        raise ValueError("Every alpha must be finite and between 0 and 1")

    a = _load_voice(a_path, tensor_key)
    b = _load_voice(b_path, tensor_key)
    if a.shape != b.shape:
        raise ValueError(f"Voice embedding shape mismatch: {tuple(a.shape)} vs {tuple(b.shape)}")
    if a.dtype != b.dtype:
        raise ValueError(f"Voice embedding dtype mismatch: {a.dtype} vs {b.dtype}")

    destination.mkdir(parents=True, exist_ok=True)
    candidates = []
    for alpha in sorted(alphas):
        candidate = torch.lerp(a.float(), b.float(), alpha).to(dtype=a.dtype).contiguous()
        if not torch.isfinite(candidate.float()).all():
            raise ValueError(f"Interpolation produced non-finite values at alpha={alpha}")
        filename = f"voice-blend-{alpha:.3f}.safetensors"
        output_path = destination / filename
        if output_path.exists():
            raise FileExistsError(f"Refusing to overwrite existing candidate: {output_path}")
        save_file(
            {tensor_key: candidate},
            str(output_path),
            metadata={
                "operation": "linear_voice_embedding_interpolation",
                "voice_a_sha256": sha256_file(a_path),
                "voice_b_sha256": sha256_file(b_path),
                "alpha": str(alpha),
                "training": "none",
            },
        )
        candidates.append({
            "alpha": alpha,
            "file": filename,
            "sha256": sha256_file(output_path),
            **_tensor_summary(candidate, a),
        })

    manifest = {
        "experiment": "kokoro_training_free_voice_embedding_sweep",
        "training": "none",
        "tensor_key": tensor_key,
        "voice_a": {"file": a_path.name, "sha256": sha256_file(a_path)},
        "voice_b": {"file": b_path.name, "sha256": sha256_file(b_path)},
        "candidate_count": len(candidates),
        "candidates": candidates,
        "interpretation": (
            "Interpolation coefficients describe mathematical contribution only. "
            "They are not quality scores; compare generated audio with controlled listening tests."
        ),
    }
    manifest_path = destination / "manifest.json"
    manifest_path.write_text(json.dumps(manifest, indent=2) + "\n", encoding="utf-8")
    return manifest


def main() -> None:
    parser = argparse.ArgumentParser(description="Create a safe Kokoro voice-embedding candidate sweep")
    parser.add_argument("--voice-a", required=True, help="Baseline voice SafeTensors file")
    parser.add_argument("--voice-b", required=True, help="Target voice SafeTensors file")
    parser.add_argument("--output-dir", required=True, help="New or empty output directory")
    parser.add_argument(
        "--alphas",
        default="0.0,0.15,0.25,0.35,0.45,0.55,0.65,0.75,1.0",
        help="Comma-separated contribution values for voice B",
    )
    parser.add_argument("--tensor-key", default="voice")
    args = parser.parse_args()
    manifest = sweep_voices(
        args.voice_a, args.voice_b, args.output_dir, parse_alphas(args.alphas), args.tensor_key
    )
    print(json.dumps(manifest, indent=2))


if __name__ == "__main__":
    main()
