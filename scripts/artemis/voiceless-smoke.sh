#!/usr/bin/env bash
set -Eeuo pipefail

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/../.." && pwd)"
ARTEMIS_DIR="${ARTEMIS_DIR:-$HOME/src/artemis}"
ARTEMIS_PROFILE="${ARTEMIS_PROFILE:-flash}"
APK_PATH="${VOICLESS_APK:-$ROOT_DIR/app/build/outputs/apk/debug/app-debug.apk}"
APP_ID="${VOICLESS_APP_ID:-com.aistudio.aurora.k7m9xp}"
ACTIVITY="$APP_ID/com.example.MainActivity"

fail() {
  printf 'ERROR: %s\n' "$*" >&2
  exit 1
}

command -v adb >/dev/null 2>&1 || fail "adb is not installed or is not on PATH."
command -v uv >/dev/null 2>&1 || fail "uv is required. Install it using the official Astral instructions."
[[ -d "$ARTEMIS_DIR" ]] || fail "ARTEMIS checkout not found at '$ARTEMIS_DIR'. Set ARTEMIS_DIR to your google/artemis clone."
[[ -f "$ARTEMIS_DIR/pyproject.toml" ]] || fail "ARTEMIS_DIR does not look like the google/artemis project root."
[[ -f "$APK_PATH" ]] || fail "Debug APK not found at '$APK_PATH'. Build it first with ./gradlew assembleDebug."
case "$ARTEMIS_PROFILE" in
  flash|pro) ;;
  *) fail "ARTEMIS_PROFILE must be 'flash' or 'pro'." ;;
esac

DEVICE_ROWS="$(adb devices | awk 'NR > 1 && NF >= 2 && $1 != "" { print $1, $2 }')"
DEVICE_COUNT="$(printf '%s\n' "$DEVICE_ROWS" | awk 'NF { count++ } END { print count+0 }')"
DEVICE_STATE="$(printf '%s\n' "$DEVICE_ROWS" | awk 'NF { print $2; exit }')"
[[ "$DEVICE_COUNT" -eq 1 && "$DEVICE_STATE" == "device" ]] || {
  printf 'ADB devices and states:\n%s\n' "${DEVICE_ROWS:-<none>}" >&2
  fail "Connect and authorize exactly one Android device, then run this script again."
}
DEVICE_SERIAL="$(printf '%s\n' "$DEVICE_ROWS" | awk 'NF { print $1; exit }')"

printf 'Installing Voiceless debug APK on %s...\n' "$DEVICE_SERIAL"
adb -s "$DEVICE_SERIAL" install -r "$APK_PATH"
adb -s "$DEVICE_SERIAL" shell am force-stop "$APP_ID" >/dev/null 2>&1 || true
adb -s "$DEVICE_SERIAL" shell am start -n "$ACTIVITY"
sleep 3

TASK='Inspect the currently open Voiceless app. Verify that its first screen renders, that there is no crash dialog or blank screen, and that visible navigation controls respond when inspected. Do not send messages, place calls, open personal content, change device settings, create reminders or alarms, submit forms, or accept/deny permissions automatically. If a permission prompt appears, stop and report it without choosing. Capture a screenshot and return a concise pass/fail report with any visible errors.'

printf '\nStarting ARTEMIS (%s profile) for %s...\n' "$ARTEMIS_PROFILE" "$APP_ID"
cd "$ARTEMIS_DIR"
uv run artemis run "$TASK" --profile "$ARTEMIS_PROFILE"
