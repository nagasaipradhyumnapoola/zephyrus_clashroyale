use crate::elixir::BattlePhase;
use crate::intent::{FeedbackModePref, IntentEnvelope, IntentKind, IntentParser};
use crate::knowledge::KnowledgeBase;
use crate::response::{EchoResponseEngine, SpeechPriority, SpokenUtterance};
use crate::scheduler::{ActionStatus, CommandRecord, CommandScheduler};
use crate::session::{PermissionSnapshot, SessionManager, SessionSnapshot};
use crate::simulator::{PracticeSimulator, SimulatorSnapshot};
use crate::spatial::ScreenGeometry;
use crate::telemetry::{LatencyBreakdown, LatencyMetrics, TelemetryTracker};
use crate::validator::{validate_play_step, ValidatedActionPlan, ValidationOutcome};
use crate::verify::{apply_verification_status, evaluate_verification};
use crate::vision::VisionPipeline;
use crate::CORE_VERSION;
use serde::Serialize;

#[derive(Debug, Serialize)]
pub struct EngineHealth {
    pub core_version: &'static str,
    pub session: SessionSnapshot,
    pub audio_capture_allowed: bool,
    pub vision_ready: bool,
    pub simulator_active: bool,
    pub telemetry: LatencyMetrics,
    pub knowledge_cards: usize,
}

#[derive(Debug, Serialize)]
pub struct ProcessTranscriptResult {
    pub envelope: IntentEnvelope,
    pub dispatched_plan: Option<ValidatedActionPlan>,
    pub dispatched_command_id: Option<u64>,
    pub use_simulator: bool,
    pub speech: Option<SpokenUtterance>,
    pub ui_status: String,
    pub control_action: Option<String>,
}

#[derive(Debug, Serialize)]
pub struct TickQueueResult {
    pub dispatched_plan: Option<ValidatedActionPlan>,
    pub dispatched_command_id: Option<u64>,
    pub use_simulator: bool,
    pub verified_update: Option<CommandRecord>,
    pub speech: Option<SpokenUtterance>,
    pub ui_status: Option<String>,
}

pub struct ZephyrusEngine {
    pub session: SessionManager,
    pub telemetry: TelemetryTracker,
    pub knowledge: KnowledgeBase,
    pub parser: IntentParser,
    pub vision: VisionPipeline,
    pub scheduler: CommandScheduler,
    pub simulator: PracticeSimulator,
    pub geometry: ScreenGeometry,
    pub feedback_mode: FeedbackModePref,
    next_command_id: u64,
}

impl ZephyrusEngine {
    pub fn new(now_ms: u64) -> Self {
        Self {
            session: SessionManager::new(now_ms),
            telemetry: TelemetryTracker::new(512),
            knowledge: KnowledgeBase::new(),
            parser: IntentParser::new(),
            vision: VisionPipeline::new(),
            scheduler: CommandScheduler::new(),
            simulator: PracticeSimulator::new(),
            geometry: ScreenGeometry::default(),
            feedback_mode: FeedbackModePref::Normal,
            next_command_id: 1,
        }
    }

