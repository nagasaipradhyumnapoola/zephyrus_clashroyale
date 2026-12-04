use crate::elixir::{BattlePhase, ElixirEstimate, ObservationStatus};
use serde::{Deserialize, Serialize};

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct HandSlotState {
    pub slot_index: usize,
    pub card_name: String,
    pub confidence: f32,
    pub observed_at_ms: u64,
    pub affordable: Option<bool>,
}

#[derive(Debug, Clone, Serialize, Deserialize, Default)]
pub struct GameStateSnapshot {
    pub session_id: u64,
    pub updated_at_ms: u64,
    pub in_battle: bool,
    pub battle_phase: Option<BattlePhase>,
    pub hand: [Option<HandSlotState>; 4],
    pub next_card: Option<HandSlotState>,
    pub elixir: ElixirEstimate,
    pub last_played_card: Option<String>,
    pub last_played_cost: Option<u8>,
    pub frame_freshness_ms: u64,
    pub observation_valid: bool,
}

impl GameStateSnapshot {
    pub fn hand_card_names(&self) -> [Option<String>; 4] {
        [
            self.hand[0].as_ref().map(|s| s.card_name.clone()),
            self.hand[1].as_ref().map(|s| s.card_name.clone()),
            self.hand[2].as_ref().map(|s| s.card_name.clone()),
            self.hand[3].as_ref().map(|s| s.card_name.clone()),
        ]
    }

    pub fn find_card_slot(&self, card_name: &str) -> Option<&HandSlotState> {
        self.hand
            .iter()
            .flatten()
            .find(|s| s.card_name.eq_ignore_ascii_case(card_name))
    }

    pub fn is_fresh(&self, now_ms: u64, max_age_ms: u64) -> bool {
        self.observation_valid && now_ms.saturating_sub(self.updated_at_ms) <= max_age_ms
    }

    pub fn elixir_is_reliable(&self) -> bool {
        self.elixir.status == ObservationStatus::Valid && self.elixir.confidence >= 0.60
    }
}
