use crate::game_state::GameStateSnapshot;
use crate::scheduler::{ActionStatus, CommandRecord};

pub const VERIFY_TIMEOUT_MS: u64 = 1600;

#[derive(Debug, Clone, PartialEq, Eq)]
pub enum VerificationCheck {
    Confirmed { reason: String },
    StillWaiting,
    FailedOrUncertain { reason: String },
}

pub fn evaluate_verification(
    record: &CommandRecord,
    state: &GameStateSnapshot,
    simulator_ack: Option<bool>,
    now_ms: u64,
) -> VerificationCheck {
    if let Some(ack) = simulator_ack {
        return if ack {
            VerificationCheck::Confirmed {
                reason: format!("Simulator confirmed {} -> {}", record.card, record.zone),
            }
        } else {
            VerificationCheck::FailedOrUncertain {
                reason: format!("Simulator rejected {}", record.card),
            }
        };
    }

    let Some(plan) = &record.plan else {
        return VerificationCheck::FailedOrUncertain {
            reason: "Missing validated execution plan".to_string(),
        };
    };

    if state.session_id != record.session_id {
        return VerificationCheck::FailedOrUncertain {
            reason: "Session terminated during execution".to_string(),
        };
    }

    if !record.gesture_dispatched || record.completed_at_ms == 0 {
        return if now_ms.saturating_sub(record.submitted_at_ms) >= VERIFY_TIMEOUT_MS {
            VerificationCheck::FailedOrUncertain {
                reason: "No gesture completion received before timeout".to_string(),
            }
        } else {
            VerificationCheck::StillWaiting
        };
    }

    if state.observation_valid && state.updated_at_ms >= record.completed_at_ms {
        // Observable evidence 1: card rotated out of the tapped hand slot
        let slot_changed = state.hand.get(plan.slot_index).and_then(Option::as_ref)
            .is_some_and(|slot| slot.confidence >= 0.60 && slot.card_name != plan.card);

        // Observable evidence 2: elixir dropped consistently with card cost
        let min_drop = plan.expected_cost.saturating_sub(1).max(1);
        let elixir_dropped = state.elixir_is_reliable()
            && plan.elixir_before >= min_drop
            && state.elixir.integer_value <= plan.elixir_before.saturating_sub(min_drop);

        if slot_changed || elixir_dropped {
            return VerificationCheck::Confirmed {
                reason: if slot_changed && elixir_dropped {
                    format!("Verified {} played (hand cycled & elixir spent)", plan.card)
                } else if slot_changed {
                    format!("Verified {} left hand slot {}", plan.card, plan.slot_index + 1)
                } else {
                    format!("Verified elixir spent for {}", plan.card)
                },
            };
        }
    }

    if record.completed_at_ms > 0 && now_ms.saturating_sub(record.completed_at_ms) >= VERIFY_TIMEOUT_MS {
        return VerificationCheck::FailedOrUncertain {
            reason: format!(
                "No visual hand or elixir change observed within {}ms for {}",
                VERIFY_TIMEOUT_MS, plan.card
            ),
        };
    }

    VerificationCheck::StillWaiting
}

pub fn apply_verification_status(rec: &mut CommandRecord, check: VerificationCheck, now_ms: u64) -> bool {
    match check {
        VerificationCheck::Confirmed { reason } => {
            rec.status = ActionStatus::Verified;
            rec.status_reason = reason;
            rec.verified_at_ms = now_ms;
            true
        }
        VerificationCheck::FailedOrUncertain { reason } => {
            rec.status = ActionStatus::Failed;
            rec.status_reason = reason;
            rec.verified_at_ms = now_ms;
            true
        }
        VerificationCheck::StillWaiting => false,
    }
}
