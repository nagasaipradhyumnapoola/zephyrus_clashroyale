# Lifecycle and fail-closed sessions

| State | Meaning |
|---|---|
| DISABLED | Master off; work stopped |
| STANDBY | Armed outside eligible game; no capture/inference/output/HUD |
| NEEDS_PERMISSION | Game activation or permissions missing |
| ACTIVATING | Eligible initialization |
| GAME_LOBBY | Eligible game session, battle not established |
| BATTLE_ACTIVE | Eligible battle or explicit local practice |
| PAUSED | Pause/lock; work revoked |
| SESSION_ENDED | Ended battle; work revoked |
| ERROR | Recoverable failure; work revoked |

Rust owns transitions/session IDs. JNI routes lifecycle changes through the engine so queue, verifier, simulator and observations invalidate together. Pause/lock/permission loss revoke stale IDs. Simulator restart discards previous commands.

Sentinel coordinates services/output/frames/HUD. Live-game own-app, System UI, IME and unknown foreground events fail closed. Explicit Practice has one narrow exception: a SystemUI privacy indicator preserves the existing session only while the controller Activity independently proves resumed window focus. Focus proof is owner-bound, defaults false and clears on pause/stop/destroy/top-resumed loss. It cannot activate or resume Practice. The configured IME is also tolerated in microphone-free typed Practice. Accessibility interruption/unbind/destruction revokes ownership. Screen-on is not unlock: keyguard/interactive state are checked; screen-off forgets foreground ownership.

Typed practice requires no microphone permission. Audio also requires microphone grant and separate Android-side practice mic opt-in. Leaving, backgrounding, locking or stopping revokes practice. Returning offers Resume Practice with mic off.

Fresh projection requires system consent. Setup can retain an idle projection with a null capture surface while the master is off; it does not process frames. Explicit Master Off/Emergency Stop ends the consent service. Suspended projection detaches its surface and clears frames. The tested configuration requests the default display: arbitrary single-app sources and split-screen layouts are unsupported. Android can reject a background microphone start; activation needs are surfaced without bypass.

Delayed gesture/verification callbacks carry session identity. Real-game adapter is hard-disabled without publisher authorization. Synthetic tests establish logical rejection; <=500 ms physical suspension remains an unproven device target.
