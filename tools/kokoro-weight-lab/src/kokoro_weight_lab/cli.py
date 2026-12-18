"""Safe, reversible tensor inspection and interpolation for Kokoro checkpoints.

Only SafeTensors files are accepted. The tool never executes checkpoint pickle
payloads and never overwrites an input file.
"""
from __future__ import annotations

import argparse
import hashlib
import json
import math
from pathlib import Path
from typing import Mapping

import torch
from safetensors.torch import load_file, save_file


def _load(path: str | Path) -> dict[str, torch.Tensor]:
    source = Path(path)
    if source.suffix.lower() != ".safetensors":
        raise ValueError("Only .safetensors files are accepted; pickle checkpoints are intentionally unsupported.")
    if not source.is_file():
        raise FileNotFoundError(source)
    tensors = load_file(str(source), device="cpu")
    if not tensors:
        raise ValueError(f"No tensors found in {source}")
    return tensors


def _sha256(path: Path) -> str:
    digest = hashlib.sha256()
    with path.open("rb") as stream:
        for chunk in iter(lambda: stream.read(1024 * 1024), b""):
            digest.update(chunk)
    return digest.hexdigest()


def inspect_file(path: str | Path) -> dict:
    source = Path(path)
    tensors = _load(source)
    rows = []
    total_parameters = 0
    for name, tensor in sorted(tensors.items()):
        count = tensor.numel()
        total_parameters += count
        row = {
            "name": name,
            "shape": list(tensor.shape),
            "dtype": str(tensor.dtype),
            "numel": count,
        }
        if tensor.is_floating_point() and count:
            values = tensor.float()
            row.update({
                "finite": bool(torch.isfinite(values).all().item()),
                "min": float(values.min().item()),
                "max": float(values.max().item()),
                "mean": float(values.mean().item()),
                "std": float(values.std(unbiased=False).item()),
            })
        rows.append(row)
    return {
        "file": str(source),
        "sha256": _sha256(source),
        "tensor_count": len(tensors),
        "parameter_count": total_parameters,
        "tensors": rows,
    }


def interpolate_tensors(
    base: Mapping[str, torch.Tensor],
    target: Mapping[str, torch.Tensor],
    alpha: float,
) -> dict[str, torch.Tensor]:
    """Return (1-alpha)*base + alpha*target after strict compatibility checks."""
    if not 0.0 <= alpha <= 1.0 or not math.isfinite(alpha):
        raise ValueError("alpha must be a finite number between 0 and 1")
    if set(base) != set(target):
        missing = sorted(set(base) - set(target))
        extra = sorted(set(target) - set(base))
        raise ValueError(f"Tensor keys differ. Missing in target: {missing[:8]}; extra in target: {extra[:8]}")
    output: dict[str, torch.Tensor] = {}
    for name in sorted(base):
        left, right = base[name], target[name]
        if left.shape != right.shape:
            raise ValueError(f"Shape mismatch for {name}: {tuple(left.shape)} vs {tuple(right.shape)}")
        if left.dtype != right.dtype:
            raise ValueError(f"Dtype mismatch for {name}: {left.dtype} vs {right.dtype}")
        if left.is_floating_point():
            mixed = torch.lerp(left.float(), right.float(), alpha).to(dtype=left.dtype)
            if not torch.isfinite(mixed.float()).all():
                raise ValueError(f"Interpolation produced non-finite values for {name}")
            output[name] = mixed.contiguous()
        else:
            if not torch.equal(left, right):
                raise ValueError(f"Non-floating tensor {name} differs; refusing ambiguous merge")
            output[name] = left.contiguous()
    return output


