# Engines

| Component | Owner | Behavior and limits |
|---|---|---|
| Session/Guardian | Rust session, Kotlin Sentinel | Nine states, invalidation, separate practice microphone opt-in |
| Intent/Aliases | Rust intent/aliases | Supported commands, corrections, questions, ordered requests; no LLM |
| Knowledge/Response | Rust knowledge/response | Bundled metadata/mechanics, feedback modes |
| Speech | Kotlin SpeechService, native sherpa | RC2 INT8 Zipformer en-2023-06-26 + Silero VAD, 512ms pre-roll, 400ms endpoint and BPE context/deck bias; eight generated phrases pass; human accuracy remains unmeasured; no network fallback |
| Echo | Kotlin EchoSpeechManager | Installed offline TTS, priority/TTL/deduplication, echo gates |
| Vision/Delta | Rust vision/delta, C shim | Inherited 103-class classifier, selective ROI updates, shared ORT |
| Elixir | Rust elixir | Pixel estimator, confidence/freshness, regeneration; live accuracy unmeasured |
| Spatial | Rust spatial | Relative regions, named coordinates, card-type validation |
| Scheduler/Validator | Rust scheduler/validator | Bounded queue, atomic sequences, resource/freshness checks, cancel/expiry |
| Verifier | Rust verify/engine | Positive evidence; live path needs gesture acknowledgement; no blind retry |
| Practice | Rust simulator | Deck cycling, elixir, action log; not a live match |
| Telemetry | Rust telemetry | Bounded RAM samples; typed input generates no speech latency |
| UI/HUD | Native Compose | Eight screens, reusable compact/expanded HUD, unavailable data stays unavailable |

The C shim requests ONNX Runtime C API version 17. This is API compatibility, not a verified runtime release number.
