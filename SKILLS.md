# ZEPHYRUS Skill Registry (`SKILLS.md`)

Last verified: `2026-12-04`

This document tracks all active Antigravity plugins, global skills, verified upstream workspace skills (`.agents/skills/`), and custom ZEPHYRUS project skills.

---

## 1. Native Antigravity Plugins & Global Skills

| Skill / Bundle | Source Repository | Pinned Version / Commit | License | Status | Purpose & Phase Applicability |
|---|---|---|---|---|---|
| **superpowers** (15 skills: `brainstorming`, `writing-plans`, `executing-plans`, `subagent-driven-development`, `dispatching-parallel-agents`, `test-driven-development`, `systematic-debugging`, `requesting-code-review`, `receiving-code-review`, `verification-before-completion`, `finishing-a-development-branch`, `using-git-worktrees`, `using-superpowers`, `writing-skills`, `diagnosing-superpowers`) | `https://github.com/obra/superpowers` | `v7.0.0` (`22f0b463`) | MIT | Active (Native Plugin `~/.gemini/config/plugins/superpowers`) | Core engineering discipline: planning, TDD, debugging, parallel execution, code review, verification (Phases 6–10) |
| **ui-ux-pro-max** | `https://github.com/nextlevelbuilder/ui-ux-pro-max-skill` | `16ee3db4` | MIT | Active (Global `~/.agents/skills/ui-ux-pro-max`) | Design tokens, visual hierarchy, contrast, UX audit for ZEPHYRUS design system (Phase 7 — native Compose only, no web frameworks) |

---

## 2. Verified Upstream Skills Installed in `.agents/skills/`

### 2.1 Official Android Skills (`https://github.com/android/skills`, Commit `7f7b2173`, Apache-2.0)
| Skill | Path | Status | Purpose | Applicable Phases |
|---|---|---|---|---|
| `jetpack-compose-performance` | `.agents/skills/jetpack-compose-performance` | Installed | Compose recomposition, state reads, lazy layout performance | Phases 7, 8, 9 |
| `adaptive` | `.agents/skills/adaptive` | Installed | Multi-size, foldables, window insets & responsive layouts | Phase 7 |
| `anr-audit-and-fix` | `.agents/skills/anr-audit-and-fix` | Installed | Main-thread blocking & ANR remediation | Phases 6, 7, 8, 9 |
| `r8-analyzer` | `.agents/skills/r8-analyzer` | Installed | R8 keep-rule blast radius analysis (`scripts/analyze.py`) | Phase 8 |
| `android-profiler` | `.agents/skills/android-profiler` | Installed | CPU, memory, and frame profiling guidance | Phases 8, 9 |
| `android-intent-security` | `.agents/skills/android-intent-security` | Installed | Intent/deep-link validation & exported component hardening | Phases 6, 7, 9 |
| `android-jni-security` | `.agents/skills/android-jni-security` | Installed | Safe JNI refs, array bounds, exceptions, native hardening | Phases 6, 8, 9 |
| `android-permissions-security` | `.agents/skills/android-permissions-security` | Installed | Runtime permissions, foreground services, IPC boundaries | Phases 6, 7, 9 |
| `edge-to-edge` | `.agents/skills/edge-to-edge` | Installed | Edge-to-edge insets & display cutout handling | Phase 7 |
| `testing-setup` | `.agents/skills/testing-setup` | Installed | Android unit, instrumentation & Compose test setup | Phases 6, 7, 9 |
| `android-cli` | `.agents/skills/android-cli` | Installed | Modern Android CLI / SDK workflows | Phases 7, 9, 10 |

### 2.2 Android Engineering Skills (`https://github.com/GuillemRoca/agent-skills-android`, Commit `68fd141e`, MIT)
| Skill | Path | Status | Purpose | Applicable Phases |
|---|---|---|---|---|
| `android-accessibility` | `.agents/skills/android-accessibility` | Installed | TalkBack, Compose semantics, 48dp touch targets | Phases 7, 9 |
| `android-architecture` | `.agents/skills/android-architecture` | Installed | Clean Android layering, state holders, unidirectional flow | Phases 6, 7 |
| `android-background-work` | `.agents/skills/android-background-work` | Installed | Foreground services, coroutines, lifecycle-safe workers | Phases 6, 8, 9 |
| `android-data-persistence` | `.agents/skills/android-data-persistence` | Installed | Preferences DataStore & safe local storage | Phases 7, 9 |
| `android-device-testing` | `.agents/skills/android-device-testing` | Installed | Emulator & device verification checklists | Phases 7, 9 |
| `android-e2e-verification` | `.agents/skills/android-e2e-verification` | Installed | End-to-end Android flow verification | Phase 9 |
| `android-ui-engineering` | `.agents/skills/android-ui-engineering` | Installed | Compose UI state patterns & component design | Phase 7 |

