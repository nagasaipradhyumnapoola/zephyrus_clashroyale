use serde::{Deserialize, Serialize};

pub const CLASH_ROYALE_PACKAGE: &str = "com.supercell.clashroyale";
pub const ZEPHYRUS_PACKAGE: &str = "com.zephyrus.controller";

#[derive(Debug, Clone, Copy, Serialize, Deserialize, PartialEq, Eq)]
#[serde(rename_all = "SCREAMING_SNAKE_CASE")]
pub enum LifecycleState {
    Disabled,
    Standby,
    NeedsPermission,
    Activating,
    GameLobby,
    BattleActive,
    Paused,
    SessionEnded,
    Error,
}

#[derive(Debug, Clone, Copy, Serialize, Deserialize, Default, PartialEq, Eq)]
pub struct PermissionSnapshot {
    pub microphone: bool,
    pub overlay: bool,
    pub accessibility: bool,
    pub projection_consent: bool,
    pub notifications: bool,
}

impl PermissionSnapshot {
    pub fn core_ready(&self) -> bool {
        self.microphone && self.overlay && self.accessibility
    }

    pub fn vision_ready(&self) -> bool {
        self.projection_consent
    }

    pub fn missing_labels(&self) -> Vec<&'static str> {
        let mut out = Vec::new();
        if !self.microphone {
            out.push("microphone");
        }
        if !self.overlay {
            out.push("overlay");
        }
        if !self.accessibility {
            out.push("accessibility");
        }
        if !self.projection_consent {
            out.push("screen_capture");
        }
        if !self.notifications {
            out.push("notifications");
        }
        out
    }
}

#[derive(Debug, Clone, Serialize, Deserialize, PartialEq, Eq)]
pub struct SessionSnapshot {
    pub state: LifecycleState,
    pub session_id: u64,
    pub master_enabled: bool,
    pub foreground_package: String,
    pub screen_locked: bool,
    pub practice_mode: bool,
    pub manually_paused: bool,
    pub permissions: PermissionSnapshot,
    pub last_transition_ms: u64,
    pub reason: String,
}

#[derive(Debug)]
pub struct SessionManager {
    state: LifecycleState,
    session_id: u64,
    master_enabled: bool,
    foreground_package: String,
    screen_locked: bool,
    practice_mode: bool,
    manually_paused: bool,
    permissions: PermissionSnapshot,
    last_transition_ms: u64,
    reason: String,
    subsystem_error: Option<String>,
}

impl SessionManager {
    pub fn new(now_ms: u64) -> Self {
        Self {
            state: LifecycleState::Disabled,
            session_id: 0,
            master_enabled: false,
            foreground_package: String::new(),
            screen_locked: false,
            practice_mode: false,
            manually_paused: false,
            permissions: PermissionSnapshot::default(),
            last_transition_ms: now_ms,
            reason: "Initialized in DISABLED".to_string(),
            subsystem_error: None,
        }
    }

    pub fn snapshot(&self) -> SessionSnapshot {
        SessionSnapshot {
            state: self.state,
            session_id: self.session_id,
            master_enabled: self.master_enabled,
            foreground_package: self.foreground_package.clone(),
            screen_locked: self.screen_locked,
            practice_mode: self.practice_mode,
            manually_paused: self.manually_paused,
            permissions: self.permissions,
            last_transition_ms: self.last_transition_ms,
            reason: self.reason.clone(),
        }
    }

    pub fn current_session_id(&self) -> u64 {
        self.session_id
    }

    pub fn is_session_eligible(&self, session_id: u64) -> bool {
        session_id != 0
            && session_id == self.session_id
            && matches!(
                self.state,
                LifecycleState::Activating | LifecycleState::GameLobby | LifecycleState::BattleActive
            )
    }

    pub fn is_audio_capture_allowed(&self) -> bool {
        if !self.master_enabled && !self.practice_mode {
            return false;
        }
        if self.screen_locked || self.manually_paused {
            return false;
        }
        if self.practice_mode && self.foreground_package == ZEPHYRUS_PACKAGE {
            return self.permissions.microphone && self.is_session_eligible(self.session_id);
        }
        self.foreground_package == CLASH_ROYALE_PACKAGE
            && self.permissions.core_ready()
            && matches!(
                self.state,
                LifecycleState::Activating | LifecycleState::GameLobby | LifecycleState::BattleActive
            )
    }

