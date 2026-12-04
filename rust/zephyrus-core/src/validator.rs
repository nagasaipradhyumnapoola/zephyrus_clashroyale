use crate::game_state::GameStateSnapshot;
use crate::knowledge::KnowledgeBase;
use crate::session::SessionManager;
use crate::spatial::{compute_calibrated_rois, resolve_zone_point, ScreenGeometry};
use serde::{Deserialize, Serialize};

pub const MAX_OBSERVATION_AGE_MS: u64 = 1200;

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct ValidatedActionPlan {
    pub card: String,
    pub zone: String,
    pub slot_index: usize,
    pub slot_x: f32,
    pub slot_y: f32,
    pub zone_x: f32,
    pub zone_y: f32,
    pub expected_cost: u8,
    pub elixir_before: u8,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
pub enum ValidationOutcome {
    Ready(ValidatedActionPlan),
    WaitInQueue { reason: String },
    Rejected { reason: String, spoken_prompt: String },
}

#[expect(clippy::too_many_arguments, reason = "Pure validation function taking borrowed references to avoid cloning engine state")]
pub fn validate_play_step(
    session: &SessionManager,
    cmd_session_id: u64,
    card: &str,
    zone: &str,
    confidence: f32,
    state: &GameStateSnapshot,
    geom: ScreenGeometry,
    kb: &KnowledgeBase,
    now_ms: u64,
) -> ValidationOutcome {
    if !session.is_session_eligible(cmd_session_id) {
        return ValidationOutcome::Rejected {
            reason: "Session expired or outside Clash Royale".to_string(),
            spoken_prompt: String::new(),
        };
    }

    let min_conf = if card.len() <= 3 { 0.78 } else { 0.65 };
    if confidence < min_conf {
        return ValidationOutcome::Rejected {
            reason: format!("Low recognition confidence ({confidence:.2}) for {card}"),
            spoken_prompt: format!("I could not confidently identify {card}."),
        };
    }

    let anywhere = kb.get_card(card).map(|c| c.anywhere_deploy).unwrap_or(false);
    let zone_res = match resolve_zone_point(zone, geom, anywhere) {
        Ok(r) => r,
        Err(err) => {
            return ValidationOutcome::Rejected {
                reason: err.clone(),
                spoken_prompt: err,
            };
        }
    };

    if state.session_id != cmd_session_id || !state.is_fresh(now_ms, MAX_OBSERVATION_AGE_MS) {
        return ValidationOutcome::Rejected {
            reason: "Game observation unavailable or stale".to_string(),
            spoken_prompt: "I cannot verify your current hand and elixir yet.".to_string(),
        };
    }

    let Some(slot) = state.find_card_slot(card) else {
        return ValidationOutcome::WaitInQueue {
            reason: format!("{card} is not currently in your hand"),
        };
    };

    if !state.elixir_is_reliable() {
        return ValidationOutcome::Rejected {
            reason: "Live elixir could not be reliably determined".to_string(),
            spoken_prompt: "I could not reliably determine your current elixir.".to_string(),
        };
    }

    let cost = kb
        .effective_elixir_cost(card, state.last_played_cost)
        .unwrap_or(4);
    let avail = state.elixir.integer_value;
    if avail < cost {
        let diff = cost - avail;
        return ValidationOutcome::WaitInQueue {
            reason: format!("Need {diff} more elixir for {card} ({avail}/{cost})"),
        };
    }

    let rois = compute_calibrated_rois(geom);
    let slot_pt = rois.slot_centers[slot.slot_index];

    ValidationOutcome::Ready(ValidatedActionPlan {
        card: slot.card_name.clone(),
        zone: zone_res.zone_id,
        slot_index: slot.slot_index,
        slot_x: slot_pt.x,
        slot_y: slot_pt.y,
        zone_x: zone_res.point.x,
        zone_y: zone_res.point.y,
        expected_cost: cost,
        elixir_before: avail,
    })
}
