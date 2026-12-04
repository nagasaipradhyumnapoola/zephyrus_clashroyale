---
name: zephyrus-verification
description: Use when editing validator.rs, scheduler.rs, verify.rs, simulator.rs, CommandRouter.kt, ZephyrusAccessibilityService.kt, or outcome verification and queue cancellation logic.
---

# ZEPHYRUS Validation, Execution & Outcome Verification

## Scope
Governs pre-execution validation (`validator.rs`), bounded FIFO scheduling (`scheduler.rs`), isolated adapters (`ZephyrusAccessibilityService` & `PracticeSimulator`), and observable post-gesture outcome verification (`verify.rs`).

## Activation Criteria
- **Use when:** Modifying `validator.rs`, `scheduler.rs`, `verify.rs`, `simulator.rs`, `CommandRouter.kt`, or `ZephyrusAccessibilityService.kt`.
- **Pair with:** `zephyrus-state-engine`, `zephyrus-game-lifecycle`, `zephyrus-benchmarking`.

## Implementation Guidance
- **9-Point Pre-Execution Gate (`validator.rs`):** Before dispatching any action, verify: (1) master toggle ON, (2) active eligible session, (3) matching `session_id`, (4) explicit user command, (5) sufficient confidence, (6) valid card-type zone, (7) fresh observation (`<= 1200 ms`), (8) card in hand (or `WaitInQueue` if cycling), and (9) reliable sufficient elixir (`WaitInQueue` if regenerating).
- **Explicit 9-State Action Lifecycle (`ActionStatus`):** `RECOGNIZED -> INTERPRETED -> VALIDATED -> PENDING -> EXECUTING -> VERIFIED / FAILED / CANCELLED / EXPIRED`.
- **Bounded FIFO Queue:** Cap queue at `MAX_QUEUE_LEN` (`6`) with `COMMAND_TTL_MS` (`12_000 ms`). Immediately cancel/expire all active and queued commands on `"cancel"`, session end, or foreground loss.
- **No Blind Retries (`verify.rs`):** After gesture completion, wait up to `VERIFY_TIMEOUT_MS` (`1600 ms`) for observable evidence (card left tapped slot OR elixir dropped consistently with cost, or deterministic `PracticeSimulator` ack). If unconfirmed, mark `FAILED` and report honestly; never blindly re-tap.

## Constraints
- Zero autonomous gameplay or unprompted card plays.
- Live `AccessibilityService` tap/drag only executes when explicitly authorized and active in `com.supercell.clashroyale`; `PracticeSimulator` handles all offline/dev/CI testing.

## Measurable Verification
- Rust tests cover: valid play, sequential queue, insufficient elixir wait, card-not-in-hand wait, stale observation rejection, cancel, session termination invalidation, duplicate/uncertain guard, and simulator `> 99%` verified action success.
- `:app:assembleDebug` and `CommandRouter` integration pass cleanly.