    pub fn set_master_toggle(&mut self, enabled: bool, now_ms: u64) -> SessionSnapshot {
        self.master_enabled = enabled;
        self.subsystem_error = None;
        if !enabled {
            self.manually_paused = false;
            self.practice_mode = false;
            self.transition_to(LifecycleState::Disabled, now_ms, "Master toggle disabled", true);
        } else {
            self.evaluate(now_ms, "Master toggle armed");
        }
        self.snapshot()
    }

    pub fn set_permissions(&mut self, permissions: PermissionSnapshot, now_ms: u64) -> SessionSnapshot {
        let microphone_changed = self.permissions.microphone != permissions.microphone;
        let previous_session_id = self.session_id;
        self.permissions = permissions;
        self.evaluate(now_ms, "Permissions updated");
        // Practice remains available to typed input, but old audio work is revoked.
        if microphone_changed && previous_session_id == self.session_id
            && self.is_session_eligible(self.session_id) {
            self.session_id = self.session_id.saturating_add(1).max(1);
        }
        self.snapshot()
    }

    pub fn on_foreground_package(&mut self, package_name: &str, now_ms: u64) -> SessionSnapshot {
        let old_package = self.foreground_package.clone();
        let old_session_id = self.session_id;
        self.foreground_package = package_name.trim().to_string();
        if self.foreground_package != ZEPHYRUS_PACKAGE && self.practice_mode {
            self.practice_mode = false;
        }
        self.evaluate(now_ms, "Foreground package changed");
        if old_package != self.foreground_package && old_session_id == self.session_id
            && self.is_session_eligible(self.session_id) {
            self.session_id = self.session_id.saturating_add(1).max(1);
        }
        self.snapshot()
    }

    pub fn on_screen_lock(&mut self, locked: bool, now_ms: u64) -> SessionSnapshot {
        self.screen_locked = locked;
        self.evaluate(now_ms, if locked { "Screen locked" } else { "Screen unlocked" });
        self.snapshot()
    }

    pub fn set_manual_pause(&mut self, paused: bool, now_ms: u64) -> SessionSnapshot {
        self.manually_paused = paused;
        self.evaluate(now_ms, if paused { "Paused by user" } else { "Resumed by user" });
        self.snapshot()
    }

    pub fn set_practice_mode(&mut self, enabled: bool, now_ms: u64) -> SessionSnapshot {
        let changed_adapter = self.practice_mode != enabled;
        let old_session_id = self.session_id;
        self.practice_mode = enabled;
        self.evaluate(
            now_ms,
            if enabled { "Practice simulator enabled" } else { "Practice simulator closed" },
        );
        if changed_adapter && old_session_id == self.session_id && self.is_session_eligible(self.session_id) {
            self.session_id = self.session_id.saturating_add(1).max(1);
        }
        self.snapshot()
    }

    pub fn set_battle_active(&mut self, active: bool, now_ms: u64) -> SessionSnapshot {
        if !self.master_enabled && !self.practice_mode {
            return self.snapshot();
        }
        if matches!(
            self.state,
            LifecycleState::Activating | LifecycleState::GameLobby | LifecycleState::BattleActive
        ) {
            let next = if active {
                LifecycleState::BattleActive
            } else if self.state == LifecycleState::BattleActive {
                LifecycleState::SessionEnded
            } else {
                LifecycleState::GameLobby
            };
            self.transition_to(
                next,
                now_ms,
                if active { "Battle active detected" } else { "Battle ended / lobby" },
                false,
            );
        }
        self.snapshot()
    }

    pub fn report_subsystem_error(&mut self, detail: &str, now_ms: u64) -> SessionSnapshot {
        self.subsystem_error = Some(detail.to_string());
        self.transition_to(LifecycleState::Error, now_ms, detail, true);
        self.snapshot()
    }

    pub fn clear_error(&mut self, now_ms: u64) -> SessionSnapshot {
        self.subsystem_error = None;
        self.evaluate(now_ms, "Cleared recoverable error");
        self.snapshot()
    }

