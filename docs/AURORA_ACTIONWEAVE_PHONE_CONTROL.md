# AURORA Phone Control Expansion & ActionWeave

## Product direction

Phone Control is an extensible device-and-app capability layer, not a fixed list of voice commands. AURORA should expose every action that is legitimately available through Android APIs, installed-app integrations, user-enabled accessibility/assistant facilities, and connected services. Capabilities are discovered or registered by adapters; the planner must not assume that every phone, Android version, app, language, or region supports every action.

## Research baseline

- Gemini Device assistance documents alarms/timers, app launching, notification reading/replies, media control, selected settings, camera and device status. Some actions depend on being the default assistant and on additional notification/settings permissions.
- Gemini screen automation is a separate, constrained feature with device, app, age and region eligibility requirements; it is not a general permission to automate every app.
- Siri combines system actions with app integrations and contextual on-screen understanding.
- Alexa emphasizes routines, compatible smart-home devices, media, lists and communication.
- Android App Actions, intents and shortcuts allow apps to expose their own capabilities to assistants.

References:
- https://support.google.com/android/answer/15235441
- https://support.google.com/gemini/answer/16940971
- https://developer.apple.com/design/human-interface-guidelines/siri
- https://developer.android.com/develop/devices/assistant/overview
- https://developer.android.com/develop/devices/assistant/get-started

## Capability coverage map

The capability catalogue should be adapter-driven and cover these families where the device/app permits them:

1. Device state and settings: Wi-Fi/internet panels, Bluetooth, sound/volume, display/brightness panels, battery saver, flashlight, rotation, Do Not Disturb, location settings, accessibility settings, device status and supported quick settings.
2. Time and organization: alarms, timers, stopwatch, calendar events, reminders, tasks, notes, lists and focus sessions.
3. Communication: dialer handoff, SMS/message drafts, supported messaging app integrations, notification summaries/replies where explicitly authorized, contacts and user-approved call reminders.
4. Media and capture: play/pause/next/previous, volume, camera launch, photo/video capture where supported, screenshot/share sheet, audio output selection and media search.
5. Apps and content: launch installed apps, resolve app shortcuts/deep links, search within apps through official integrations, share content, open URLs and pass content through Android Sharesheet.
6. Accessibility and context: selected text/screen context through explicit user invocation, voice access support, accessibility actions only after the user enables the service, and app-specific accessible workflows.
7. Connected world: smart-home devices, speakers, calendars, mail, maps, music and other MCP/OAuth integrations the user has connected.
8. Multi-app workflows: compose several capabilities into one dependency graph, with previews, approvals, verification, retry and resume.

Every capability must declare provider, availability, required permissions, risk, verification support and undo support. Missing adapters should produce a clear "not available on this device/app" result rather than a fabricated success.

## New differentiator: ActionWeave — living task threads

ActionWeave turns a natural-language goal into a dependency graph of capability steps. Unlike a one-shot command queue, each task is a persistent thread with:

- A live progress graph and a durable checkpoint after each completed step.
- Explicit approval gates for external or sensitive effects.
- Dependency-aware scheduling, so later steps cannot run early.
- Evidence/result summaries for completed steps.
- Failure isolation and step-level retry without replaying successful steps.
- Pause/resume/cancel state transitions.
- Optional promotion of a successful thread into an editable reusable workflow.

The distinctive design is the continuity thread: intent, plan, approvals, results and recovery state remain attached to the same task across app handoffs. This is a proposed AURORA differentiator; no claim is made that no other product has ever implemented any similar concept.

## Implemented in this commit

