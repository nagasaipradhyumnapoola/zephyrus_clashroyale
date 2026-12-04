# Changelog

All notable engineering phases for **ZEPHYRUS** (`com.zephyrus.controller`) are documented here.

## Phase 3 — Game-Scoped Lifecycle Controller
- Implemented `SentinelController` (`lifecycle/SentinelController.kt`) backed by Rust `SessionManager` (`LIFECYCLE.md`) with all 9 explicit states (`DISABLED`, `STANDBY`, `NEEDS_PERMISSION`, `ACTIVATING`, `GAME_LOBBY`, `BATTLE_ACTIVE`, `PAUSED`, `SESSION_ENDED`, `ERROR`).
- Added event-driven foreground detection via `ZephyrusAccessibilityService` (`TYPE_WINDOW_STATE_CHANGED`), screen lock/unlock receiver, emergency stop broadcasts on notifications, and strict fail-closed audio/frame suspension outside `com.supercell.clashroyale`.
- Added Jetpack `DataStore` settings repository (`SettingsRepository.kt`) and both `TAP_TAP` and `DRAG_DROP` hands-free gesture execution in `ZephyrusAccessibilityService`.

## Phase 2 — Rust Native Foundation
- Created the `rust/zephyrus-core` workspace (`error`, `session`, `telemetry`, `engine`, `jni_bridge`) with NDK cross-compilation for `arm64-v8a` and `x86_64`.

## Phase 1 — Product Foundation & Identity
- Migrated namespace/application ID to `com.zephyrus.controller`, replaced all branding assets using the supplied logo, removed cloud dependencies, and established the design system.

## Phase 0 — Baseline Audit & Measurements
- Preserved `clash-commander-baseline`, performed byte-level baseline APK breakdown (`478,403,200` B), and documented attribution and model licenses.
