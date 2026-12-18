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
    p.write_text("text,phonemes,notes\\nAURORA,ɔːˈrɔːrə,brand\\n", encoding="utf-8")
    assert mod.load_overrides(p)["AURORA"] == "ɔːˈrɔːrə"

def test_streaming_importer_safe_ids():
    mod = load("00_stream_hf_speaker")
    assert mod.safe_id("speaker 1/utt:02") == "speaker_1_utt_02"
    assert mod.safe_id("...") == "utterance"

def test_streaming_importer_audio_decoder_and_legacy_payloads():
    import numpy as np
    mod = load("00_stream_hf_speaker")
    class Samples:
        data = np.ones((1, 240), dtype=np.float32)
        sample_rate = 24000
    class Decoder:
        def get_all_samples(self):
            return Samples()
    data, sr = mod.extract_waveform_and_sr(Decoder())
    assert sr == 24000 and data.shape == (1, 240)
    data, sr = mod.extract_waveform_and_sr({"array": np.ones(240), "sampling_rate": 24000})
    assert sr == 24000 and data.shape == (240,)

def test_streaming_importer_rejects_bad_audio_payloads():
    import pytest
    mod = load("00_stream_hf_speaker")
    with pytest.raises(ValueError, match="sample_rate"):
        mod.extract_waveform_and_sr({"array": [0.1], "sampling_rate": 0})
    with pytest.raises(TypeError, match="Unsupported audio payload"):
        mod.extract_waveform_and_sr(None)

def test_coverage_duration_supports_decoder_and_legacy():
    import numpy as np
    mod = load("06_audit_hf_speaker_coverage")
    class Samples:
        data = np.zeros((1, 24000), dtype=np.float32)
        sample_rate = 24000
    class Decoder:
        def get_all_samples(self):
            return Samples()
    assert mod.duration_seconds(Decoder()) == 1.0
    assert mod.duration_seconds({"array": np.zeros(48000), "sampling_rate": 24000}) == 2.0

def test_multi_speaker_coverage_duration_helper_and_report_contract():
    import numpy as np
    mod = load("08_audit_hf_speaker_candidates")
    class Samples:
        data = np.zeros((1, 48000), dtype=np.float32)
        sample_rate = 24000
    class Decoder:
        def get_all_samples(self):
            return Samples()
    assert mod.duration_seconds(Decoder()) == 2.0
    assert mod.duration_seconds({"array": np.zeros(24000), "sampling_rate": 24000}) == 1.0
