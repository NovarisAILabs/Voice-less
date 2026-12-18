import numpy as np

from kokoro_weight_lab.listening_refinement import (
    gentle_deess,
    loudness_match,
    soften_high_shelf,
)


def test_loudness_match_targets_level_and_respects_peak_ceiling():
    sample_rate = 24000
    time = np.arange(sample_rate * 2) / sample_rate
    audio = (0.08 * np.sin(2 * np.pi * 440 * time)).astype(np.float32)

    matched, report = loudness_match(audio, sample_rate)

    assert abs(report["output_lufs"] - (-18.0)) < 0.2
    assert report["output_peak_dbfs"] <= -1.5
    assert matched.shape == audio.shape


def test_high_shelf_softening_reduces_high_frequency_energy():
    sample_rate = 24000
    time = np.arange(sample_rate) / sample_rate
    low = np.sin(2 * np.pi * 1000 * time)
    high = np.sin(2 * np.pi * 7500 * time)
    audio = (0.2 * low + 0.2 * high).astype(np.float32)

    softened = soften_high_shelf(audio, sample_rate)

    # The filter must preserve a usable signal while reducing upper-band energy.
    assert np.isfinite(softened).all()
    assert np.sqrt(np.mean(softened**2)) < np.sqrt(np.mean(audio**2))


def test_dynamic_deesser_reduces_sibilance_band_without_nan():
    sample_rate = 24000
    time = np.arange(sample_rate) / sample_rate
    audio = (0.3 * np.sin(2 * np.pi * 6500 * time)).astype(np.float32)

    processed = gentle_deess(audio, sample_rate)

    assert np.isfinite(processed).all()
    assert np.sqrt(np.mean(processed**2)) < np.sqrt(np.mean(audio**2))
