from pathlib import Path

import pytest
import torch
from safetensors.torch import load_file, save_file

from kokoro_weight_lab.embedding_sweep import parse_alphas, sweep_voices


def _voices(tmp_path: Path):
    a = tmp_path / "a.safetensors"
    b = tmp_path / "b.safetensors"
    save_file({"voice": torch.zeros(2, 3)}, str(a))
    save_file({"voice": torch.ones(2, 3)}, str(b))
    return a, b


def test_parse_alphas_sorts_and_validates():
    assert parse_alphas("1, 0.5, 0") == [0.0, 0.5, 1.0]
    with pytest.raises(ValueError):
        parse_alphas("0.2,0.2")
    with pytest.raises(ValueError):
        parse_alphas("0,1.2")
    with pytest.raises(ValueError):
        parse_alphas("0.5")


def test_sweep_writes_candidates_manifest_and_preserves_sources(tmp_path: Path):
    a, b = _voices(tmp_path)
    before_a, before_b = a.read_bytes(), b.read_bytes()
    output = tmp_path / "sweep"
    manifest = sweep_voices(a, b, output, [0.0, 0.5, 1.0])

    assert manifest["training"] == "none"
    assert manifest["candidate_count"] == 3
    assert [row["alpha"] for row in manifest["candidates"]] == [0.0, 0.5, 1.0]
    assert a.read_bytes() == before_a
    assert b.read_bytes() == before_b
    assert (output / "manifest.json").is_file()

    first = load_file(str(output / "voice-blend-0.000.safetensors"))["voice"]
    middle = load_file(str(output / "voice-blend-0.500.safetensors"))["voice"]
    last = load_file(str(output / "voice-blend-1.000.safetensors"))["voice"]
    assert torch.equal(first, torch.zeros(2, 3))
    assert torch.equal(middle, torch.full((2, 3), 0.5))
    assert torch.equal(last, torch.ones(2, 3))


def test_sweep_refuses_nonempty_output_directory(tmp_path: Path):
    a, b = _voices(tmp_path)
    output = tmp_path / "sweep"
    output.mkdir()
    (output / "keep.txt").write_text("do not overwrite")
    with pytest.raises(FileExistsError):
        sweep_voices(a, b, output, [0.0, 1.0])


def test_sweep_rejects_incompatible_shapes(tmp_path: Path):
    a, b = _voices(tmp_path)
    save_file({"voice": torch.ones(3, 2)}, str(b))
    with pytest.raises(ValueError, match="shape mismatch"):
        sweep_voices(a, b, tmp_path / "out", [0.0, 1.0])
