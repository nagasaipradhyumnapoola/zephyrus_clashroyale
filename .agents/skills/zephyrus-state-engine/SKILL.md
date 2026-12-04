---
name: zephyrus-state-engine
description: Use when modifying GameStateSnapshot, ScreenGeometry, spatial calibration, CalibratedRois, KnowledgeBase, or card metadata/cost resolution (including Mirror).
---

# ZEPHYRUS State & Spatial Engine

## Scope
Maintains the unified immutable `GameStateSnapshot`, multi-resolution calibrated `ScreenGeometry` (`spatial.rs`), and versioned local `KnowledgeBase` (`knowledge.rs` + `card-data.json`) supporting relative arena targeting and card-type placement rules.

## Activation Criteria
- **Use when:** Editing `game_state.rs`, `spatial.rs`, `knowledge.rs`, `Coordinates.kt`, `DeckManager.kt`, or `assets/card-data.json`.
- **Pair with:** `zephyrus-vision`, `zephyrus-elixir`, `zephyrus-intent-engine`.

## Implementation Guidance
- **Immutable Snapshot (`GameStateSnapshot`):** Combines `session_id`, `updated_at_ms`, `in_battle`, `observation_valid`, `hand: [Option<HandSlotState>; 5]` (4 active + next card), `elixir`, `last_played_card`, and `last_played_cost`. Provide `is_fresh(now_ms, max_age_ms)` and `find_card_slot(card)`.
- **Resolution-Independent Spatial Model:** Normalize all arena zones (`left`, `right`, `center`, `top_left`, `top_right`, `bottom_left`, `bottom_right`, `back`, `front_left`, `front_right`, `my_left`, `my_right`, `his_king`, bridges, defensive/offensive lanes) relative to `ScreenGeometry { width, height, inset_top, inset_bottom }` — never hardcode `1080x2340` pixels.
- **Deployment Constraints:** Enforce card-type placement rules (`anywhere_deploy` for spells/Miner/Goblin Barrel vs arena-side bounds for ground troops/buildings). Reject invalid troop placements on enemy towers instead of silently shifting coordinates.
- **Dynamic Cost Handling:** `KnowledgeBase::effective_elixir_cost` resolves standard costs and `Mirror` (`last_played_cost + 1`).

## Constraints
- Never silently substitute an unrelated arena zone for an ambiguous or invalid placement; request clarification instead.

## Measurable Verification
- `spatial::tests::*` pass across multiple aspect ratios (`16:9`, `19.5:9`, `20:9`, `21:9` + display cutouts) and reject non-spell drops on enemy towers.
- `knowledge.rs` resolves all cards in `card-data.json` including `Mirror` dynamic cost and glossary terms.
