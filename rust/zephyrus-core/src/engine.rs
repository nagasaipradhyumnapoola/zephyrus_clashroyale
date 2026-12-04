use crate::intent::{FeedbackModePref, IntentEnvelope, IntentParser};
use crate::knowledge::KnowledgeBase;
use crate::session::{PermissionSnapshot, SessionManager, SessionSnapshot};
use crate::spatial::ScreenGeometry;
use crate::telemetry::{LatencyMetrics, TelemetryTracker};
use crate::vision::VisionPipeline;
use crate::CORE_VERSION;
use serde::Serialize;

#[derive(Debug, Serialize)]
pub struct EngineHealth {
    pub core_version: &'static str,
    pub session: SessionSnapshot,
    pub audio_capture_allowed: bool,
    pub vision_ready: bool,
    pub telemetry: LatencyMetrics,
    pub knowledge_cards: usize,
}

pub struct ZephyrusEngine {
    pub session: SessionManager,
    pub telemetry: TelemetryTracker,
    pub knowledge: KnowledgeBase,
    pub parser: IntentParser,
    pub vision: VisionPipeline,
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
            geometry: ScreenGeometry::default(),
            feedback_mode: FeedbackModePref::Normal,
            next_command_id: 1,
        }
    }

    pub fn version(&self) -> &'static str {
        CORE_VERSION
    }

    pub fn set_master_toggle(&mut self, enabled: bool, now_ms: u64) -> SessionSnapshot {
        self.session.set_master_toggle(enabled, now_ms)
    }

    pub fn set_permissions(&mut self, perms: PermissionSnapshot, now_ms: u64) -> SessionSnapshot {
        self.session.set_permissions(perms, now_ms)
    }

    pub fn on_foreground_package(&mut self, pkg: &str, now_ms: u64) -> SessionSnapshot {
        self.session.on_foreground_package(pkg, now_ms)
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

    pub fn health(&self) -> EngineHealth {
        EngineHealth {
            core_version: CORE_VERSION,
            session: self.session.snapshot(),
            audio_capture_allowed: self.session.is_audio_capture_allowed(),
            vision_ready: self.vision.is_ready(),
            telemetry: self.telemetry.summary(),
            knowledge_cards: self.knowledge.all_card_names().len(),
        }
    }
}