### 2.3 Rust & Systems Skills (`apollographql/skills` @ `02e1fc57`, MIT; `wshobson/agents` @ `e66c24f2`, MIT)
| Skill | Source | Path | Status | Purpose | Applicable Phases |
|---|---|---|---|---|---|
| `rust-best-practices` | `apollographql/skills` | `.agents/skills/rust-best-practices` | Installed | Ownership, borrowing, `Result`, Clippy, type-state, zero-copy | Phases 6, 8, 9 |
| `rust-async-patterns` | `wshobson/agents` | `.agents/skills/rust-async-patterns` | Installed | Concurrency, channels, cancellation, lock discipline | Phases 6, 8 |
| `memory-safety-patterns` | `wshobson/agents` | `.agents/skills/memory-safety-patterns` | Installed | Safe FFI boundaries, buffer invariants, leak prevention | Phases 6, 8, 9 |
| `wcag-audit-patterns` | `wshobson/agents` | `.agents/skills/wcag-audit-patterns` | Installed | Contrast ratios, semantic structure, non-color indicators | Phases 7, 9 |
| `screen-reader-testing` | `wshobson/agents` | `.agents/skills/screen-reader-testing` | Installed | Screen reader navigation & announcement verification | Phases 7, 9 |
| `mobile-android-design` | `wshobson/agents` | `.agents/skills/mobile-android-design` | Installed | Material 3 & Compose native Android layout idioms | Phase 7 |

### 2.4 Persistent Planning (`https://github.com/OthmanAdi/planning-with-files`, Commit `fce3bd27`, MIT)
| Skill | Path | Status | Purpose | Applicable Phases |
|---|---|---|---|---|
| `planning-with-files` | `.agents/skills/planning-with-files` | Installed | File-based persistent memory (`task_plan.md`, `findings.md`, `progress.md`) & plan validator | Phases 6–10 |

### 2.5 Jetpack Compose Performance (`https://github.com/santimattius/performance-compose-skills`, Commit `656fe499`, Apache-2.0)
| Skill | Path | Status | Purpose | Applicable Phases |
|---|---|---|---|---|
| `compose-architecture` | `.agents/skills/compose-architecture` | Installed | MVVM/MVI, `collectAsStateWithLifecycle`, `@Immutable` state | Phase 7 |
| `compose-audit` | `.agents/skills/compose-audit` | Installed | Systematic Compose anti-pattern & stability audit | Phases 7, 8, 9 |
| `compose-composition-core` | `.agents/skills/compose-composition-core` | Installed | Skippability, keys, `derivedStateOf`, restart scopes | Phase 7 |
| `compose-effects` | `.agents/skills/compose-effects` | Installed | `LaunchedEffect`, `DisposableEffect`, `rememberUpdatedState` | Phase 7 |
| `compose-modifier-system` | `.agents/skills/compose-modifier-system` | Installed | Modifier ordering, `graphicsLayer`/`offset` lambdas | Phase 7 |
| `compose-animations` | `.agents/skills/compose-animations` | Installed | Low-cost Compose animations & reduced-motion friendliness | Phase 7 |
| `compose-previews-tooling` | `.agents/skills/compose-previews-tooling` | Installed | Multi-state `@Preview` coverage & Compose compiler reports | Phase 7 |
| `compose-quality` | `.agents/skills/compose-quality` | Installed | Component ergonomics, slot APIs, semantics | Phase 7 |
| `compose-views-interop` | `.agents/skills/compose-views-interop` | Installed | `WindowManager` / View-Compose interop for floating HUD | Phase 7 |

