# ZEPHYRUS Voice Pipeline (Whisper + Intent + Knowledge + Echo)

## Bidirectional Offline Flow
- **Input (`Whisper`)**: `AudioRecord (16 kHz PCM16, VOICE_COMMUNICATION + AcousticEchoCanceler)` -> `Silero VAD (int8)` -> `Streaming English Zipformer (20M int8)` -> Endpointed stable transcript -> `ZephyrusNative.nativeParseTranscript()` (Rust `IntentParser`).
- **Output (`Echo`)**: `EchoResponseEngine` (Rust) -> `EchoSpeechManager` (Kotlin, Android `TextToSpeech` using installed offline English voices, priority queue, deduplication, TTL expiry, and `ToneGenerator` earcon fallback).

## Echo Self-Recognition Prevention
1. Hardware `AcousticEchoCanceler` attached to the `AudioRecord` audio session when supported.
2. Output-aware microphone frame gating (`EchoSpeechManager.shouldGateMicrophone()`) active during TTS utterance playback plus a `320 ms` acoustic tail guard.
3. Transcript similarity guard (`EchoSpeechManager.isSelfEchoTranscript()`) discarding phrases matching recent TTS output.

## Supported Feedback Modes
- `MINIMAL`: Critical alerts and command confirmations only.
- `NORMAL` *(default)*: Command confirmations, elixir alerts, and session status.
- `BEGINNER`: Card costs, arena zone definitions, hand summaries, and gameplay hints.
- `SILENT`: Visual HUD feedback only; TTS muted.