- Added a unified capability catalogue for every currently registered native phone action, launchable apps discovered through Android's launcher intent, and connected MCP tools.
- Added a live Android-backed registry, refresh/search helpers, AI runtime-context inventory, and ActionWeave capability conversion.
- Gemini receives the currently discovered capability inventory during runtime planning. Installed launcher apps can be opened by discovered app label through the existing approval-gated `launch_app` action.
- ActionWeave can now create a validated task thread from the live capability catalogue, rejects missing/unavailable capabilities, and automatically applies approval gates to external/sensitive steps.
- Exposed the live catalogue from the app container and ViewModel; the Universal Workspace now shows discovered Android actions, installed apps and connected tools.
- Added launcher-intent package visibility only; no broad QUERY_ALL_PACKAGES permission is requested.
- Connected MCP connection changes to catalogue refresh. ActionWeave marks remote MCP steps as approval-required; the ordinary direct MCP tool-call loop still needs per-call approval enforcement before all remote side effects can be described as gated.

- Added a pure Kotlin ActionWeave task-thread model and state engine.
- Added dependency validation, including missing-step and cycle detection.
- Added readiness calculation, approval-gated execution transitions, result checkpoints, failure/retry, pause/resume and cancellation.
- Added unit tests for dependency ordering, approval gates, checkpoint preservation, retries, validation and resume.

## Remaining integration work

The registry is now discoverable in Universal Workspace, but the full device-control rollout still needs:
- Capability-specific execution adapters for external MCP tools and additional Android intents beyond the currently implemented native action set.
- Extend the current AI context inventory into a structured ActionWeave planner that emits dependency graphs and passes them through `ActionWeaveEngine.createThread` before execution.
- Persist ActionWeave threads locally and add a live task-thread UI with plan preview, approvals, progress, evidence and recovery.
- Add Android-version/device checks and runtime permission requests at the UI boundary.
- Add app-specific integrations only through official APIs, intents, shortcuts or explicitly enabled accessibility services.
- Run Android CI and physical-device tests, especially on the target Infinix device.

## Safety and platform boundaries

- Android permissions are requested by the app/user-facing UI; AI cannot grant them.
- No silent sending, purchasing, posting, account/security changes, or external communications.
- Calls and messages hand off to the system app for final user action.
- Accessibility is opt-in and must never be used to defeat app security, CAPTCHA, payment confirmation or account protections.
- No credential scraping, hidden recording, or covert background control.
- If Android or an app does not expose a supported API, AURORA must say so and offer a user-controlled handoff.


## Agency Agents + adapter provisioning

- The existing `msitarzewski/agency-agents` catalogue is already synchronized into AURORA's agent store, and Jarvis Agency Director can select and run a small sequential specialist squad.
- `ActionWeaveAgencyCoordinator` now connects that director to task-thread creation. The selected specialist IDs are attached to the ActionWeave thread, alongside the specialist brief and rationale returned by the squad.
- Specialist agents can advise, plan and review. They do not receive Android permission grants and do not directly execute phone actions.
- `ActionWeaveAdapterProvisioner` adds a closed, reviewed adapter catalogue and a deterministic provisioning decision: ready, user consent required, Android runtime permission required, special Settings access required, remote-config disabled, app update required, or unsupported.
- The permission plan is deliberately staged: AURORA first explains the adapter and asks for in-app consent; then it launches the official Android permission prompt or relevant Settings screen; after the user responds, AURORA must re-check the OS state before execution.
- Remote config may enable/disable a shipped adapter. It cannot invent adapter code, add AndroidManifest declarations, grant permissions, or override a denial. A missing adapter or missing manifest declaration requires a reviewed APK/app update (or a supported dynamic-feature delivery flow).
- Only adapter IDs and permission names in the local reviewed catalogue are accepted. Agent output and remote data cannot supply arbitrary executable targets or arbitrary Android permission names.

**Current boundary:** this commit adds the provisioning policy engine and Agency-to-ActionWeave bridge. It does not yet add the Activity Result launcher/UI that displays the new provisioning decisions, a live Remote Config fetcher, a background adapter installer, or new notification/camera/share adapters. Those must be implemented and tested before describing those capabilities as available.