### 2.6 Visual & ADB Testing (`lukas-hinterleitner/visual-app-skills` @ `632a1f75`, Apache-2.0; `freespirits/android-control-skill` @ `aa4ae32a`, MIT)
| Skill | Source | Path | Status | Purpose | Applicable Phases |
|---|---|---|---|---|---|
| `native-android-test-visually` | `visual-app-skills` | `.agents/skills/native-android-test-visually` | Installed | Build, install, launch, ADB `screencap`, scoped `logcat`, visual verdict | Phases 7, 8, 9, 10 |
| `android` | `android-control-skill` | `.agents/skills/android` | Installed | JSON-first ADB CLI (`scripts/android`, `scripts/android.cmd`) | Phases 7, 9, 10 |
| `android-connect`, `android-debug`, `android-device`, `android-gesture`, `android-install`, `android-navigate`, `android-screenshot`, `android-scroll`, `android-tap`, `android-test`, `android-ui` | `android-control-skill` | `.agents/skills/android-*` | Installed | Granular ADB device control, UI dump, install, tap & screenshot workflows | Phases 7, 9, 10 |

---

## 3. Custom Project-Specific ZEPHYRUS Skills (`.agents/skills/zephyrus-*`)

| Skill | Status | Scope & Primary Target Modules | Applicable Phases |
|---|---|---|---|
| `zephyrus-architecture` | Active | Monorepo Kotlin/Compose vs Rust boundaries (`ARCHITECTURE.md`) | All (6–10) |
| `zephyrus-rust-jni` | Active | `zephyrus-core`, `jni_bridge.rs`, `ZephyrusNative.kt`, `c_shim/`, NDK | Phases 6, 8, 9 |
| `zephyrus-game-lifecycle` | Active | 9-state FSM, `SessionManager`, `SentinelController`, Emergency Stop | Phases 6, 7, 9 |
| `zephyrus-offline-stt` | Active | `SpeechService`, Zipformer `20M int8`, `Silero VAD`, hotwords | Phases 6, 8, 9 |
| `zephyrus-native-tts` | Active | `EchoSpeechManager`, `EchoResponseEngine`, 3-layer echo gate | Phases 6, 7, 9 |
| `zephyrus-vision` | Active | `CardClassifier`, `HandDetector`, `ort_bridge.c`, `vision.rs`, `delta.rs` | Phases 6, 8, 9 |
| `zephyrus-elixir` | Active | `elixir.rs` 0–10 pip tracking, phases, occlusion, affordability | Phases 6, 7, 9 |
| `zephyrus-state-engine` | Active | `GameStateSnapshot`, `spatial.rs`, `knowledge.rs`, card types | Phases 6, 7, 9 |
| `zephyrus-intent-engine` | Active | `aliases.rs`, `intent.rs`, `CommandParser`, ordered sequences | Phases 6, 9 |
| `zephyrus-verification` | Active | `validator.rs`, `scheduler.rs`, `verify.rs`, `simulator.rs`, `CommandRouter` | Phases 6, 7, 9 |
| `zephyrus-model-optimization` | Active | INT8 quantization, shared `libonnxruntime.so`, `MODEL_LICENSES.md` | Phases 8, 10 |
| `zephyrus-apk-optimization` | Active | `< 80 MB` ARM64 release APK, ABI splits, R8, LTO, symbol stripping | Phases 8, 10 |
| `zephyrus-realtime-performance` | Active | Buffer reuse, bounded channels, zero idle cost, ANR/thermal budget | Phases 6, 7, 8, 9 |
| `zephyrus-design-system` | Active | `ZephyrusColors`, 8 Compose screens, compact/expanded HUD, TalkBack | Phase 7 |
| `zephyrus-privacy` | Active | Zero-network operation, minimal permissions, `PRIVACY.md` | Phases 6, 7, 9, 10 |
| `zephyrus-benchmarking` | Active | Real `telemetry.rs` percentiles, accuracy corpus, `BENCHMARK_REPORT.md` | Phases 6, 9, 10 |
| `zephyrus-regression-testing` | Active | Rust/Kotlin/Compose tests, `PracticeSimulator`, emulator QA | Phases 6, 7, 9 |
| `zephyrus-release-gate` | Active | Signed `ZEPHYRUS-release-arm64-v8a.apk`, `apksigner`, SHA-256 | Phase 10 |
| `zephyrus-github-workflow` | Active | Phase verification gate, conventional commits, secret hygiene, push | Phases 6–10 |
| `zephyrus-documentation` | Active | Planning memory & Phase 10 deliverable docs accuracy | Phases 6–10 |