    pub fn version(&self) -> &'static str {
        CORE_VERSION
    }

    pub fn set_master_toggle(&mut self, enabled: bool, now_ms: u64) -> SessionSnapshot {
        let prev_sid = self.session.current_session_id();
        let snap = self.session.set_master_toggle(enabled, now_ms);
        if snap.session_id != prev_sid {
            self.scheduler.invalidate_session(snap.session_id);
            self.vision.reset_for_session(snap.session_id);
        }
        snap
    }

    pub fn set_permissions(&mut self, perms: PermissionSnapshot, now_ms: u64) -> SessionSnapshot {
        let prev_sid = self.session.current_session_id();
        let snap = self.session.set_permissions(perms, now_ms);
        if snap.session_id != prev_sid {
            self.scheduler.invalidate_session(snap.session_id);
        }
        snap
    }

    pub fn on_foreground_package(&mut self, pkg: &str, now_ms: u64) -> SessionSnapshot {
        let prev_sid = self.session.current_session_id();
        let snap = self.session.on_foreground_package(pkg, now_ms);
        if snap.session_id != prev_sid {
            self.scheduler.invalidate_session(snap.session_id);
            self.vision.reset_for_session(snap.session_id);
            if !snap.practice_mode {
                self.simulator.stop();
            }
        }
        snap
    }

    pub fn parse_transcript(
        &mut self,
        raw_transcript: &str,
        deck_cards: &[String],
        now_ms: u64,
    ) -> IntentEnvelope {
        let cmd_id = self.next_command_id;
        self.next_command_id = self.next_command_id.saturating_add(1);
        let sess_id = self.session.current_session_id();
        let t0 = std::time::Instant::now();
        let env = self.parser.parse(
            cmd_id,
            sess_id,
            now_ms,
            raw_transcript,
            deck_cards,
            &self.knowledge,
        );
        let us = t0.elapsed().as_micros() as u64;
        self.telemetry.record_intent_us(us);
        env
    }

    pub fn handle_spoken_transcript(
        &mut self,
        raw_transcript: &str,
        deck_cards: &[String],
        speech_onset_ms: u64,
        speech_endpoint_ms: u64,
        recognition_ms: u64,
        now_ms: u64,
    ) -> ProcessTranscriptResult {
        if self.simulator.active {
            let sid = self.session.current_session_id();
            self.simulator.tick(sid, now_ms, &mut self.vision, &self.knowledge);
        }
        let sid = self.session.current_session_id();
        self.scheduler.expire_stale(sid, now_ms);

        let t0 = std::time::Instant::now();
        let env = self.parse_transcript(raw_transcript, deck_cards, now_ms);
        let intent_ms = t0.elapsed().as_millis() as u64;

        match &env.intent {
            IntentKind::CancelPending => {
                let cancelled = self.scheduler.cancel_all(now_ms);
                let msg = if cancelled > 0 {
                    "Command cancelled."
                } else {
                    "No pending command to cancel."
                };
                return ProcessTranscriptResult {
                    envelope: env,
                    dispatched_plan: None,
                    dispatched_command_id: None,
                    use_simulator: self.simulator.active,
                    speech: self.utterance(msg, SpeechPriority::Urgent, "cancel"),
                    ui_status: msg.to_string(),
                    control_action: None,
                };
            }
            IntentKind::PauseCompanion => {
                self.session.set_manual_pause(true, now_ms);
                return ProcessTranscriptResult {
                    envelope: env,
                    dispatched_plan: None,
                    dispatched_command_id: None,
                    use_simulator: self.simulator.active,
                    speech: self.utterance("Listening paused.", SpeechPriority::Normal, "pause"),
                    ui_status: "Paused".to_string(),
                    control_action: Some("PAUSE".to_string()),
                };
            }
            IntentKind::ResumeCompanion => {
                self.session.set_manual_pause(false, now_ms);
                return ProcessTranscriptResult {
                    envelope: env,
                    dispatched_plan: None,
                    dispatched_command_id: None,
                    use_simulator: self.simulator.active,
                    speech: self.utterance("Listening resumed.", SpeechPriority::Normal, "resume"),
                    ui_status: "Listening".to_string(),
                    control_action: Some("RESUME".to_string()),
                };
            }
            IntentKind::StopCompanion => {
                self.set_master_toggle(false, now_ms);
                return ProcessTranscriptResult {
                    envelope: env,
                    dispatched_plan: None,
                    dispatched_command_id: None,
                    use_simulator: false,
                    speech: None,
                    ui_status: "Stopped".to_string(),
                    control_action: Some("STOP_COMPANION".to_string()),
                };
            }
            IntentKind::SetFeedbackMode { mode } => {
                let mode_val = *mode;
                self.feedback_mode = mode_val;
                let msg = match mode_val {
                    FeedbackModePref::Silent => "Voice feedback muted.",
                    FeedbackModePref::Minimal => "Minimal feedback active.",
                    FeedbackModePref::Normal => "Voice feedback active.",
                    FeedbackModePref::Beginner => "Beginner explanation mode active.",
                };
                return ProcessTranscriptResult {
                    envelope: env,
                    dispatched_plan: None,
                    dispatched_command_id: None,
                    use_simulator: self.simulator.active,
                    speech: if mode_val == FeedbackModePref::Silent {
                        None
                    } else {
                        Some(SpokenUtterance {
                            text: msg.to_string(),
                            priority: SpeechPriority::Normal,
                            dedupe_key: "mode_change".to_string(),
                            ttl_ms: 3000,
                        })
                    },
                    ui_status: msg.to_string(),
                    control_action: Some(format!("SET_MODE:{mode_val:?}")),
                };
            }
            IntentKind::QueryHand => {
                let hand = self.vision.current_state().hand_card_names();
                let sp = EchoResponseEngine::format_hand_response(&hand, self.feedback_mode);
                let ui = sp.as_ref().map(|u| u.text.clone()).unwrap_or_else(|| "Hand queried".to_string());
                return ProcessTranscriptResult {
                    envelope: env,
                    dispatched_plan: None,
                    dispatched_command_id: None,
                    use_simulator: self.simulator.active,
                    speech: sp,
                    ui_status: ui,
                    control_action: None,
                };
            }
            IntentKind::QueryElixir => {
                let st = self.vision.current_state();
                let sp = EchoResponseEngine::format_elixir_response(
                    Some(st.elixir.integer_value),
                    st.elixir_is_reliable(),
                    self.feedback_mode,
                );
                let ui = sp.as_ref().map(|u| u.text.clone()).unwrap_or_else(|| "Elixir queried".to_string());
                return ProcessTranscriptResult {
                    envelope: env,
                    dispatched_plan: None,
                    dispatched_command_id: None,
                    use_simulator: self.simulator.active,
                    speech: sp,
                    ui_status: ui,
                    control_action: None,
                };
            }
            IntentKind::QueryAffordable => {
                let st = self.vision.current_state();
                let sp = EchoResponseEngine::format_affordable_response(
                    &st.hand_card_names(),
                    Some(st.elixir.integer_value),
                    st.elixir_is_reliable(),
                    st.last_played_cost,
                    &self.knowledge,
                    self.feedback_mode,
                );
                let ui = sp.as_ref().map(|u| u.text.clone()).unwrap_or_else(|| "Affordable queried".to_string());
                return ProcessTranscriptResult {
                    envelope: env,
                    dispatched_plan: None,
                    dispatched_command_id: None,
                    use_simulator: self.simulator.active,
                    speech: sp,
                    ui_status: ui,
                    control_action: None,
                };
            }
            IntentKind::ExplainCard { card } => {
                let msg = self
                    .knowledge
                    .explain_card(card)
                    .unwrap_or_else(|| format!("No local details found for {card}."));
                return ProcessTranscriptResult {
                    envelope: env,
                    dispatched_plan: None,
                    dispatched_command_id: None,
                    use_simulator: self.simulator.active,
                    speech: self.utterance(&msg, SpeechPriority::Normal, "explain_card"),
                    ui_status: msg,
                    control_action: None,
                };
            }
            IntentKind::ExplainMechanic { topic } => {
                let msg = self
                    .knowledge
                    .explain_mechanic(topic)
                    .unwrap_or_else(|| format!("No glossary entry for {topic}."));
                return ProcessTranscriptResult {
                    envelope: env,
                    dispatched_plan: None,
                    dispatched_command_id: None,
                    use_simulator: self.simulator.active,
                    speech: self.utterance(&msg, SpeechPriority::Normal, "explain_mech"),
                    ui_status: msg,
                    control_action: None,
                };
            }
            IntentKind::ExplainLocation { zone } => {
                let msg = self
                    .knowledge
                    .explain_zone(zone)
                    .unwrap_or_else(|| format!("Arena zone: {zone}."));
                return ProcessTranscriptResult {
                    envelope: env,
                    dispatched_plan: None,
                    dispatched_command_id: None,
                    use_simulator: self.simulator.active,
                    speech: self.utterance(&msg, SpeechPriority::Normal, "explain_zone"),
                    ui_status: msg,
                    control_action: None,
                };
            }
            IntentKind::QueryLastCommand => {
                let msg = match self.scheduler.last_command() {
                    Some(c) => format!("Last command {} -> {}: {:?} ({}).", c.card, c.zone, c.status, c.status_reason),
                    None => "No commands have been issued in this session yet.".to_string(),
                };
                return ProcessTranscriptResult {
                    envelope: env,
                    dispatched_plan: None,
                    dispatched_command_id: None,
                    use_simulator: self.simulator.active,
                    speech: self.utterance(&msg, SpeechPriority::Normal, "last_cmd"),
                    ui_status: msg,
                    control_action: None,
                };
            }
            IntentKind::QueryHelp => {
                let sp = EchoResponseEngine::format_help(self.feedback_mode);
                let ui = sp.as_ref().map(|u| u.text.clone()).unwrap_or_else(|| "Help".to_string());
                return ProcessTranscriptResult {
                    envelope: env,
                    dispatched_plan: None,
                    dispatched_command_id: None,
                    use_simulator: self.simulator.active,
                    speech: sp,
                    ui_status: ui,
                    control_action: None,
                };
            }
            IntentKind::ClarificationNeeded { prompt, .. } => {
                return ProcessTranscriptResult {
                    envelope: env.clone(),
                    dispatched_plan: None,
                    dispatched_command_id: None,
                    use_simulator: self.simulator.active,
                    speech: self.utterance(prompt, SpeechPriority::Normal, "clarify"),
                    ui_status: prompt.clone(),
                    control_action: None,
                };
            }
            IntentKind::Ignore { reason } => {
                return ProcessTranscriptResult {
                    envelope: env.clone(),
                    dispatched_plan: None,
                    dispatched_command_id: None,
                    use_simulator: self.simulator.active,
                    speech: None,
                    ui_status: format!("Ignored: {reason}"),
                    control_action: None,
                };
            }
            IntentKind::PlayCard { card, zone, confidence } => {
                let rec = CommandRecord {
                    command_id: env.command_id,
                    session_id: env.session_id,
                    created_at_ms: now_ms,
                    speech_onset_ms,
                    speech_endpoint_ms,
                    recognition_ms,
                    intent_ms,
                    raw_transcript: env.raw_transcript.clone(),
                    card: card.clone(),
                    zone: zone.clone(),
                    confidence: *confidence,
                    status: ActionStatus::Interpreted,
                    status_reason: "Interpreted".to_string(),
                    plan: None,
                    submitted_at_ms: 0,
                    completed_at_ms: 0,
                    verified_at_ms: 0,
                    gesture_dispatched: false,
                };
                if let Err(err) = self.scheduler.enqueue(rec) {
                    return ProcessTranscriptResult {
                        envelope: env,
                        dispatched_plan: None,
                        dispatched_command_id: None,
                        use_simulator: self.simulator.active,
                        speech: self.utterance(&err, SpeechPriority::Urgent, "queue_full"),
                        ui_status: err,
                        control_action: None,
                    };
                }
            }
            IntentKind::SequentialPlay { steps, confidence } => {
                for (i, step) in steps.iter().enumerate() {
                    let sub_id = if i == 0 {
                        env.command_id
                    } else {
                        let id = self.next_command_id;
                        self.next_command_id = self.next_command_id.saturating_add(1);
                        id
                    };
                    let rec = CommandRecord {
                        command_id: sub_id,
                        session_id: env.session_id,
                        created_at_ms: now_ms,
                        speech_onset_ms,
                        speech_endpoint_ms,
                        recognition_ms,
                        intent_ms,
                        raw_transcript: env.raw_transcript.clone(),
                        card: step.card.clone(),
                        zone: step.zone.clone().unwrap_or_else(|| "center".to_string()),
                        confidence: *confidence,
                        status: ActionStatus::Interpreted,
                        status_reason: format!("Sequential step {}/{}", i + 1, steps.len()),
                        plan: None,
                        submitted_at_ms: 0,
                        completed_at_ms: 0,
                        verified_at_ms: 0,
                        gesture_dispatched: false,
                    };
                    if let Err(err) = self.scheduler.enqueue(rec) {
                        return ProcessTranscriptResult {
                            envelope: env,
                            dispatched_plan: None,
                            dispatched_command_id: None,
                            use_simulator: self.simulator.active,
                            speech: self.utterance(&err, SpeechPriority::Urgent, "queue_full"),
                            ui_status: err,
                            control_action: None,
                        };
                    }
                }
            }
        }

        // Immediately try validating & dispatching head of queue
        let tick = self.tick_queue(now_ms);
        ProcessTranscriptResult {
            envelope: env,
            dispatched_plan: tick.dispatched_plan,
            dispatched_command_id: tick.dispatched_command_id,
            use_simulator: tick.use_simulator,
            speech: tick.speech,
            ui_status: tick.ui_status.unwrap_or_else(|| "Queued".to_string()),
            control_action: None,
        }
    }

    pub fn tick_queue(&mut self, now_ms: u64) -> TickQueueResult {
        if self.simulator.active {
            let sid = self.session.current_session_id();
            self.simulator.tick(sid, now_ms, &mut self.vision, &self.knowledge);
        }

        let sid = self.session.current_session_id();
        self.scheduler.expire_stale(sid, now_ms);

        // 1. If an action is actively executing, evaluate post-action verification
        let mut verified_update: Option<CommandRecord> = None;
        let mut verified_speech: Option<SpokenUtterance> = None;
        let mut verified_ui: Option<String> = None;

        if let Some(mut active) = self.scheduler.active().cloned() {
            let check = evaluate_verification(&active, self.vision.current_state(), None, now_ms);
            if apply_verification_status(&mut active, check, now_ms) {
                self.record_telemetry(&active);
                let msg = active.status_reason.clone();
                let prio = if active.status == ActionStatus::Verified {
                    SpeechPriority::Normal
                } else {
                    SpeechPriority::Urgent
                };
                verified_speech = self.utterance(&msg, prio, "verify_done");
                verified_ui = Some(msg);
                self.scheduler.finish_active(active.clone());
                verified_update = Some(active);
            } else {
                // Still executing / waiting for visual confirmation
                return TickQueueResult {
                    dispatched_plan: None,
                    dispatched_command_id: None,
                    use_simulator: self.simulator.active,
                    verified_update: None,
                    speech: None,
                    ui_status: Some(format!("Verifying {}...", active.card)),
                };
            }
        }

        // 2. Try validating & dispatching next queued command
        if let Some(head) = self.scheduler.peek_head().cloned() {
            let state = self.vision.current_state().clone();
            match validate_play_step(
                &self.session,
                head.session_id,
                &head.card,
                &head.zone,
                head.confidence,
                &state,
                self.geometry,
                &self.knowledge,
                now_ms,
            ) {
                ValidationOutcome::Ready(plan) => {
                    let mut cmd = self.scheduler.pop_head().unwrap();
                    cmd.status = ActionStatus::Executing;
                    cmd.status_reason = format!("Playing {} -> {}", plan.card, plan.zone);
                    cmd.plan = Some(plan.clone());
                    cmd.submitted_at_ms = now_ms;

                    if self.simulator.active {
                        let sim_res = self.simulator.execute_play(
                            plan.slot_index,
                            &plan.card,
                            &plan.zone,
                            plan.expected_cost,
                            sid,
                            now_ms,
                            &mut self.vision,
                            &self.knowledge,
                        );
                        cmd.completed_at_ms = now_ms;
                        cmd.gesture_dispatched = sim_res.is_ok();
                        let check = evaluate_verification(
                            &cmd,
                            self.vision.current_state(),
                            Some(sim_res.is_ok()),
                            now_ms,
                        );
                        apply_verification_status(&mut cmd, check, now_ms);
                        self.record_telemetry(&cmd);
                        let msg = cmd.status_reason.clone();
                        self.scheduler.finish_active(cmd.clone());
                        return TickQueueResult {
                            dispatched_plan: Some(plan),
                            dispatched_command_id: Some(cmd.command_id),
                            use_simulator: true,
                            verified_update: Some(cmd),
                            speech: self.utterance(&msg, SpeechPriority::Normal, "sim_play"),
                            ui_status: Some(msg),
                        };
                    } else {
                        let msg = format!("Executing {} -> {}", plan.card, plan.zone);
                        let cmd_id = cmd.command_id;
                        self.scheduler.set_active(cmd);
                        return TickQueueResult {
                            dispatched_plan: Some(plan),
                            dispatched_command_id: Some(cmd_id),
                            use_simulator: false,
                            verified_update,
                            speech: verified_speech,
                            ui_status: Some(msg),
                        };
                    }
                }
                ValidationOutcome::WaitInQueue { reason } => {
                    return TickQueueResult {
                        dispatched_plan: None,
                        dispatched_command_id: None,
                        use_simulator: self.simulator.active,
                        verified_update,
                        speech: verified_speech.or_else(|| {
                            self.utterance(&reason, SpeechPriority::Info, "wait_queue")
                        }),
                        ui_status: verified_ui.or(Some(reason)),
                    };
                }
                ValidationOutcome::Rejected { reason, spoken_prompt } => {
                    let mut cmd = self.scheduler.pop_head().unwrap();
                    cmd.status = ActionStatus::Failed;
                    cmd.status_reason = reason.clone();
                    cmd.verified_at_ms = now_ms;
                    self.scheduler.finish_active(cmd.clone());
                    let sp = if spoken_prompt.is_empty() {
                        None
                    } else {
                        self.utterance(&spoken_prompt, SpeechPriority::Urgent, "reject")
                    };
                    return TickQueueResult {
                        dispatched_plan: None,
                        dispatched_command_id: None,
                        use_simulator: self.simulator.active,
                        verified_update: Some(cmd),
                        speech: sp,
                        ui_status: Some(reason),
                    };
                }
            }
        }

        TickQueueResult {
            dispatched_plan: None,
            dispatched_command_id: None,
            use_simulator: self.simulator.active,
            verified_update,
            speech: verified_speech,
            ui_status: verified_ui,
        }
    }

    pub fn report_gesture_result(
        &mut self,
        command_id: u64,
        dispatched_ok: bool,
        now_ms: u64,
    ) -> Option<CommandRecord> {
        let mut active = self.scheduler.active()?.clone();
        if active.command_id != command_id {
            return None;
        }
        active.gesture_dispatched = dispatched_ok;
        active.completed_at_ms = now_ms;
        if !dispatched_ok {
            active.status = ActionStatus::Failed;
            active.status_reason = "Accessibility gesture cancelled (screen touched)".to_string();
            active.verified_at_ms = now_ms;
            self.record_telemetry(&active);
            self.scheduler.finish_active(active.clone());
            return Some(active);
        }
        if let Some(slot) = &active.plan {
            self.vision.set_last_played(slot.card.clone(), slot.expected_cost);
        }
        self.scheduler.set_active(active.clone());
        Some(active)
    }

    pub fn start_simulator(&mut self, deck: &[String], elixir: f32, phase: BattlePhase, now_ms: u64) -> SimulatorSnapshot {
        self.simulator.start(deck, elixir, phase, now_ms);
        let sid = self.session.current_session_id();
        self.simulator.tick(sid, now_ms, &mut self.vision, &self.knowledge);
        self.simulator.snapshot()
    }

    pub fn stop_simulator(&mut self) {
        self.simulator.stop();
        let sid = self.session.current_session_id();
        self.vision.reset_for_session(sid);
        self.scheduler.invalidate_session(sid);
    }

    fn record_telemetry(&mut self, rec: &CommandRecord) {
        self.telemetry.record_command(LatencyBreakdown {
            command_id: rec.command_id,
            speech_onset_ms: rec.speech_onset_ms,
            speech_endpoint_ms: rec.speech_endpoint_ms,
            recognition_ms: rec.recognition_ms,
            intent_ms: rec.intent_ms,
            validation_ms: 1,
            action_submitted_ms: rec.submitted_at_ms,
            action_complete_ms: rec.completed_at_ms,
            verification_complete_ms: rec.verified_at_ms,
        });
    }

    fn utterance(&self, text: &str, priority: SpeechPriority, dedupe: &str) -> Option<SpokenUtterance> {
        if self.feedback_mode == FeedbackModePref::Silent {
            return None;
        }
        if self.feedback_mode == FeedbackModePref::Minimal && priority == SpeechPriority::Info {
            return None;
        }
        Some(SpokenUtterance {
            text: text.to_string(),
            priority,
            dedupe_key: dedupe.to_string(),
            ttl_ms: 4500,
        })
    }

    pub fn health(&self) -> EngineHealth {
        EngineHealth {
            core_version: CORE_VERSION,
            session: self.session.snapshot(),
            audio_capture_allowed: self.session.is_audio_capture_allowed(),
            vision_ready: self.vision.is_ready(),
            simulator_active: self.simulator.active,
            telemetry: self.telemetry.summary(),
            knowledge_cards: self.knowledge.all_card_names().len(),
        }
    }
}

