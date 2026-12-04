---
name: zephyrus-intent-engine
description: Use when working on Rust NLU, aliases.rs, intent.rs, CommandParser.kt, disambiguation, conversational filler normalization, or sequential command parsing.
---

# ZEPHYRUS Natural-Language Intent Engine

## Scope
Deterministic Rust NLU (`aliases.rs` + `intent.rs`) translating endpointed speech transcripts into typed `IntentEnvelope` / `IntentKind` commands without an LLM.

## Activation Criteria
- **Use when:** Adding voice commands, tuning card/zone aliases, fixing STT misrecognitions, updating disambiguation thresholds, or editing `aliases.rs` / `intent.rs` / `CommandParser.kt`.
- **Pair with:** `zephyrus-offline-stt`, `zephyrus-verification`.

## Implementation Guidance
- **Strict Separation:** NLU receives stabilized text + timing metadata from `SpeechService`; it never performs audio capture or gesture execution.
- **Supported Intent Categories:** Single card play (`PlayCard`), ordered multi-step sequence (`PlaySequence` via `"then"`, `"and then"`), `QueryHand`, `QueryElixir`, `QueryAffordable`, `ExplainCard`, `ExplainMechanic`, `ExplainZone`, `Help`, `CancelPending`, `Pause`, `Resume`, `SetFeedbackMode`, `StopCompanion`, plus explicit `NeedsLocation` / `Uncertain` disambiguation.
- **Deck-Prioritized Fuzzy Resolution:** Normalize punctuation, conversational fillers (`"uh"`, `"please"`, `"drop"`, `"put"`), and phonetic STT errors (`aliases.rs`), prioritizing cards in the player's active 8-card deck (`deck_cards`) while guarding short card names (`<= 3` chars like `Log`) with stricter confidence thresholds (`>= 0.78`).
- **Command Record Identity:** Every parsed play command receives a monotonic `command_id`, `session_id`, `created_at_ms`, `confidence`, and `raw_transcript`.

## Constraints
- Preserve natural sequential order (`knight left then archers right`). Never let a later command overtake an earlier queued command.
- Do not execute uncertain or missing-location commands by guessing.

## Measurable Verification
- `intent::tests::*` verify single plays, ordered sequences, queries, explanations, feedback mode switches, cancellations, and low-confidence rejections.
- Deterministic intent test corpus achieves `>= 97%` accuracy across supported phrasing variants.
