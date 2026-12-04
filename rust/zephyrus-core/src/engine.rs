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
    pub verified_update: Option<CommandRecord>,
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

    pub fn set_feedback_mode(&mut self, mode: &str) -> bool {
        self.feedback_mode = match mode {
            "MINIMAL" => FeedbackModePref::Minimal,
            "NORMAL" => FeedbackModePref::Normal,
            "BEGINNER" => FeedbackModePref::Beginner,
            "SILENT" => FeedbackModePref::Silent,
            _ => return false,
        };
        true
    }

    pub fn set_master_toggle(&mut self, enabled: bool, now_ms: u64) -> SessionSnapshot {
        let previous = self.session.snapshot();
        let snap = self.session.set_master_toggle(enabled, now_ms);
        self.synchronize_session(&previous);
        snap
    }

    pub fn set_permissions(&mut self, perms: PermissionSnapshot, now_ms: u64) -> SessionSnapshot {
        let previous = self.session.snapshot();
        let snap = self.session.set_permissions(perms, now_ms);
        self.synchronize_session(&previous);
        snap
    }

    pub fn on_foreground_package(&mut self, pkg: &str, now_ms: u64) -> SessionSnapshot {
        let previous = self.session.snapshot();
        let snap = self.session.on_foreground_package(pkg, now_ms);
        self.synchronize_session(&previous);
        snap
    }

    fn synchronize_session(&mut self, previous: &SessionSnapshot) {
        let current = self.session.snapshot();
        if previous.session_id != current.session_id || !self.session.is_session_eligible(current.session_id) {
            self.scheduler.invalidate_session(current.session_id);
            self.vision.reset_for_session(current.session_id);
        }
        if !self.session.is_session_eligible(current.session_id)
            || (previous.practice_mode && !current.practice_mode) {
            self.simulator.stop();
        }
    }

    pub fn on_screen_lock(&mut self, locked: bool, now_ms: u64) -> SessionSnapshot {
        let previous = self.session.snapshot();
        let snap = self.session.on_screen_lock(locked, now_ms);
        self.synchronize_session(&previous);
        snap
    }

    pub fn set_manual_pause(&mut self, paused: bool, now_ms: u64) -> SessionSnapshot {
        let previous = self.session.snapshot();
        let snap = self.session.set_manual_pause(paused, now_ms);
        self.synchronize_session(&previous);
        snap
    }

    pub fn set_practice_mode(&mut self, enabled: bool, now_ms: u64) -> SessionSnapshot {
        let previous = self.session.snapshot();
        let snap = self.session.set_practice_mode(enabled, now_ms);
        self.synchronize_session(&previous);
        snap
    }

    pub fn set_battle_active(&mut self, active: bool, now_ms: u64) -> SessionSnapshot {
        let previous = self.session.snapshot();
        let snap = self.session.set_battle_active(active, now_ms);
        self.synchronize_session(&previous);
        snap
    }

    pub fn report_subsystem_error(&mut self, detail: &str, now_ms: u64) -> SessionSnapshot {
        let previous = self.session.snapshot();
        let snap = self.session.report_subsystem_error(detail, now_ms);
        self.synchronize_session(&previous);
        snap
    }

    pub fn clear_error(&mut self, now_ms: u64) -> SessionSnapshot {
        let previous = self.session.snapshot();
        let snap = self.session.clear_error(now_ms);
        self.synchronize_session(&previous);
        snap
    }

    pub fn validate_screen_frame(&self, source_session_id: u64, captured_at_ms: u64, received_at_ms: u64) -> Result<(), &'static str> {
        if !self.session.is_session_eligible(source_session_id) {
            return Err("Frame belongs to an inactive or stale session");
        }
        if self.session.snapshot().practice_mode || self.simulator.active {
            return Err("Screen frames cannot overwrite practice simulator state");
        }
        if captured_at_ms > received_at_ms
            || received_at_ms - captured_at_ms > crate::validator::MAX_OBSERVATION_AGE_MS {
            return Err("Frame capture timestamp is stale or in the future");
        }
        Ok(())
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
                    verified_update: None,
                };
            }
            IntentKind::PauseCompanion => {
                self.set_manual_pause(true, now_ms);
                return ProcessTranscriptResult {
                    envelope: env,
                    dispatched_plan: None,
                    dispatched_command_id: None,
                    use_simulator: self.simulator.active,
                    speech: self.utterance("Listening paused.", SpeechPriority::Normal, "pause"),
                    ui_status: "Paused".to_string(),
                    control_action: Some("PAUSE".to_string()),
                    verified_update: None,
                };
            }
            IntentKind::ResumeCompanion => {
                self.set_manual_pause(false, now_ms);
                return ProcessTranscriptResult {
                    envelope: env,
                    dispatched_plan: None,
                    dispatched_command_id: None,
                    use_simulator: self.simulator.active,
                    speech: self.utterance("Listening resumed.", SpeechPriority::Normal, "resume"),
                    ui_status: "Listening".to_string(),
                    control_action: Some("RESUME".to_string()),
                    verified_update: None,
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
                    verified_update: None,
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
                    verified_update: None,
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
                    verified_update: None,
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
                    verified_update: None,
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
                    verified_update: None,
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
                    verified_update: None,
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
                    verified_update: None,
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
                    verified_update: None,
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
                    verified_update: None,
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
                    verified_update: None,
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
                    verified_update: None,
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
                    verified_update: None,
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
                    validation_ms: 0,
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
                        verified_update: None,
                    };
                }
            }
            IntentKind::SequentialPlay { steps, confidence } => {
                if self.scheduler.pending_list().len() + steps.len() > crate::scheduler::MAX_QUEUE_LEN {
                    return ProcessTranscriptResult {
                        envelope: env,
                        dispatched_plan: None,
                        dispatched_command_id: None,
                        use_simulator: self.simulator.active,
                        speech: self.utterance("Command queue is full", SpeechPriority::Urgent, "queue_full"),
                        ui_status: "Command queue is full".to_string(),
                        control_action: None,
                        verified_update: None,
                    };
                }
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
                        validation_ms: 0,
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
                            verified_update: None,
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
            verified_update: tick.verified_update,
        }
    }

    #[expect(clippy::too_many_arguments, reason = "Atomic JNI input validation retains the captured session and input provenance")]
    pub fn handle_transcript_for_session(
        &mut self,
        source_session_id: u64,
        require_audio: bool,
        raw_transcript: &str,
        deck_cards: &[String],
        speech_onset_ms: u64,
        speech_endpoint_ms: u64,
        recognition_ms: u64,
        now_ms: u64,
    ) -> Result<ProcessTranscriptResult, &'static str> {
        if !self.session.is_session_eligible(source_session_id) {
            return Err("Transcript belongs to an inactive or stale session");
        }
        if require_audio && !self.session.is_audio_capture_allowed() {
            return Err("Speech input is no longer authorized");
        }
        // Apply provenance checks under the same mutex as session validation. Queue TTL
        // starts at dispatch, so it cannot detect an old callback arriving in this session.
        if require_audio && (speech_onset_ms == 0
            || speech_endpoint_ms < speech_onset_ms
            || speech_endpoint_ms > now_ms
            || now_ms.saturating_sub(speech_endpoint_ms) > 1200
            || speech_endpoint_ms.saturating_sub(speech_onset_ms) >= 15_000
            || recognition_ms > now_ms.saturating_sub(speech_endpoint_ms)) {
            return Err("Speech timing is invalid or older than 1200 ms; repeat the command");
        }
        Ok(self.handle_spoken_transcript(raw_transcript, deck_cards, speech_onset_ms,
            speech_endpoint_ms, recognition_ms, now_ms))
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
            let validation_start = std::time::Instant::now();
            let validation = validate_play_step(
                &self.session,
                head.session_id,
                &head.card,
                &head.zone,
                head.confidence,
                &state,
                self.geometry,
                &self.knowledge,
                now_ms,
            );
            let validation_ms = validation_start.elapsed().as_millis() as u64;
            match validation {
                ValidationOutcome::Ready(plan) => {
                    let mut cmd = self.scheduler.pop_head().unwrap();
                    cmd.status = ActionStatus::Executing;
                    cmd.status_reason = format!("Playing {} -> {}", plan.card, plan.zone);
                    cmd.plan = Some(plan.clone());
                    cmd.validation_ms = validation_ms;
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
        if active.command_id != command_id || !self.session.is_session_eligible(active.session_id) {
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
        self.scheduler.invalidate_session(self.session.current_session_id());
        self.vision.reset_for_session(self.session.current_session_id());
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
            speech_endpoint_ms: if rec.recognition_ms > 0 { rec.speech_endpoint_ms } else { 0 },
            recognition_ms: rec.recognition_ms,
            intent_ms: rec.intent_ms,
            validation_ms: rec.validation_ms,
            action_submitted_ms: rec.submitted_at_ms,
            action_complete_ms: if rec.gesture_dispatched { rec.completed_at_ms } else { 0 },
            verification_complete_ms: if rec.status == ActionStatus::Verified { rec.verified_at_ms } else { 0 },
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

    fn practice_engine(elixir: f32) -> (ZephyrusEngine, Vec<String>) {
        let mut engine = ZephyrusEngine::new(100);
        engine.set_permissions(full_perms(), 110);
        engine.on_foreground_package(ZEPHYRUS_PACKAGE, 120);
        engine.session.set_practice_mode(true, 130);
        let deck = ["Valkyrie", "Fireball", "Knight", "Giant", "Archers", "Arrows", "Musketeer", "Mini P.E.K.K.A"]
            .into_iter().map(String::from).collect::<Vec<_>>();
        engine.start_simulator(&deck, elixir, BattlePhase::Normal1x, 1000);
        (engine, deck)
    }

    #[test]
    fn pause_immediately_discards_pending_work_before_resume() {
        let (mut engine, deck) = practice_engine(0.0);
        engine.handle_spoken_transcript("Giant left", &deck, 900, 980, 20, 1000);
        assert_eq!(engine.scheduler.pending_list().len(), 1);
        let old_sid = engine.session.current_session_id();
        engine.handle_spoken_transcript("pause", &deck, 1000, 1010, 10, 1020);
        assert!(engine.scheduler.pending_list().is_empty());
        assert_ne!(engine.session.current_session_id(), old_sid);
        engine.handle_spoken_transcript("resume", &deck, 1030, 1040, 10, 1050);
        engine.tick_queue(20_000);
        assert!(engine.simulator.play_log.is_empty());
    }

    #[test]
    fn restarting_simulator_discards_old_pending_commands() {
        let (mut engine, deck) = practice_engine(0.0);
        engine.handle_spoken_transcript("Giant left", &deck, 900, 980, 20, 1000);
        assert_eq!(engine.scheduler.pending_list().len(), 1);
        engine.start_simulator(&deck, 10.0, BattlePhase::Double2x, 1100);
        engine.tick_queue(1110);
        assert!(engine.scheduler.pending_list().is_empty());
        assert!(engine.simulator.play_log.is_empty());
    }

    #[test]
    fn bare_stop_disables_practice_and_discards_pending_commands() {
        let (mut engine, deck) = practice_engine(0.0);
        engine.handle_spoken_transcript("Knight left", &deck, 0, 0, 0, 1010);
        assert_eq!(engine.scheduler.pending_list().len(), 1);
        let old_session = engine.session.current_session_id();
        let stopped = engine.handle_spoken_transcript("Stop", &deck, 0, 0, 0, 1020);
        assert!(matches!(stopped.envelope.intent, IntentKind::StopCompanion));
        assert!(!engine.simulator.active);
        assert!(engine.scheduler.pending_list().is_empty());
        assert_ne!(old_session, engine.session.current_session_id());
        engine.tick_queue(20_000);
        assert!(engine.simulator.play_log.is_empty());
    }

    #[test]
    fn stop_companion_deactivates_simulator_and_invalidates_observation() {
        let (mut engine, deck) = practice_engine(7.0);
        engine.handle_spoken_transcript("stop companion", &deck, 1000, 1010, 10, 1020);
        assert!(!engine.simulator.active);
        engine.tick_queue(1100);
        assert!(!engine.vision.current_state().observation_valid);
    }

    #[test]
    fn oversized_sequence_is_rejected_without_partial_queueing() {
        let (mut engine, deck) = practice_engine(0.0);
        engine.handle_spoken_transcript("Giant left", &deck, 900, 980, 20, 1000);
        let sequence = "Knight left then Fireball right then Giant left then Valkyrie middle then Archers right then Arrows left";
        let result = engine.handle_spoken_transcript(sequence, &deck, 1010, 1020, 10, 1030);
        assert!(result.ui_status.contains("full"));
        assert_eq!(engine.scheduler.pending_list().len(), 1);
        assert_eq!(engine.scheduler.pending_list()[0].card, "Giant");
    }

    #[test]
    fn frame_guard_rejects_old_tokens_old_timestamps_and_practice_frames() {
        let (mut engine, _) = practice_engine(7.0);
        let practice_sid = engine.session.current_session_id();
        assert!(engine.validate_screen_frame(practice_sid, 1000, 1010).is_err());
        engine.set_master_toggle(true, 1020);
        engine.on_foreground_package(CLASH_ROYALE_PACKAGE, 1030);
        let live_sid = engine.session.current_session_id();
        assert!(engine.validate_screen_frame(practice_sid, 1040, 1050).is_err());
        assert!(engine.validate_screen_frame(live_sid, 1000, 2201).is_err());
        assert!(engine.validate_screen_frame(live_sid, 2201, 2200).is_err());
        assert!(engine.validate_screen_frame(live_sid, 1000, 2200).is_ok());
    }

    #[test]
    fn typed_fixture_actions_do_not_fabricate_speech_latency() {
        let (mut engine, deck) = practice_engine(7.0);
        let result = engine.handle_spoken_transcript("Knight left", &deck, 0, 0, 0, 1010);
        assert!(result.dispatched_plan.is_some());
        let result_json = serde_json::to_value(&result).unwrap();
        assert_eq!(result_json["verified_update"]["status"], "VERIFIED",
            "Immediate simulator success must include observable outcome evidence");
        assert_eq!(engine.simulator.play_log.len(), 1);
        let metrics = engine.telemetry.summary();
        assert_eq!(metrics.speech_to_action.sample_count, 0);
        assert_eq!(metrics.speech_to_verified.sample_count, 0);
    }

    #[test]
    fn feedback_setting_changes_responses_without_a_spoken_mode_command() {
        let (mut engine, deck) = practice_engine(7.0);
        assert!(engine.set_feedback_mode("BEGINNER"));
        let beginner = engine.handle_spoken_transcript("hand", &deck, 0, 0, 0, 1010);
        assert!(beginner.speech.unwrap().text.contains("Say a card name and lane"));
        assert!(engine.set_feedback_mode("SILENT"));
        assert!(engine.handle_spoken_transcript("hand", &deck, 0, 0, 0, 1020).speech.is_none());
        assert!(engine.set_feedback_mode("MINIMAL"));
        engine.start_simulator(&deck, 0.0, BattlePhase::Normal1x, 1030);
        let wait = engine.handle_spoken_transcript("Giant left", &deck, 0, 0, 0, 1040);
        assert!(wait.speech.is_none());
        assert_eq!(engine.scheduler.pending_list().len(), 1);
        assert!(engine.set_feedback_mode("NORMAL"));
        assert!(engine.handle_spoken_transcript("hand", &deck, 0, 0, 0, 1050).speech.is_some());
    }

    #[test]
    fn feedback_setting_cannot_activate_resources_or_accept_unknown_modes() {
        let mut engine = ZephyrusEngine::new(100);
        let before = engine.session.snapshot();
        assert!(engine.set_feedback_mode("SILENT"));
        assert!(!engine.set_feedback_mode("LOUD"));
        assert_eq!(engine.feedback_mode, FeedbackModePref::Silent);
        assert_eq!(engine.session.snapshot(), before);
        assert!(!engine.session.is_audio_capture_allowed());
        assert!(!engine.simulator.active);
        assert!(!engine.vision.is_ready());
        assert!(engine.scheduler.pending_list().is_empty());
        assert_eq!(engine.telemetry.summary().intent_parse_us.sample_count, 0);
    }

    #[test]
    fn stale_transcript_cannot_be_relabelled_as_current_typed_practice() {
        let (mut engine, deck) = practice_engine(7.0);
        let captured_session = engine.session.current_session_id();
        engine.set_permissions(PermissionSnapshot::default(), 1010);
        assert!(engine.session.is_session_eligible(engine.session.current_session_id()));
        assert!(engine.handle_transcript_for_session(captured_session, true, "Knight left", &deck,
            900, 980, 20, 1020).is_err());
        assert!(engine.simulator.play_log.is_empty());
        assert!(engine.scheduler.pending_list().is_empty());
    }

    #[test]
    fn spoken_transcript_requires_audio_but_current_typed_input_does_not() {
        let (mut engine, deck) = practice_engine(7.0);
        engine.set_permissions(PermissionSnapshot::default(), 1010);
        let current = engine.session.current_session_id();
        assert!(engine.handle_transcript_for_session(current, true, "Knight left", &deck,
            900, 980, 20, 1020).is_err());
        assert!(engine.simulator.play_log.is_empty());
        assert!(engine.handle_transcript_for_session(current, false, "Knight left", &deck,
            0, 0, 0, 1030).unwrap().dispatched_plan.is_some());
        assert_eq!(engine.simulator.play_log.len(), 1);
    }

    #[test]
    fn same_session_delayed_or_invalid_speech_cannot_create_fresh_commands() {
        for (onset, endpoint, recognition, now) in [
            (900, 980, 20, 3000), // delayed callback in the same eligible session
            (990, 980, 20, 1010), // reversed speech boundaries
            (900, 1020, 20, 1010), // future speech end
            (0, 0, 0, 1010), // missing voice provenance
            (900, 980, 40, 1010), // recognition completion in the future
        ] {
            let (mut engine, deck) = practice_engine(7.0);
            let sid = engine.session.current_session_id();
            assert!(engine.handle_transcript_for_session(sid, true, "Knight left", &deck,
                onset, endpoint, recognition, now).is_err(), "invalid voice times were accepted");
            assert!(engine.simulator.play_log.is_empty());
            assert!(engine.scheduler.pending_list().is_empty());
        }
        let (mut engine, deck) = practice_engine(7.0);
        let sid = engine.session.current_session_id();
        assert!(engine.handle_transcript_for_session(sid, true, "Knight left", &deck,
            900, 980, 20, 1010).unwrap().dispatched_plan.is_some());
    }

    #[test]
    fn visual_change_cannot_verify_before_gesture_ack_and_missing_ack_times_out() {
        let (mut engine, deck) = practice_engine(7.0);
        engine.simulator.stop();
        let result = engine.handle_spoken_transcript("Knight left", &deck, 900, 980, 20, 1010);
        assert!(result.dispatched_command_id.is_some());
        let sid = engine.session.current_session_id();
        engine.vision.apply_simulator_state(sid,
            [Some("Valkyrie".into()), Some("Fireball".into()), Some("Archers".into()), Some("Giant".into())],
            Some("Arrows".into()), 4.0, BattlePhase::Normal1x, 1100, &engine.knowledge);
        assert!(engine.tick_queue(1200).verified_update.is_none(),
            "An unrelated visual change cannot confirm an unacknowledged gesture");
        let timeout = engine.tick_queue(3000).verified_update.unwrap();
        assert_eq!(timeout.status, ActionStatus::Failed);
        assert!(engine.scheduler.active().is_none());
        assert_eq!(engine.telemetry.summary().speech_to_verified.sample_count, 0);
    }

    #[test]
    fn missing_slot_observation_cannot_falsely_verify_a_play() {
        let (mut engine, deck) = practice_engine(7.0);
        engine.simulator.stop();
        let result = engine.handle_spoken_transcript("Knight left", &deck, 900, 980, 20, 1010);
        engine.report_gesture_result(result.dispatched_command_id.unwrap(), true, 1050);
        let sid = engine.session.current_session_id();
        engine.vision.apply_simulator_state(sid,
            [Some("Valkyrie".into()), Some("Fireball".into()), None, Some("Giant".into())],
            Some("Arrows".into()), 7.0, BattlePhase::Normal1x, 1100, &engine.knowledge);
        assert!(engine.tick_queue(1200).verified_update.is_none(),
            "An unrecognized slot is not positive evidence that a card cycled");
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
        assert_eq!(engine.telemetry.summary().speech_to_verified.sample_count, 1,
            "A verification timeout must not be reported as successful verification latency");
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
        assert_eq!(engine.telemetry.summary().speech_to_action.sample_count, 0,
            "A failed gesture is not an action completion latency sample");
        assert_eq!(engine.telemetry.summary().speech_to_verified.sample_count, 0);
    }
}