#[cfg(test)]
mod tests {
    use super::*;
    use crate::session::{CLASH_ROYALE_PACKAGE, ZEPHYRUS_PACKAGE};

    fn full_perms() -> PermissionSnapshot {
        PermissionSnapshot {
            microphone: true,
            overlay: true,
            accessibility: true,
            projection_consent: true,
            notifications: true,
        }
    }

    #[test]
    fn sequential_scenario_preserves_order_tracks_elixir_and_verifies() {
        let mut engine = ZephyrusEngine::new(100);
        engine.set_permissions(full_perms(), 110);
        engine.on_foreground_package(ZEPHYRUS_PACKAGE, 120);
        engine.session.set_practice_mode(true, 130);

        let deck = vec![
            "Valkyrie".into(), "Fireball".into(), "Knight".into(), "Giant".into(),
            "Archers".into(), "Arrows".into(), "Musketeer".into(), "Mini P.E.K.K.A".into(),
        ];
        // Start with 7 elixir -> Valkyrie (4) plays immediately, Fireball (4) waits until 1 elixir regenerates!
        engine.start_simulator(&deck, 7.0, BattlePhase::Normal1x, 1000);

        let res = engine.handle_spoken_transcript(
            "Drop Valkyrie in the middle, then Fireball the right bridge.",
            &deck,
            700,
            980,
            25,
            1000,
        );
        assert!(res.dispatched_plan.is_some());
        assert_eq!(res.dispatched_plan.unwrap().card, "Valkyrie");
        assert_eq!(engine.simulator.play_log.len(), 1);
        assert_eq!(engine.scheduler.pending_list().len(), 1);

        // 1 second later -> ~3.35 elixir -> Fireball (4) still waits
        let mid = engine.tick_queue(2000);
        assert!(mid.dispatched_plan.is_none());

        // 3 seconds later -> >4 elixir -> Fireball executes & verifies automatically in order
        let done = engine.tick_queue(4000);
        assert!(done.dispatched_plan.is_some());
        assert_eq!(done.dispatched_plan.unwrap().card, "Fireball");
        assert_eq!(engine.simulator.play_log.len(), 2);
        assert_eq!(engine.simulator.play_log[0].card, "Valkyrie");
        assert_eq!(engine.simulator.play_log[1].card, "Fireball");
    }

