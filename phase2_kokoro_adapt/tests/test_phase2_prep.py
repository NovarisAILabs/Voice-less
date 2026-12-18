import importlib.util
from pathlib import Path
import sys

ROOT = Path(__file__).resolve().parents[1]
sys.path.insert(0, str(ROOT / "scripts"))

def load(name):
    spec = importlib.util.spec_from_file_location(name, ROOT / "scripts" / f"{name}.py")
    mod = importlib.util.module_from_spec(spec); spec.loader.exec_module(mod); return mod

def test_split_bucket_is_deterministic():
    mod = load("05_make_splits")
    assert mod.bucket("speaker-a", "utt-001", "seed") == mod.bucket("speaker-a", "utt-001", "seed")
    assert mod.bucket("speaker-a", "utt-001", "seed") != mod.bucket("speaker-a", "utt-002", "seed")

def test_license_truthy_is_strict():
    mod = load("01_license_and_manifest")
    assert mod.truthy("TRUE")
    assert mod.truthy("yes")
    assert not mod.truthy("pending")
    assert not mod.truthy("")

def test_audio_peak_dbfs_handles_silence():
    import numpy as np
    mod = load("02_qc_and_normalize")
    assert mod.dbfs(np.zeros(32, dtype=np.float32)) < -200

def test_lexicon_override_loader(tmp_path):
    mod = load("03_phonemize")
    p = tmp_path / "lexicon.csv"
    p.write_text("text,phonemes,notes\nAURORA,ɔːˈrɔːrə,brand\n", encoding="utf-8")
    assert mod.load_overrides(p)["AURORA"] == "ɔːˈrɔːrə"

def test_streaming_importer_safe_ids():
    mod = load("00_stream_hf_speaker")
    assert mod.safe_id("speaker 1/utt:02") == "speaker_1_utt_02"
    assert mod.safe_id("...") == "utterance"


def test_streaming_importer_rejects_missing_sample_rate():
    mod = load("00_stream_hf_speaker")
    assert mod.audio_sample_rate({"sampling_rate": 24000}) == 24000
    import pytest
    with pytest.raises(ValueError, match="sampling_rate"):
        mod.audio_sample_rate({"sampling_rate": 0})
    with pytest.raises(ValueError, match="sampling_rate"):
        mod.audio_sample_rate({})
