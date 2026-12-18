from pathlib import Path

import pytest
import torch
from safetensors.torch import load_file, save_file

from kokoro_weight_lab.cli import blend_files, interpolate_tensors


def test_interpolation_is_exact_at_endpoints():
    a = {"weight": torch.tensor([0.0, 2.0]), "counter": torch.tensor([1], dtype=torch.int64)}
    b = {"weight": torch.tensor([4.0, 6.0]), "counter": torch.tensor([1], dtype=torch.int64)}
    assert torch.equal(interpolate_tensors(a, b, 0.0)["weight"], a["weight"])
    assert torch.equal(interpolate_tensors(a, b, 1.0)["weight"], b["weight"])
    assert torch.equal(interpolate_tensors(a, b, 0.5)["weight"], torch.tensor([2.0, 4.0]))


@pytest.mark.parametrize("alpha", [-0.1, 1.1, float("nan")])
def test_invalid_alpha_is_rejected(alpha):
    tensors = {"weight": torch.ones(2)}
    with pytest.raises(ValueError):
        interpolate_tensors(tensors, tensors, alpha)


def test_mismatched_shapes_are_rejected():
    with pytest.raises(ValueError, match="Shape mismatch"):
        interpolate_tensors({"x": torch.ones(2)}, {"x": torch.ones(3)}, 0.5)


def test_mismatched_keys_are_rejected():
    with pytest.raises(ValueError, match="Tensor keys differ"):
        interpolate_tensors({"x": torch.ones(2)}, {"y": torch.ones(2)}, 0.5)


def test_output_is_new_file_and_inputs_unchanged(tmp_path: Path):
    a_path, b_path, out_path = tmp_path / "a.safetensors", tmp_path / "b.safetensors", tmp_path / "out.safetensors"
    save_file({"voice": torch.zeros(2, 3)}, str(a_path))
    save_file({"voice": torch.ones(2, 3)}, str(b_path))
    before_a, before_b = a_path.read_bytes(), b_path.read_bytes()
    result = blend_files(str(a_path), str(b_path), str(out_path), 0.25)
    assert out_path.exists()
    assert torch.allclose(load_file(str(out_path))["voice"], torch.full((2, 3), 0.25))
    assert a_path.read_bytes() == before_a
    assert b_path.read_bytes() == before_b
    assert result["tensor_count"] == 1


def test_pickle_checkpoint_is_rejected(tmp_path: Path):
    path = tmp_path / "unsafe.pth"
    path.write_bytes(b"not a safetensors file")
    with pytest.raises(ValueError, match="Only .safetensors"):
        from kokoro_weight_lab.cli import _load
        _load(path)