    #[test]
    fn cancellation_and_session_exit_reject_pending_work() {
        let mut engine = ZephyrusEngine::new(100);
        engine.set_permissions(full_perms(), 110);
        engine.set_master_toggle(true, 120);
        engine.on_foreground_package(CLASH_ROYALE_PACKAGE, 200);

        let deck = vec!["Knight".into(), "Fireball".into(), "Valkyrie".into(), "Giant".into()];
        engine.start_simulator(&deck, 2.0, BattlePhase::Normal1x, 210);
        let _ = engine.handle_spoken_transcript("Play Giant on the left", &deck, 150, 200, 20, 220);
        assert_eq!(engine.scheduler.pending_list().len(), 1);

        // Cancel clears pending
        let cancel = engine.handle_spoken_transcript("Cancel", &deck, 250, 280, 10, 300);
        assert!(cancel.ui_status.contains("cancelled"));
        assert_eq!(engine.scheduler.pending_list().len(), 0);

        // Stale session invalidation
        let _ = engine.handle_spoken_transcript("Play Giant on the left", &deck, 310, 340, 10, 350);
        assert_eq!(engine.scheduler.pending_list().len(), 1);
        engine.on_foreground_package("com.android.launcher", 400);
        assert_eq!(engine.scheduler.pending_list().len(), 0);
    }

