---
name: zephyrus-native-tts
description: Use when working on EchoSpeechManager, Android TextToSpeech offline voice selection, EchoResponseEngine templates, feedback modes, priority queuing, or TTS echo self-recognition prevention.
---

# ZEPHYRUS Native Offline Text-to-Speech (Echo Pipeline)

## Scope
Governs bidirectional spoken feedback via Android's native `android.speech.tts.TextToSpeech`, `EchoResponseEngine` in Rust (`response.rs`), and 3-layer acoustic/transcript echo suppression (`EchoSpeechManager.kt`).

## Activation Criteria
- **Use when:** Updating `EchoSpeechManager.kt`, `rust/zephyrus-core/src/response.rs`, `SpeechService.kt` echo gating, voice settings UI, or feedback modes (`MINIMAL`, `NORMAL`, `BEGINNER`, `SILENT`).

## Implementation Guidance
- **Zero Model Weight:** Use Android system `TextToSpeech` and verify `voice.isNetworkConnectionRequired == false` and `FEATURES_NOT_INSTALLED` is absent. Never bundle large neural TTS weights or cloud TTS SDKs.
- **Missing Offline Voice Flow:** Detect missing offline English voices during setup, surface clear guidance in Setup/Voice screens with an Intent to `TextToSpeech.Engine.ACTION_INSTALL_TTS_DATA`, and fall back gracefully to `ToneGenerator` earcons + visual HUD banners.
- **Feedback Modes:** `MINIMAL` (confirmations + critical errors), `NORMAL` (default: confirmations, elixir warnings, session announcements), `BEGINNER` (card costs, zone explanations, hints), `SILENT` (visual HUD only).
- **Queue Discipline:** Enforce priority (`URGENT` interrupts `NORMAL`/`LOW`), deduplication window (prevent repeating identical elixir/hand warnings), and TTL expiry.
- **3-Layer Echo Gate:** (1) Hardware `AcousticEchoCanceler` on `AudioRecord` session, (2) output-aware microphone frame gating (`shouldGateMicrophone()`) active during playback + `320 ms` tail guard, (3) `isSelfEchoTranscript()` similarity filter discarding phrases matching recent TTS output.

## Constraints
- Immediately call `stopSpeaking()` when leaving Clash Royale, locking screen, or toggling master OFF.
- Never speak unverified actions as successful or fabricate card/elixir/tower values.

## Measurable Verification
- Automated/manual TTS self-recognition test: speaking `"You have eight elixir"` or `"ZEPHYRUS is ready"` produces zero triggered game commands.
- `response.rs` unit tests verify all 4 feedback modes and deterministic grounded templates.
