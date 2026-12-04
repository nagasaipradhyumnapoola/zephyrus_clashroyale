---
name: zephyrus-offline-stt
description: Use when working on SpeechService, sherpa-onnx streaming Zipformer, Silero VAD, AudioRecord capture, hotword boosting, or partial vs endpointed transcript handling.
---

# ZEPHYRUS Offline Speech Recognition (Whisper Pipeline)

## Scope
Manages `AudioRecord` (16 kHz PCM16), `Silero VAD` (`silero_vad.int8.onnx`), and `sherpa-onnx` streaming English Zipformer (`20M int8`) integration in `SpeechService.kt` and `com.k2fsa.sherpa.onnx`.

## Activation Criteria
- **Use when:** Modifying `SpeechService.kt`, `hotwords.txt`, `scripts/bootstrap_sherpa_deps.ps1`, VAD thresholds, or audio buffer handling.
- **Pair with:** `zephyrus-native-tts`, `zephyrus-realtime-performance`, `zephyrus-model-optimization`.

## Implementation Guidance
- **Fail-Closed Audio Gate:** Check `ZephyrusNative.isAudioAllowed()` before starting `AudioRecord` and on every capture loop iteration; also check `EchoSpeechManager.shouldGateMicrophone()` to prevent self-echo.
- **Streaming + Endpointing:** Feed fixed-size chunks from a single reused `ShortArray`/`FloatArray` buffer through `Vad` and `OnlineRecognizer` (`OnlineStream`). Display partial transcripts in HUD if helpful, but **dispatch only endpointed/final stable transcripts** to `CommandRouter`.
- **Deck-Aware Hotwords:** Dynamically update hotwords/biasing when `DeckManager.currentDeck` changes so Clash Royale card names (e.g., `Mini P.E.K.K.A`, `X-Bow`, `Log`) are prioritized.
- **Resource Lifecycle:** Keep models warm only during eligible game/practice sessions; release `AudioRecord` immediately on `PAUSED` / `STANDBY` / `DISABLED`.

## Constraints
- 100% offline execution; zero cloud ASR fallback.
- Never write raw microphone audio to disk by default.
- Never execute partial or unstable transcripts.

## Measurable Verification
- Model assets (`sherpa-onnx-streaming-zipformer-en-20M-2023-02-17-mobile`, `silero_vad.int8.onnx`) pass SHA-256 verification and load cleanly on `arm64-v8a` / `x86_64`.
- Command recognition accuracy target `>= 97%` on test command corpus (multiple speaking speeds, filler words, background game SFX).
- Audio capture halts immediately (`AudioRecord.RECORDSTATE_STOPPED`) outside eligible sessions.
