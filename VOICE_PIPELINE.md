# Offline voice pipeline

AudioRecord captures 16 kHz PCM16 in 512-sample chunks. The current WIP uses Silero VAD and INT8 streaming English Zipformer en-2023-06-26 through native sherpa-onnx, with BPE deck/context bias and stale-deck callback rejection. Its shorter endpoint experiment still truncates word endings; see CURRENT_CHECKPOINT.md. Stable transcripts reach the Rust intent/scheduler via JNI; no cloud fallback or autonomous strategy exists.

Recognition events retain their capture-session ID. Model load signals explicit readiness; neither a fixed timer nor the load worker starts recording independently. Stop invalidates generation/session checks, unblocks read, and leaves cleanup to the worker owning the native models.

Output uses an installed offline English Android TTS voice. Network-dependent voices and missing voice data are excluded. Missing voices lead to installation guidance or eligible earcons/HUD. Modes: Beginner, Normal, Minimal, Silent.

Echo controls: hardware AEC if supported; playback-aware input gate plus tail; recognizer/VAD reset across output; recent-output transcript rejection. Real-room echo effectiveness remains an acoustic test.

Microphone inference is gated during TTS and its tail; full-duplex spoken interruption is not established. Use Minimal/Silent feedback when command availability matters, or the HUD/notification emergency stop during speech. A paused companion is resumed explicitly from Home.

## Timing

PCM sample positions are anchored to recorder start. Completed VAD segment positions estimate speech onset/end. Recognition timing includes subsequent endpoint silence and native decode. The current greedy endpoint rule includes 550 ms trailing silence. Recorder buffering and VAD introduce uncertainty: report **estimated VAD endpoint**, not acoustic ground truth.

Typed input sets speech fields to zero and produces no speech-to-action/verified samples. Historical ~170 ms claims are not ZEPHYRUS results. Accent/card-name speech accuracy, physical latency percentiles and acoustic echo tests remain unmeasured.
