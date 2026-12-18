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
