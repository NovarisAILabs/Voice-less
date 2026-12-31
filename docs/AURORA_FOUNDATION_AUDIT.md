# AURORA Foundation Audit — Stage 1

**Repository:** NovarisAILabs/Voice-less  
**Product:** AURORA — Personal Intelligence  
**Audit baseline:** `feat/aurora-stitch-ui-integration` at PR #8 head `d0c834a5f6d4013526db6f2bc1a8462929117884`

## Stage 1 goal

Establish a reliable foundation for the next three stages without replacing existing screens, navigation, branding, providers, or working features. This document records the current architecture and verified integration boundaries; it is not a proposal to rebuild the app.

## Existing architecture map

| Area | Current implementation | Integration boundary |
| --- | --- | --- |
| Android startup | `AuroraApplication` initializes Firebase and logs a guest/gateway fallback when project config is unavailable. | Keep startup usable without Firebase configuration. |
| Main navigation and app shell | `MainActivity` hosts Compose app state, auth/guest selection, handoff intents, OAuth callbacks and workspace routing. | Preserve the existing app shell and navigation destinations. |
| Dependency composition | `AuroraAppContainer` is an application-context singleton with lazy repositories and engines. | Reuse this composition root; avoid duplicate service instances. |
| AI conversation | `AiRepository` is consumed by the app container and ViewModel; current concrete implementation is `FirebaseAuroraAiRepository`. | Provider abstraction and Gemini/Groq routing are Stage 3, not duplicated here. |
| Workspace | Chat and Universal Workspace screens are existing destinations; web intent routing is handled by `AuroraWorkgroundIntent`. | Universal Workspace remains the contextual work surface. |
| Browser workground | `AuroraUniversalWorkground` and browser command/policy classes implement the preview-first page interaction path. | Keep user-visible page actions permissioned and grounded in the current page. |
| Device/voice actions | Assistant controller, voice engine, reminder engine and overlay services are already present. | Stage 4 will formalize action registration and permissions; do not create a second action path in Stage 1. |
| Data and integrations | Firestore repository, preferences, search/map, real-time cards, MCP and agent sync/director services are composed in the app container. | Stage 2 will connect workspace resources through these existing services. |

## Verified Stage 1 finding and change

### Android CI did not run for PRs targeting feature branches

The Android workflow previously listened for pull requests targeting only `main`. PR #8 targets `feat/aurora-universal-workspace-upgrade`, so the PR's Android unit-test and debug-APK verification workflow would not be triggered by that pull request event.

**Implemented:** the Android workflow now listens for pull requests targeting `main` and `feat/**`, while retaining push verification for `main` and `feat/**`. This allows the current AURORA feature-branch PR chain to receive the same Android test/build gate.

## Existing safeguards to preserve

- Firebase configuration is optional at startup; guest/gateway mode remains available.
- CI validates the configured Firebase Android package against `com.aistudio.aurora.k7m9xp`.
- Browser workground is HTTPS-only and uses page-action confirmations.
- Sensitive fields, age-gate bypass, payments, messages and account/security changes remain outside automated browser actions.
- The Android CI builds a debug APK only; release signing and physical-device validation are separate checks.

## Deferred to the correct stage

- **Stage 2 — Universal Workspace:** connect files, memory, projects, agents and creation capabilities into the existing workspace.
- **Stage 3 — Intelligence:** unify Gemini and Groq behind capability-aware routing and verify fallback behavior.
- **Stage 4 — Universal Actions:** introduce one permission-aware action registry over the existing device, voice, reminder and MCP capabilities.

## Verification status

- Source and workflow configuration reviewed against PR #8 head.
- Android CI trigger corrected in this stage.
- GitHub Actions must complete after the commit before Android tests/APK build can be marked passed.
- Physical-device testing remains outstanding; CI cannot prove overlay, WebView or device-permission behavior on the user's phone.

## Compile failures found and fixed during Stage 1

The previous Android verification run at PR #8's original head failed in Kotlin compilation, not in Firebase setup or signing. The log identified these issues:

- Nullable Android URI host access in `AuroraMarkdown.kt`.
- Missing Compose `height` layout import in `AuroraMarkdown.kt`.
- A source-chip click handler in `ChatWorkspaceScreen.kt` referenced state owned by its parent composable rather than receiving a callback.

**Implemented:** URI host checks now use safe calls, the missing layout import is present, and source-chip navigation is passed into `MessageStreamList` through an explicit callback. A fresh Android verification run is queued for the updated commits; this audit does not mark the build passed until that run completes.

