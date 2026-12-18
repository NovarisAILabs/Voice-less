"""Create loudness-matched and gently de-brightened Kokoro listening copies.

The source WAVs are immutable. This is a listening aid, not a claim that DSP
adds natural emotion or fixes synthesis artifacts.
"""
from __future__ import annotations

import argparse
import json
from pathlib import Path

import numpy as np
import pyloudnorm as pyln
import soundfile as sf
from scipy.signal import butter, lfilter, sosfilt


TARGET_LUFS = -18.0
PEAK_CEILING_DBFS = -1.5
SHELF_START_HZ = 6500.0
SHELF_ATTENUATION_DB = -2.0
DEESS_LOW_HZ = 5000.0
DEESS_HIGH_HZ = 8000.0
DEESS_MAX_REDUCTION = 0.35


def loudness_match(samples: np.ndarray, sample_rate: int) -> tuple[np.ndarray, dict]:
    meter = pyln.Meter(sample_rate)
    measured = float(meter.integrated_loudness(samples))
    if not np.isfinite(measured):
        raise ValueError("Audio has invalid integrated loudness")
    gain_db = TARGET_LUFS - measured
    output = samples * (10.0 ** (gain_db / 20.0))
    ceiling = 10.0 ** (PEAK_CEILING_DBFS / 20.0)
    peak_before_guard = float(np.max(np.abs(output))) if output.size else 0.0
    peak_guard_gain = min(1.0, ceiling / peak_before_guard) if peak_before_guard else 1.0
    output = output * peak_guard_gain
    final_lufs = float(meter.integrated_loudness(output))
    peak = float(np.max(np.abs(output))) if output.size else 0.0
    return output.astype(np.float32), {
        "input_lufs": round(measured, 2),
        "gain_db": round(gain_db, 2),
        "peak_guard_applied": peak_guard_gain < 1.0,
        "output_lufs": round(final_lufs, 2),
        "output_peak_dbfs": round(20.0 * np.log10(max(peak, 1e-12)), 2),
    }


def soften_high_shelf(samples: np.ndarray, sample_rate: int) -> np.ndarray:
    """Apply a gentle -2 dB high shelf from about 6.5 kHz; preserve lower band."""
    if sample_rate <= 2 * SHELF_START_HZ:
        raise ValueError("Sample rate is too low for the requested high-shelf filter")
    highpass = butter(2, SHELF_START_HZ, btype="highpass", fs=sample_rate, output="sos")
    high_band = sosfilt(highpass, samples)
    attenuation = 10.0 ** (SHELF_ATTENUATION_DB / 20.0)
    return (samples + (attenuation - 1.0) * high_band).astype(np.float32)


def gentle_deess(samples: np.ndarray, sample_rate: int) -> np.ndarray:
    """Apply level-dependent attenuation to the 5–8 kHz sibilance band."""
    if sample_rate <= 2 * DEESS_HIGH_HZ:
        raise ValueError("Sample rate is too low for the requested de-essing band")
    bandpass = butter(3, [DEESS_LOW_HZ, DEESS_HIGH_HZ], btype="bandpass", fs=sample_rate, output="sos")
    sibilance = sosfilt(bandpass, samples)
    smoothing = np.exp(-1.0 / (sample_rate * 0.012))
    envelope = lfilter([1.0 - smoothing], [1.0, -smoothing], np.abs(sibilance))
    threshold = 0.018
    amount = np.clip((envelope - threshold) / (threshold * 2.0), 0.0, 1.0)
    reduction = DEESS_MAX_REDUCTION * amount
    return (samples - sibilance * reduction).astype(np.float32)


def process_tree(source_dir: Path, output_dir: Path) -> dict:
    output_dir.mkdir(parents=True, exist_ok=True)
    metrics = []
    for source in sorted(source_dir.glob("*.wav")):
        audio, sample_rate = sf.read(source, dtype="float32", always_2d=True)
        # Keep channel handling explicit and apply identical processing per channel.
        base = np.column_stack([
            loudness_match(audio[:, channel], sample_rate)[0]
            for channel in range(audio.shape[1])
        ])
        base_path = output_dir / source.name
        sf.write(base_path, base, sample_rate, subtype="PCM_16")
        row = {
            "source": str(source),
            "matched": str(base_path),
            "sample_rate_hz": sample_rate,
            "channels": int(audio.shape[1]),
            "target_lufs": TARGET_LUFS,
            "peak_ceiling_dbfs": PEAK_CEILING_DBFS,
            "matched_channels": [
                loudness_match(audio[:, channel], sample_rate)[1]
                for channel in range(audio.shape[1])
            ],
        }
        if "__expressive" in source.name:
            softened = np.column_stack([
                soften_high_shelf(gentle_deess(base[:, channel], sample_rate), sample_rate)
                for channel in range(base.shape[1])
            ])
            # Re-match after EQ so brightness is not confused with playback level.
            softened = np.column_stack([
                loudness_match(softened[:, channel], sample_rate)[0]
                for channel in range(softened.shape[1])
            ])
            softened_path = output_dir / f"{source.stem}__softened.wav"
            sf.write(softened_path, softened, sample_rate, subtype="PCM_16")
            row["softened_alternative"] = str(softened_path)
            row["softening"] = {
                "type": "gentle dynamic de-essing plus high-shelf attenuation",
                "de_ess_band_hz": [DEESS_LOW_HZ, DEESS_HIGH_HZ],
                "de_ess_max_reduction_fraction": DEESS_MAX_REDUCTION,
                "start_hz": SHELF_START_HZ,
                "attenuation_db": SHELF_ATTENUATION_DB,
                "note": "Optional A/B listening variant; not an automatic production default."
            }
        metrics.append(row)

    report = {
        "purpose": "Loudness-matched listening copies and optional expressive-take de-brightening.",
        "profiles": {
            "narration": {
                "case": "neutral_long",
                "human_feedback_clip": 4,
                "recommendation": "Preferred calm narration/explainer profile."
            },
            "assistant_prompts": {
                "case": "punctuation",
                "human_feedback_clip": 6,
                "recommendation": "Preferred concise checklist/instruction profile."
            },
            "expressive": {
                "case": "expressive",
                "human_feedback_clips": [5, 7],
                "recommendation": "Keep as experimental; compare original and softened alternatives."
            }
        },
        "normalization": {
            "target_integrated_lufs": TARGET_LUFS,
            "sample_peak_ceiling_dbfs": PEAK_CEILING_DBFS,
            "note": "Peak limiting may reduce final integrated LUFS; per-channel measurements are recorded."
        },
        "softening": {
            "de_ess_band_hz": [DEESS_LOW_HZ, DEESS_HIGH_HZ],
            "de_ess_max_reduction_fraction": DEESS_MAX_REDUCTION,
            "high_shelf_start_hz": SHELF_START_HZ,
            "attenuation_db": SHELF_ATTENUATION_DB,
            "applied_only_to_case": "expressive",
            "note": "A/B variant only; listen for dullness and consonant loss."
        },
        "samples": metrics
    }
    (output_dir / "listening-refinement-report.json").write_text(json.dumps(report, indent=2))
    return report


def main() -> None:
    parser = argparse.ArgumentParser()
    parser.add_argument("--input-dir", type=Path, required=True)
    parser.add_argument("--output-dir", type=Path, required=True)
    args = parser.parse_args()
    report = process_tree(args.input_dir, args.output_dir)
    print(json.dumps({
        "processed": len(report["samples"]),
        "softened_alternatives": sum("softened_alternative" in item for item in report["samples"]),
        "output_dir": str(args.output_dir),
    }, indent=2))


if __name__ == "__main__":
    main()
