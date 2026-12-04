# Privacy and permissions

Inference runs locally. The production manifest has no INTERNET permission, cloud clients or telemetry backend. Initial build downloads and offline voice installation through Android settings may require network access outside runtime inference.

Production code does not save raw microphone audio or screen images. Bounded PCM/VAD buffers and the latest eligible image exist in RAM. Session exit stops capture/output, detaches the projection surface, clears frames and rejects stale callbacks.

Persistence: DataStore preferences (feedback_mode, speech_rate, speech_pitch, speech_volume, mic_sensitivity, gesture_mode, developer_diagnostics, overlay_compact); imported deck IDs in SharedPreferences; extracted bundled inference files and generated deck vocabulary. Local diagnostic text/logcat can contain recognized commands. Users can copy diagnostics explicitly. Screenshots are created by test instrumentation, not normal production usage.

| Permission | Purpose |
|---|---|
| RECORD_AUDIO | Explicit local voice session; unnecessary for typed practice |
| SYSTEM_ALERT_WINDOW | Game-scoped HUD |
| FOREGROUND_SERVICE | Android service base permission |
| FOREGROUND_SERVICE_MICROPHONE | Visible eligible audio service |
| FOREGROUND_SERVICE_MEDIA_PROJECTION | Consented perception service |
| POST_NOTIFICATIONS | State and emergency-stop notifications |

The accessibility service is protected by BIND_ACCESSIBILITY_SERVICE and observes foreground/window ownership. Gameplay gestures remain blocked without publisher authorization. Package queries expose Clash Royale and TTS engine discovery.

The master toggle enters standby. Normal system consent is required for a fresh projection. Restricted background microphone starts report a recoverable activation need; there is no hidden permission bypass. Practice text needs no sensitive permissions; microphone use is separate opt-in. Backgrounding/lock revoke it. Speech preview does not bypass the scope gate.

Synthetic gate tests do not prove all OEM event timing, acoustic echo behavior or real screen geometry. See TEST_REPORT.md for the actual evidence and remaining device gates.

Screen-sharing consent may remain idle during Setup/standby with a null surface. Emergency Stop releases it. On the tested Android configuration the app opts out of arbitrary single-app selection, because foreground identity cannot identify an independently selected source. Only full-screen game use is supported; split-screen layouts and OEM overrides have not been accepted. Full-display consent can include visible system/other-window pixels; the foreground gate does not prove that every source pixel belongs to the game.
