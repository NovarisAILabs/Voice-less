# AURORA 22-Engine Readiness

**Roadmap status: READY FOR VALIDATION**

This checklist records implementation readiness, not a claim that every optional extension is complete or that this branch has passed a fresh build. The project owner asked to defer testing; therefore all entries below are marked **Ready for validation**, and CI/build verification remains pending.

| # | Engine | Readiness | Implemented scope / remaining boundary |
|---:|---|---|---|
| 1 | Neural Voice | Ready for validation | On-device Kokoro/sherpa-onnx path, verified model delivery and Android TTS fallback; model assets still require download on each device. |
| 2 | Live Conversation | Ready for validation | Hands-free turn-taking, listening recovery and retry backoff; not simultaneous full-duplex or true barge-in. |
| 3 | Vision | Ready for validation | Local OCR and QR/barcode decoding on supplied images; live CameraX capture is not included. |
| 4 | Document Intelligence | Ready for validation | TXT/CSV/DOCX/XLSX extraction, bounded parsing, PDF OCR and AI-assisted analysis. |
| 5 | Screen Intelligence | Ready for validation | Explicit MediaProjection Live View, sampled frames, optional eligible app-playback audio, multimodal analysis on user questions, persistent Stop notification. Audio capture depends on Android version, permission and source-app policy. |
| 6 | Image Generation | Ready for validation | Keyless image-generation endpoint with response validation; public endpoint availability and rate limits apply. |
| 7 | Audio Overview | Ready for validation | Device TTS audio export; multi-speaker podcast production is not included. |
| 8 | Presentation | Ready for validation | Slide-outline export to paginated PDF and editable PPTX. |
| 9 | Intent Router | Ready for validation | Local deterministic intent classification and engine routing. |
| 10 | Deep Research | Ready for validation | Parallel research branches, bounded follow-ups, source validation/deduplication and provenance-aware synthesis; uses search snippets rather than full-page crawling or independent fact verification. |
| 11 | App Execution | Ready for validation | Launches curated common apps or a supplied package ID. |
| 12 | Contact Execution | Ready for validation | Android system contact picker; the user selects the contact. |
| 13 | Alarm & Timer | Ready for validation | Hands off scheduling to Android Clock intents. |
| 14 | Reminders | Ready for validation | Local scheduling, persistence, reboot restoration and configurable ringtone; visible notifications depend on Android notification permission. |
| 15 | Weather | Ready for validation | Live Open-Meteo weather and city geocoding. |
| 16 | Navigation | Ready for validation | Route planning and navigation-app handoff; background turn-by-turn GPS guidance is not included. |
| 17 | Market Data | Ready for validation | Specialised live crypto/equity/FX quotes; broad statistics, SEO and business intelligence use the Deep Research data-intelligence workflow. |
| 18 | Calculator | Ready for validation | Bounded offline arithmetic parser; no eval or arbitrary code execution. |
| 19 | Translation | Ready for validation | AI-provider translation routing with input validation and source-text instruction isolation. |
| 20 | Learning | Ready for validation | Flashcard generation and persistent SM-2 scheduling; full deck-flow UI integration remains separate. |
| 21 | QR & Barcode | Ready for validation | ML Kit decoding on supplied bitmaps; live camera scanning is not included. |
| 22 | Device Control | Ready for validation | Permitted native device actions and settings handoff with lifecycle cleanup. |

## Phase completion

- Phases 1–6: implementation committed on the feature branch.
- Phase 7: Live View audio intelligence added on the feature branch.
- Validation: intentionally deferred at the owner's request.
- Merge: this work remains on `feat/aurora-22-feature-suite`; it has not been merged into `main`.

## Live View audio privacy and compatibility

AURORA captures eligible **app playback audio only**, never microphone input, through Android AudioPlaybackCapture. The system screen-sharing consent and visible ongoing notification remain in place, with an explicit Stop action. Samples stay in the app's private cache and are sent for Gemini analysis only when the user asks a question. Android 10+, the app's RECORD_AUDIO permission, and the source app's capture policy are required. Some apps block playback capture, so audio context may be unavailable while visual Live View continues.
