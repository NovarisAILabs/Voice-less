# ARTEMIS Android smoke testing for Voiceless

This repository integrates [Google ARTEMIS](https://github.com/google/artemis) as an **optional developer-side Android QA tool**. ARTEMIS is not an Android dependency and is not packaged into the Voiceless APK.

## What it checks

The helper script installs the locally built debug APK on one explicitly connected and authorized Android device, launches Voiceless, then asks ARTEMIS to inspect the app's visible UI for launch failures, blank screens, crash dialogs, and obvious navigation/rendering problems. ARTEMIS can capture a trace and screenshots for review.

This is an exploratory smoke test, not a replacement for the Gradle unit tests or a full accessibility/security review. The GitHub-hosted APK workflow remains independent because a hosted runner does not have your personal phone attached.

## Requirements and installation

- A development computer running macOS, Linux, or Windows/WSL with Bash.
- Android Platform Tools (`adb`) and exactly one connected, authorized Android phone or emulator.
- Python 3.12+, `uv`, and a local clone of the official [google/artemis](https://github.com/google/artemis) repository.
- ARTEMIS configured with a supported model-provider credential on the computer running ARTEMIS.
- A built debug APK at `app/build/outputs/apk/debug/app-debug.apk`, or set `VOICLESS_APK` to another APK path.

Install ARTEMIS using the official project's [Quick Start](https://github.com/google/artemis#quick-start). Do not copy provider API keys into this repository.

## Run a Voiceless smoke test

From the Voiceless repository root:

```bash
bash scripts/artemis/voiceless-smoke.sh
```

Set the ARTEMIS checkout location if it is not already in the default location:

```bash
ARTEMIS_DIR="$HOME/src/artemis" bash scripts/artemis/voiceless-smoke.sh
```

Optional environment variables:

| Variable | Default | Purpose |
| --- | --- | --- |
| `ARTEMIS_DIR` | `$HOME/src/artemis` | Local clone of google/artemis |
| `ARTEMIS_PROFILE` | `flash` | ARTEMIS execution profile (`flash` or `pro`) |
| `VOICLESS_APK` | `app/build/outputs/apk/debug/app-debug.apk` | APK to install |
| `VOICLESS_APP_ID` | `com.aistudio.aurora.k7m9xp` | Android application ID |

The script stops unless exactly one Android device is connected and its ADB state is `device` (authorized and online). It does not choose a phone silently.

## Optional Codex MCP connection

ARTEMIS also provides an MCP server. To connect it to Codex on the development computer, follow the official [MCP setup guide](https://github.com/google/artemis#2-manual-configuration-optional) and add a local configuration using the actual path to your ARTEMIS checkout:

```toml
[mcp_servers.artemis]
command = "/ABSOLUTE/PATH/TO/artemis/.venv/bin/python"
args = ["-m", "mcp_server"]
cwd = "/ABSOLUTE/PATH/TO/artemis"

[mcp_servers.artemis.env]
PYTHONUNBUFFERED = "1"
PYTHONPATH = "/ABSOLUTE/PATH/TO/artemis"
```

Replace the placeholder paths locally. Do not commit machine-specific MCP configuration or credentials.

## Safety and privacy

- Use a test device/profile where possible. ARTEMIS may inspect screenshots and screen hierarchy, and the configured model provider may receive screen content.
- Close private apps and hide personal notifications before starting.
- Keep the phone unlocked and review its screen while the test runs.
- The smoke-test prompt avoids sending messages, making calls, changing settings, opening private data, or accepting permissions automatically.
- ARTEMIS may install its own accessibility helper on the test device as part of its setup. Review the official project documentation and its on-device accessibility entry before enabling it; uninstall it using ARTEMIS's documented helper command when no longer needed.
- Never commit API keys, test-account passwords, screenshots containing private information, or ARTEMIS local configuration.

## What this does not do

- It does not remotely connect to a phone that is not attached to the ARTEMIS host.
- It does not run ARTEMIS in GitHub Actions or add ARTEMIS libraries to the production APK.
- It does not prove every feature works. It produces a reviewable exploratory smoke-test trace; physical-device verification still depends on the connected device and the test result.