    #[test]
    fn rejects_stale_observations_unreliable_elixir_and_invalid_placements() {
        let mut engine = ZephyrusEngine::new(100);
        engine.set_permissions(full_perms(), 110);
        engine.set_master_toggle(true, 120);
        engine.on_foreground_package(CLASH_ROYALE_PACKAGE, 200);

        let deck = vec!["Knight".into(), "Fireball".into(), "Valkyrie".into(), "Giant".into()];
        // Inject valid state at t = 1000
        let sid = engine.session.current_session_id();
        engine.vision.apply_simulator_state(
            sid,
            [Some("Knight".into()), Some("Fireball".into()), Some("Valkyrie".into()), Some("Giant".into())],
            Some("Archers".into()),
            6.0,
            BattlePhase::Normal1x,
            1000,
            &engine.knowledge,
        );

        // 1. Invalid troop placement on enemy king tower is rejected cleanly
        let bad_zone = engine.handle_spoken_transcript("Play Knight on his king", &deck, 950, 990, 15, 1050);
        assert!(bad_zone.dispatched_plan.is_none());
        assert!(bad_zone.ui_status.to_lowercase().contains("spell") || bad_zone.ui_status.to_lowercase().contains("cannot"));

        // 2. Stale observation (> 1200ms old) is rejected instead of executing blindly
        let stale = engine.handle_spoken_transcript("Play Knight on the left", &deck, 2300, 2400, 15, 2500);
        assert!(stale.dispatched_plan.is_none());
        assert!(stale.ui_status.contains("stale") || stale.ui_status.contains("unavailable"));

        // 3. Unreliable / occluded elixir rejects live execution
        engine.vision.apply_simulator_state(
            sid,
            [Some("Knight".into()), Some("Fireball".into()), Some("Valkyrie".into()), Some("Giant".into())],
            Some("Archers".into()),
            6.0,
            BattlePhase::Normal1x,
            3000,
            &engine.knowledge,
        );
        // Simulate occluded strip at t = 3050 (white flash)
        let white_frame = vec![0xFFFFFFFFu32; 1080 * 2340];
        let _ = engine.vision.process_frame(
            sid,
            &white_frame,
            ScreenGeometry::default(),
            &deck,
            BattlePhase::Normal1x,
            3050,
            &engine.knowledge,
        );
        let occluded = engine.handle_spoken_transcript("Play Knight on the left", &deck, 3020, 3060, 15, 3080);
        assert!(occluded.dispatched_plan.is_none());
    }