## Stage 2 — Universal Workspace resource integration

**Implemented on the existing Universal Workspace screen and app state:**

- Connected the workspace to the live conversation, saved-memory, plugin, agent-directory and local coding-workspace file StateFlows already owned by `AuroraViewModel`.
- Added an expandable resource hub with counts and concise previews for each resource category.
- Recent conversation entries open through the existing `openConversation` path; no parallel history store or duplicate chat engine was introduced.
- Guest mode uses the same existing guest state flows; signed-in mode uses the existing Firestore-backed flows.
- The coding file shelf reads the existing on-device workspace inventory; it does not upload or expose file contents.
- Existing preview-first task output, browser workground, artifact rendering and follow-up actions remain in place.

**Scope boundary:** this stage surfaces and connects existing resources. It does not claim to implement cloud file sync, a new project database, or new memory retrieval semantics. Those need explicit data contracts and permission rules before being added.

**Verification note:** an earlier Android CI run exposed a missing Compose `clip` import in the research gallery; the import has now been added. The current Stage 2 commits have fresh Android/Worker checks queued. Do not mark Stage 2 build-verified until the latest Android run completes.

## Stage 3 — Capability-aware Gemini/Groq intelligence routing

**Implemented on the existing AI repository and Cloudflare Worker path:**

- Kept Firebase Gemini as AURORA's primary capability-bearing route, including its existing Gemini model failover, tool calling, live search, structured cards, attachments and multimodal handling.
- Added automatic Cloudflare gateway recovery for eligible ordinary text conversations when Firebase Gemini times out or reports a transient availability/quota/server/network failure.
- The Cloudflare Worker continues to call Gemini first and Groq only when Gemini is unavailable, fails, or is not configured. Android receives the provider/model/fallback metadata and labels the completed route accordingly.
- The manually selectable Gemini + Groq gateway uses the same server-side route, but capability-sensitive prompts are kept on Firebase rather than silently losing tools.
- Explicitly excluded attachments, phone/device actions, maps/routes, live cards, web-search requests, quizzes/flashcards and common creation/tool requests from the text-only gateway fallback. Cancellation is propagated rather than treated as a provider outage.
- Added Worker tests for health/readiness reporting without credential disclosure and safe failure when neither provider is configured.

**Security boundary:** Gemini and Groq keys remain server-side GitHub/Cloudflare secrets. The Android client sends chat content to the existing gateway endpoint; no provider key is bundled in the APK. This stage does not create new keys, alter Cloudflare account secrets, or deploy the Worker by itself.

**Verification:** Worker unit tests and Android compilation/tests must pass on the latest PR head before Stage 3 is marked build-verified. Physical-device/network failover testing remains necessary to validate the configured production Worker endpoint.

## Stage 4 — Universal Actions and approval boundaries

**Implemented on the existing action, device and MCP paths:**

- Added `AuroraActionRegistry` as the central policy catalogue for native phone actions. It classifies actions as local, external or sensitive and supplies a human-readable approval reason.
- Low-impact local controls (for example flashlight and media volume) remain immediate. External or sensitive actions (camera launch, alarms, dialer, SMS composer, calendar editor, app launch, external links and call reminders) now pause for an explicit in-app approval.
- Added a pending-action approval dialog with a useful action summary, context and explicit Approve / Cancel controls. Dismissing the dialog cancels; approval executes the original typed request once.
- Calls and messages are not sent automatically: approval only opens the Android dialer or message composer, leaving the final call/send decision to the user. Calendar and alarm operations likewise open Android's own editor/clock surfaces.
- Centralized the Android runtime permission declaration for live voice in the action registry. The existing microphone permission check still blocks voice activation when access is not granted; the registry does not grant or bypass OS permissions.
- Tightened remote MCP tool execution so a server must be both enabled and in the CONNECTED state at the point of invocation. Existing OAuth/token handling remains in place.
- Added unit tests for complete phone-action policy coverage, confirmation requirements, sensitive-action classification, SMS preview safety and the centralized microphone permission mapping.

**Boundaries retained:** AURORA does not silently grant Android permissions, place phone calls, send SMS, save calendar events or bypass Android's own confirmation UI. MCP access remains constrained by the user's enabled/connected server configuration and its existing authentication flow.

**Verification:** Latest Android and Worker GitHub Actions checks are required before marking the four-stage upgrade build-verified. Physical-device approval-flow testing is still required for Android intent behavior.