    fn evaluate(&mut self, now_ms: u64, trigger: &str) {
        if let Some(err) = self.subsystem_error.clone() {
            self.transition_to(LifecycleState::Error, now_ms, &err, true);
            return;
        }

        if self.practice_mode && self.foreground_package == ZEPHYRUS_PACKAGE && !self.screen_locked {
            // Typed practice is independent of microphone/overlay/accessibility.
            // is_audio_capture_allowed separately requires microphone permission.
            if self.manually_paused {
                self.transition_to(LifecycleState::Paused, now_ms, trigger, false);
                return;
            }
            let bump = !matches!(
                self.state,
                LifecycleState::Activating | LifecycleState::GameLobby | LifecycleState::BattleActive
            );
            self.transition_to(LifecycleState::BattleActive, now_ms, trigger, bump);
            return;
        }

        if !self.master_enabled {
            self.transition_to(LifecycleState::Disabled, now_ms, trigger, true);
            return;
        }

        if self.screen_locked {
            self.transition_to(LifecycleState::Paused, now_ms, "Screen locked", true);
            return;
        }

        if self.foreground_package != CLASH_ROYALE_PACKAGE {
            // Leaving Clash Royale suspends active listening & invalidates session work.
            let was_active = matches!(
                self.state,
                LifecycleState::Activating | LifecycleState::GameLobby | LifecycleState::BattleActive
            );
            let reason = if was_active {
                "Suspended: Clash Royale left foreground"
            } else {
                trigger
            };
            self.transition_to(LifecycleState::Standby, now_ms, reason, true);
            return;
        }

        if !self.permissions.core_ready() {
            let missing = self.permissions.missing_labels().join(", ");
            self.transition_to(
                LifecycleState::NeedsPermission,
                now_ms,
                &format!("Missing permissions: {missing}"),
                true,
            );
            return;
        }

        if self.manually_paused {
            self.transition_to(LifecycleState::Paused, now_ms, trigger, false);
            return;
        }

        match self.state {
            LifecycleState::Activating | LifecycleState::GameLobby | LifecycleState::BattleActive => {
                // Keep active session intact
            }
            _ => {
                // Start a fresh session ID whenever entering eligible Clash Royale session
                self.transition_to(LifecycleState::GameLobby, now_ms, "Clash Royale foreground active", true);
            }
        }
    }

    fn transition_to(&mut self, next: LifecycleState, now_ms: u64, reason: &str, rotate_session: bool) {
        let was_eligible = self.is_session_eligible(self.session_id);
        let next_eligible = matches!(next,
            LifecycleState::Activating | LifecycleState::GameLobby | LifecycleState::BattleActive);
        // Every exit, including pause/lock/battle end, revokes delayed callbacks.
        if rotate_session || (was_eligible && !next_eligible) {
            self.session_id = self.session_id.saturating_add(1).max(1);
        }
        self.state = next;
        self.last_transition_ms = now_ms;
        self.reason = reason.to_string();
    }
}

#[cfg(test)]
mod tests {
    use super::*;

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
    fn pause_lock_and_battle_end_rotate_active_tokens() {
        for transition in ["pause", "lock", "battle_end"] {
            let mut mgr = SessionManager::new(100);
            mgr.set_permissions(full_perms(), 110);
            mgr.set_master_toggle(true, 120);
            mgr.on_foreground_package(CLASH_ROYALE_PACKAGE, 200);
            mgr.set_battle_active(true, 210);
            let old = mgr.current_session_id();
            match transition {
                "pause" => { mgr.set_manual_pause(true, 220); }
                "lock" => { mgr.on_screen_lock(true, 220); }
                _ => { mgr.set_battle_active(false, 220); }
            }
            assert_ne!(mgr.current_session_id(), old, "{transition} must invalidate callbacks immediately");
            assert!(!mgr.is_session_eligible(old));
        }
    }

    #[test]
    fn subsystem_error_blocks_practice_audio() {
        let mut mgr = SessionManager::new(100);
        mgr.set_permissions(full_perms(), 110);
        mgr.on_foreground_package(ZEPHYRUS_PACKAGE, 120);
        mgr.set_practice_mode(true, 130);
        mgr.report_subsystem_error("capture stopped", 140);
        assert!(!mgr.is_audio_capture_allowed());
    }

    #[test]
    fn typed_practice_is_eligible_without_android_permissions_but_audio_is_blocked() {
        let mut mgr = SessionManager::new(100);
        mgr.on_foreground_package(ZEPHYRUS_PACKAGE, 110);
        let practice = mgr.set_practice_mode(true, 120);
        assert_eq!(practice.state, LifecycleState::BattleActive);
        assert!(mgr.is_session_eligible(practice.session_id));
        assert!(!mgr.is_audio_capture_allowed());
        mgr.set_permissions(PermissionSnapshot { microphone: true, ..Default::default() }, 130);
        assert!(mgr.is_audio_capture_allowed());
    }