    #[test]
    fn live_verification_confirms_hand_cycle_and_times_out_without_blind_retry() {
        let mut engine = ZephyrusEngine::new(100);
        engine.set_permissions(full_perms(), 110);
        engine.set_master_toggle(true, 120);
        engine.on_foreground_package(CLASH_ROYALE_PACKAGE, 200);

        let deck = vec!["Knight".into(), "Fireball".into(), "Valkyrie".into(), "Giant".into()];
        let sid = engine.session.current_session_id();
        engine.vision.apply_simulator_state(
            sid,
            [Some("Knight".into()), Some("Fireball".into()), Some("Valkyrie".into()), Some("Giant".into())],
            Some("Archers".into()),
            7.0,
            BattlePhase::Normal1x,
            1000,
            &engine.knowledge,
        );

        // Dispatch live gesture
        let res = engine.handle_spoken_transcript("Play Knight on the left", &deck, 900, 980, 20, 1020);
        let cmd_id = res.dispatched_command_id.expect("should dispatch live plan");
        assert!(res.dispatched_plan.is_some());
        assert!(!res.use_simulator);

        // Report gesture finished at t=1150
        let ack = engine.report_gesture_result(cmd_id, true, 1150).unwrap();
        assert_eq!(ack.status, ActionStatus::Executing);

        // Still waiting before visual change
        let wait_tick = engine.tick_queue(1300);
        assert!(wait_tick.verified_update.is_none());

        // Hand slot 0 cycles to Archers and elixir drops from 7 -> 4 at t=1400 -> VERIFIED
        engine.vision.apply_simulator_state(
            sid,
            [Some("Archers".into()), Some("Fireball".into()), Some("Valkyrie".into()), Some("Giant".into())],
            Some("Arrows".into()),
            4.0,
            BattlePhase::Normal1x,
            1400,
            &engine.knowledge,
        );
        let verified_tick = engine.tick_queue(1450);
        let upd = verified_tick.verified_update.expect("should verify outcome");
        assert_eq!(upd.status, ActionStatus::Verified);

        // Second command whose visual state never changes must fail after VERIFY_TIMEOUT_MS (no blind retry)
        let res2 = engine.handle_spoken_transcript("Play Fireball on the right", &deck, 1500, 1550, 20, 1600);
        let cmd2 = res2.dispatched_command_id.expect("should dispatch second plan");
        let _ = engine.report_gesture_result(cmd2, true, 1700);
        let timeout_tick = engine.tick_queue(3400); // > 1600ms after completed_at_ms=1700
        let failed = timeout_tick.verified_update.expect("should time out to Failed");
        assert_eq!(failed.status, ActionStatus::Failed);
        assert!(engine.scheduler.active().is_none());
    }

