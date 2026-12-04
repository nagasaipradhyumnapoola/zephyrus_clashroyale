use crate::elixir::BattlePhase;
use crate::game_state::GameStateSnapshot;
use crate::knowledge::KnowledgeBase;
use crate::vision::VisionPipeline;
use serde::{Deserialize, Serialize};
use std::collections::VecDeque;

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct SimulatorPlayLog {
    pub timestamp_ms: u64,
    pub card: String,
    pub zone: String,
    pub cost: u8,
    pub remaining_elixir: f32,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct SimulatorSnapshot {
    pub active: bool,
    pub phase: BattlePhase,
    pub elixir: f32,
    pub hand: [Option<String>; 4],
    pub next_card: Option<String>,
    pub cycle_queue: Vec<String>,
    pub play_log: Vec<SimulatorPlayLog>,
}

/// Deterministic local Clash Royale practice arena for testing perception,
/// natural-language understanding, elixir regeneration, cycling, and verification.
pub struct PracticeSimulator {
    pub active: bool,
    pub phase: BattlePhase,
    pub elixir: f32,
    pub last_tick_ms: u64,
    pub hand: [Option<String>; 4],
    pub cycle_queue: VecDeque<String>,
    pub last_played_cost: Option<u8>,
    pub play_log: Vec<SimulatorPlayLog>,
}

impl Default for PracticeSimulator {
    fn default() -> Self {
        Self::new()
    }
}

impl PracticeSimulator {
    pub fn new() -> Self {
        Self {
            active: false,
            phase: BattlePhase::Normal1x,
            elixir: 7.0,
            last_tick_ms: 0,
            hand: [
                Some("Valkyrie".into()),
                Some("Fireball".into()),
                Some("Knight".into()),
                Some("Giant".into()),
            ],
            cycle_queue: VecDeque::from(vec![
                "Archers".into(),
                "Arrows".into(),
                "Musketeer".into(),
                "Mini P.E.K.K.A".into(),
            ]),
            last_played_cost: None,
            play_log: Vec::new(),
        }
    }

    pub fn start(&mut self, deck: &[String], initial_elixir: f32, phase: BattlePhase, now_ms: u64) {
        let cards: Vec<String> = if deck.len() >= 5 {
            deck.to_vec()
        } else {
            vec![
                "Valkyrie".into(),
                "Fireball".into(),
                "Knight".into(),
                "Giant".into(),
                "Archers".into(),
                "Arrows".into(),
                "Musketeer".into(),
                "Mini P.E.K.K.A".into(),
            ]
        };
        self.hand = [
            cards.first().cloned(),
            cards.get(1).cloned(),
            cards.get(2).cloned(),
            cards.get(3).cloned(),
        ];
        self.cycle_queue = cards.iter().skip(4).cloned().collect();
        self.elixir = initial_elixir.clamp(0.0, 10.0);
        self.phase = phase;
        self.last_tick_ms = now_ms;
        self.last_played_cost = None;
        self.play_log.clear();
        self.active = true;
    }

    pub fn stop(&mut self) {
        self.active = false;
    }

    pub fn tick(
        &mut self,
        session_id: u64,
        now_ms: u64,
        vision: &mut VisionPipeline,
        kb: &KnowledgeBase,
    ) -> GameStateSnapshot {
        if self.last_tick_ms > 0 && now_ms > self.last_tick_ms {
            let dt_s = (now_ms - self.last_tick_ms) as f32 / 1000.0;
            self.elixir = (self.elixir + dt_s * self.phase.regen_per_second()).clamp(0.0, 10.0);
        }
        self.last_tick_ms = now_ms;

        let next = self.cycle_queue.front().cloned();
        vision.apply_simulator_state(
            session_id,
            self.hand.clone(),
            next,
            self.elixir,
            self.phase,
            now_ms,
            kb,
        )
    }

    #[expect(clippy::too_many_arguments, reason = "Explicit simulator play parameters avoid extra heap allocations across JNI/engine boundary")]
    pub fn execute_play(
        &mut self,
        slot_index: usize,
        card: &str,
        zone: &str,
        cost: u8,
        session_id: u64,
        now_ms: u64,
        vision: &mut VisionPipeline,
        kb: &KnowledgeBase,
    ) -> Result<GameStateSnapshot, String> {
        if !self.active {
            return Err("Simulator is not active".to_string());
        }
        self.tick(session_id, now_ms, vision, kb);

        let slot_card = self.hand.get(slot_index).and_then(|s| s.as_ref());
        if slot_card.map(|s| s.eq_ignore_ascii_case(card)) != Some(true) {
            return Err(format!("{card} is no longer in slot {slot_index}"));
        }
        if self.elixir.floor() < cost as f32 {
            return Err(format!("Insufficient elixir ({:.1} < {cost})", self.elixir));
        }

        self.elixir = (self.elixir - cost as f32).max(0.0);
        self.last_played_cost = Some(cost);
        vision.set_last_played(card.to_string(), cost);

        let played_name = self.hand[slot_index].take().unwrap();
        let next_in = self.cycle_queue.pop_front();
        self.hand[slot_index] = next_in;
        self.cycle_queue.push_back(played_name.clone());

        self.play_log.push(SimulatorPlayLog {
            timestamp_ms: now_ms,
            card: played_name,
            zone: zone.to_string(),
            cost,
            remaining_elixir: self.elixir,
        });

        Ok(self.tick(session_id, now_ms, vision, kb))
    }

    pub fn snapshot(&self) -> SimulatorSnapshot {
        SimulatorSnapshot {
            active: self.active,
            phase: self.phase,
            elixir: self.elixir,
            hand: self.hand.clone(),
            next_card: self.cycle_queue.front().cloned(),
            cycle_queue: self.cycle_queue.iter().cloned().collect(),
            play_log: self.play_log.clone(),
        }
    }
}