    #[test]
    fn microphone_revocation_rotates_practice_token_even_when_typed_mode_stays_eligible() {
        let mut mgr = SessionManager::new(100);
        mgr.set_permissions(full_perms(), 110);
        mgr.on_foreground_package(ZEPHYRUS_PACKAGE, 120);
        mgr.set_practice_mode(true, 130);
        let audio_session = mgr.current_session_id();
        mgr.set_permissions(PermissionSnapshot::default(), 140);
        assert!(!mgr.is_audio_capture_allowed());
        assert!(mgr.is_session_eligible(mgr.current_session_id()));
        assert!(!mgr.is_session_eligible(audio_session), "A delayed transcript must not survive permission revocation");
    }

    #[test]
    fn standby_outside_clash_royale_blocks_audio() {
        let mut mgr = SessionManager::new(100);
        mgr.set_permissions(full_perms(), 110);
        let snap = mgr.set_master_toggle(true, 120);
        assert_eq!(snap.state, LifecycleState::Standby);
        assert!(!mgr.is_audio_capture_allowed());
    }

    #[test]
    fn activates_only_in_clash_royale_and_invalidates_on_exit() {
        let mut mgr = SessionManager::new(100);
        mgr.set_permissions(full_perms(), 110);
        mgr.set_master_toggle(true, 120);

        let cr = mgr.on_foreground_package(CLASH_ROYALE_PACKAGE, 200);
        assert_eq!(cr.state, LifecycleState::GameLobby);
        assert!(mgr.is_audio_capture_allowed());
        let first_session = cr.session_id;
        assert!(mgr.is_session_eligible(first_session));

        let left = mgr.on_foreground_package("com.android.launcher", 300);
        assert_eq!(left.state, LifecycleState::Standby);
        assert!(!mgr.is_audio_capture_allowed());
        assert!(!mgr.is_session_eligible(first_session));

        let returned = mgr.on_foreground_package(CLASH_ROYALE_PACKAGE, 400);
        assert!(returned.session_id > first_session);
        assert!(!mgr.is_session_eligible(first_session));
        assert!(mgr.is_session_eligible(returned.session_id));
    }

    #[test]
    fn lock_screen_pauses_and_blocks_audio() {
        let mut mgr = SessionManager::new(100);
        mgr.set_permissions(full_perms(), 110);
        mgr.set_master_toggle(true, 120);
        mgr.on_foreground_package(CLASH_ROYALE_PACKAGE, 200);
        let locked = mgr.on_screen_lock(true, 250);
        assert_eq!(locked.state, LifecycleState::Paused);
        assert!(!mgr.is_audio_capture_allowed());
    }

    #[test]
    fn revoking_permission_during_match_suspends_immediately() {
        let mut mgr = SessionManager::new(100);
        mgr.set_permissions(full_perms(), 110);
        mgr.set_master_toggle(true, 120);
        mgr.on_foreground_package(CLASH_ROYALE_PACKAGE, 200);
        let battle = mgr.set_battle_active(true, 210);
        assert_eq!(battle.state, LifecycleState::BattleActive);
        assert!(mgr.is_audio_capture_allowed());

        let mut revoked = full_perms();
        revoked.microphone = false;
        let after = mgr.set_permissions(revoked, 260);
        assert_eq!(after.state, LifecycleState::NeedsPermission);
        assert!(!mgr.is_audio_capture_allowed());
    }

    #[test]
    fn practice_mode_requires_zephyrus_foreground() {
        let mut mgr = SessionManager::new(100);
        mgr.set_permissions(full_perms(), 110);
        mgr.on_foreground_package(ZEPHYRUS_PACKAGE, 120);
        let practice = mgr.set_practice_mode(true, 130);
        assert_eq!(practice.state, LifecycleState::BattleActive);
        assert!(mgr.is_audio_capture_allowed());

        // Switching to unrelated app immediately exits practice mode & suspends audio
        let left = mgr.on_foreground_package("com.android.chrome", 200);
        assert_eq!(left.state, LifecycleState::Disabled);
        assert!(!mgr.is_audio_capture_allowed());
    }
}