    #[test]
    fn duplicate_overflow_ttl_expiry_and_gesture_cancellation() {
        let mut engine = ZephyrusEngine::new(100);
        engine.set_permissions(full_perms(), 110);
        engine.set_master_toggle(true, 120);
        engine.on_foreground_package(CLASH_ROYALE_PACKAGE, 200);

        let deck = vec!["Knight".into(), "Fireball".into(), "Valkyrie".into(), "Giant".into()];
        engine.start_simulator(&deck, 1.0, BattlePhase::Normal1x, 500);

        // Fill bounded queue (MAX_QUEUE_LEN = 6) while elixir is insufficient
        for i in 0..6 {
            let r = engine.handle_spoken_transcript("Play Giant on the left", &deck, 500 + i, 505 + i, 5, 510 + i);
            assert!(r.dispatched_plan.is_none());
        }
        let overflow = engine.handle_spoken_transcript("Play Giant on the left", &deck, 520, 525, 5, 530);
        assert!(overflow.ui_status.contains("full"));

        // After COMMAND_TTL_MS (12_000ms), stale queued commands expire cleanly
        let _ = engine.tick_queue(13_000);
        assert_eq!(engine.scheduler.pending_list().len(), 0);

        // Gesture cancelled externally (user touched screen)
        engine.stop_simulator();
        let sid = engine.session.current_session_id();
        engine.vision.apply_simulator_state(
            sid,
            [Some("Knight".into()), Some("Fireball".into()), Some("Valkyrie".into()), Some("Giant".into())],
            Some("Archers".into()),
            8.0,
            BattlePhase::Normal1x,
            14_000,
            &engine.knowledge,
        );
        let live = engine.handle_spoken_transcript("Play Knight on the left", &deck, 13_950, 14_000, 10, 14_010);
        let id = live.dispatched_command_id.unwrap();
        let cancelled = engine.report_gesture_result(id, false, 14_100).unwrap();
        assert_eq!(cancelled.status, ActionStatus::Failed);
        assert!(cancelled.status_reason.contains("cancelled"));
    }
}
