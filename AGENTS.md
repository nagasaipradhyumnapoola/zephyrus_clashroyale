# ZEPHYRUS Engineering Instructions & Skill Routing (`AGENTS.md`)

**Product:** ZEPHYRUS (`com.zephyrus.controller`) — *"Your voice. Your arena."*
**Mission:** Offline, game-scoped (`com.supercell.clashroyale`), hybrid Kotlin/Compose + Rust (`zephyrus-core`) voice-to-action accessibility controller.

---

## 1. Non-Negotiable Product & Engineering Guardrails

1. **Game-Scoped Activation & Fail-Closed Privacy:** Outside `com.supercell.clashroyale` (or an explicitly launched in-app `PracticeSimulator` session), ZEPHYRUS must not listen to the microphone, analyze frames, speak TTS, show overlays, or execute commands.
2. **Offline & Local-Only:** Zero cloud LLM/ASR/TTS APIs, zero telemetry SDKs, zero autonomous gameplay ("autopilot"). Every action requires explicit user voice intent.
3. **Native Android UI Only:** Implement all screens and HUD purely in Kotlin + Jetpack Compose + Material 3 using `ZephyrusColors` / `UI_DESIGN_SYSTEM.md` and `res/drawable-nodpi/zephyrus_crest.png`. Never introduce React, Tailwind, WebViews, or Clash Commander blue/gold styling.
4. **Evidence Before Claims:** Never report tests, benchmarks, APK builds, or screenshots as passing unless actually executed after the final edit. Distinguish emulator-verified results from physical-device checks.
5. **Single Authoritative Workflow:** Follow the routing table below; do not invent duplicate workflows.

---

## 2. Session Continuity (Planning with Files)

Before starting or resuming work after context changes:
1. Read `task_plan.md`, `findings.md`, `progress.md`, `IMPLEMENTATION_STATUS.md`, `DECISIONS.md`, and `BUGS.md`.
2. Run `git status -s` and `git diff --stat` to reconcile uncommitted state.
3. After every 2 search/inspection/visual operations, record discoveries in `findings.md` or `BUGS.md`.
4. After completing a phase: verify tests + build + visual checks, update `task_plan.md`, `progress.md`, `IMPLEMENTATION_STATUS.md`, `CHANGELOG.md`, commit, and push to `origin/main`.

---

## 3. Authoritative Skill Routing Table

| Responsibility | Primary Process Skill | Domain & Technical Skills |
|---|---|---|
| **Planning & Breakdown** | `planning-with-files`, `superpowers:brainstorming`, `superpowers:writing-plans` | `zephyrus-architecture`, `zephyrus-documentation` |
| **Execution & Parallel Work** | `superpowers:executing-plans`, `superpowers:dispatching-parallel-agents`, `superpowers:subagent-driven-development` | `zephyrus-github-workflow` |
| **Test-Driven Development** | `superpowers:test-driven-development` | `zephyrus-regression-testing`, `testing-setup` |
| **Debugging & Defect Triage** | `superpowers:systematic-debugging` | `zephyrus-verification`, `anr-audit-and-fix`, `android-profiler`, `BUGS.md` |
| **Code Review** | `superpowers:requesting-code-review`, `superpowers:receiving-code-review` | `rust-best-practices`, `compose-audit` |
| **Rust Core & JNI** | `superpowers:test-driven-development` | `zephyrus-rust-jni`, `rust-best-practices`, `rust-async-patterns`, `memory-safety-patterns`, `android-jni-security` |
| **Lifecycle, Permissions & Privacy** | `zephyrus-game-lifecycle`, `zephyrus-privacy` | `android-permissions-security`, `android-intent-security`, `android-background-work`, `android-data-persistence` |
| **Offline Voice (STT + TTS)** | `zephyrus-offline-stt`, `zephyrus-native-tts` | `zephyrus-intent-engine`, `zephyrus-model-optimization` |
| **Vision, Elixir & Spatial** | `zephyrus-vision`, `zephyrus-elixir`, `zephyrus-state-engine` | `zephyrus-model-optimization`, `zephyrus-realtime-performance` |
| **Orchestration & Verification** | `zephyrus-verification`, `zephyrus-benchmarking` | `zephyrus-state-engine`, `zephyrus-intent-engine` |
| **UI Design & Compose** | `ui-ux-pro-max` *(visual tokens/UX only)*, `zephyrus-design-system` | `android-ui-engineering`, `mobile-android-design`, `compose-architecture`, `compose-composition-core`, `compose-effects`, `compose-modifier-system`, `compose-animations`, `compose-previews-tooling`, `compose-quality`, `compose-views-interop`, `jetpack-compose-performance`, `adaptive`, `edge-to-edge` |
| **Accessibility** | `android-accessibility`, `wcag-audit-patterns`, `screen-reader-testing` | `zephyrus-design-system` |
| **Emulator & Visual QA** | `native-android-test-visually`, `android-e2e-verification`, `android-device-testing` | `android`, `android-install`, `android-screenshot`, `android-ui`, `android-tap`, `android-navigate`, `android-debug`, `android-test` |
| **APK Size & Performance** | `zephyrus-apk-optimization`, `zephyrus-realtime-performance` | `r8-analyzer`, `anr-audit-and-fix`, `android-profiler` |
| **Release & GitHub Delivery** | `superpowers:verification-before-completion`, `zephyrus-release-gate` | `zephyrus-github-workflow`, `zephyrus-documentation`, `superpowers:finishing-a-development-branch` |

---

## 4. Standard Verification Commands

- **Rust Unit Tests & Lint:** `Push-Location rust; cargo test; cargo clippy --all-targets -- -D warnings; Pop-Location`
- **Rust NDK Native Build:** `powershell -NoProfile -ExecutionPolicy Bypass -File scripts/build_rust.ps1`
- **Android Debug Build:** `$env:JAVA_HOME = "C:\Program Files\Eclipse Adoptium\jdk-17.0.20.1+1"; .\gradlew.bat assembleDebug --console=plain`
- **Android Unit Tests:** `$env:JAVA_HOME = "C:\Program Files\Eclipse Adoptium\jdk-17.0.20.1+1"; .\gradlew.bat testDebugUnitTest --console=plain`
- **ADB Device / Visual CLI:** `python .agents/skills/android/scripts/android device list --json`
- **Plan Validation:** `powershell -NoProfile -ExecutionPolicy Bypass -File .agents\skills\planning-with-files\scripts\check-complete.ps1 -Validate -PlanFile task_plan.md`
