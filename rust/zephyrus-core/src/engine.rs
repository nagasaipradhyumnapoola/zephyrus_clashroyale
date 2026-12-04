use crate::session::{PermissionSnapshot, SessionManager, SessionSnapshot};
use crate::telemetry::{LatencyMetrics, TelemetryTracker};
use crate::CORE_VERSION;
use serde::Serialize;

#[derive(Debug, Serialize)]
pub struct EngineHealth {
    pub core_version: &'static str,
    pub session: SessionSnapshot,
    pub audio_capture_allowed: bool,
    pub telemetry: LatencyMetrics,
}

#[derive(Debug)]
pub struct ZephyrusEngine {
    pub session: SessionManager,
    pub telemetry: TelemetryTracker,
}

impl ZephyrusEngine {
    pub fn new(now_ms: u64) -> Self {
        Self {
            session: SessionManager::new(now_ms),
            telemetry: TelemetryTracker::new(512),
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

    pub fn health(&self) -> EngineHealth {
        EngineHealth {
            core_version: CORE_VERSION,
            session: self.session.snapshot(),
            audio_capture_allowed: self.session.is_audio_capture_allowed(),
            telemetry: self.telemetry.summary(),
        }
    }
}