def blend_files(base_path: str, target_path: str, output_path: str, alpha: float) -> dict:
    destination = Path(output_path)
    if destination.suffix.lower() != ".safetensors":
        raise ValueError("Output must end in .safetensors")
    if destination.resolve() in {Path(base_path).resolve(), Path(target_path).resolve()}:
        raise ValueError("Output must be a new path; input checkpoints are immutable")
    base = _load(base_path)
    target = _load(target_path)
    merged = interpolate_tensors(base, target, alpha)
    destination.parent.mkdir(parents=True, exist_ok=True)
    save_file(merged, str(destination), metadata={
        "operation": "linear_interpolation",
        "base": Path(base_path).name,
        "target": Path(target_path).name,
        "alpha": str(alpha),
        "training": "none",
    })
    return {
        "output": str(destination),
        "sha256": _sha256(destination),
        "tensor_count": len(merged),
        "alpha": alpha,
        "operation": "training-free linear interpolation; quality not guaranteed",
    }


def build_parser() -> argparse.ArgumentParser:
    parser = argparse.ArgumentParser(prog="kokoro-weight-lab", description="Training-free Kokoro-82M weight experiments")
    commands = parser.add_subparsers(dest="command", required=True)

    inspect_cmd = commands.add_parser("inspect", help="Inspect tensor names, shapes, dtypes and numeric health")
    inspect_cmd.add_argument("checkpoint", help="SafeTensors model or voice file")
    inspect_cmd.add_argument("--json", action="store_true", help="Print machine-readable JSON")

    blend_cmd = commands.add_parser("blend", help="Interpolate two compatible full model or voice checkpoints")
    blend_cmd.add_argument("--base", required=True, help="Baseline .safetensors file")
    blend_cmd.add_argument("--target", required=True, help="Compatible target .safetensors file")
    blend_cmd.add_argument("--alpha", type=float, required=True, help="Interpolation amount from 0 (base) to 1 (target)")
    blend_cmd.add_argument("--output", required=True, help="New output .safetensors path")

    voice_cmd = commands.add_parser("blend-voices", help="Blend two compatible Kokoro voice embedding files")
    voice_cmd.add_argument("--voice-a", required=True, help="First voice .safetensors file")
    voice_cmd.add_argument("--voice-b", required=True, help="Second voice .safetensors file")
    voice_cmd.add_argument("--alpha", type=float, default=0.5, help="Contribution of voice B, from 0 to 1")
    voice_cmd.add_argument("--output", required=True, help="New output voice .safetensors path")
    voice_cmd.add_argument("--tensor-key", default="voice", help="Embedding tensor key (default: voice)")

    return parser


def main() -> None:
    args = build_parser().parse_args()
    if args.command == "inspect":
        report = inspect_file(args.checkpoint)
        print(json.dumps(report if args.json else {k: v for k, v in report.items() if k != "tensors"}, indent=2))
        if not args.json:
            for item in report["tensors"]:
                print(f'{item["name"]}: shape={item["shape"]} dtype={item["dtype"]} n={item["numel"]}')
        return

    if args.command == "blend":
        result = blend_files(args.base, args.target, args.output, args.alpha)
        print(json.dumps(result, indent=2))
        return

    if args.command == "blend-voices":
        left, right = _load(args.voice_a), _load(args.voice_b)
        key = args.tensor_key
        if key not in left or key not in right:
            raise ValueError(f"Both voice files must contain tensor key {key!r}")
        blended = interpolate_tensors({key: left[key]}, {key: right[key]}, args.alpha)
        destination = Path(args.output)
        if destination.suffix.lower() != ".safetensors":
            raise ValueError("Output must end in .safetensors")
        if destination.resolve() in {Path(args.voice_a).resolve(), Path(args.voice_b).resolve()}:
            raise ValueError("Output must be a new path; source voices are immutable")
        destination.parent.mkdir(parents=True, exist_ok=True)
        save_file(blended, str(destination), metadata={
            "operation": "voice_embedding_interpolation",
            "voice_a": Path(args.voice_a).name,
            "voice_b": Path(args.voice_b).name,
            "alpha": str(args.alpha),
            "training": "none",
            "warning": "Experimental blend; listen-test before use",
        })
        print(json.dumps({
            "output": str(destination),
            "sha256": _sha256(destination),
            "tensor_key": key,
            "shape": list(blended[key].shape),
            "alpha": args.alpha,
            "training": "none",
            "quality_claim": "not evaluated; listening tests required",
        }, indent=2))


if __name__ == "__main__":
    main()
