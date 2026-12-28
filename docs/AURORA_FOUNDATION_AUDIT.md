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
