use crate::validator::ValidatedActionPlan;
use serde::{Deserialize, Serialize};
use std::collections::VecDeque;

pub const MAX_QUEUE_LEN: usize = 6;
pub const COMMAND_TTL_MS: u64 = 12_000;

#[derive(Debug, Clone, Copy, Serialize, Deserialize, PartialEq, Eq)]
#[serde(rename_all = "SCREAMING_SNAKE_CASE")]
pub enum ActionStatus {
    Recognized,
    Interpreted,
    Validated,
    Pending,
    Executing,
    Verified,
    Failed,
    Cancelled,
    Expired,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct CommandRecord {
    pub command_id: u64,
    pub session_id: u64,
    pub created_at_ms: u64,
    pub speech_onset_ms: u64,
    pub speech_endpoint_ms: u64,
    pub recognition_ms: u64,
    pub intent_ms: u64,
    #[serde(default)]
    pub validation_ms: u64,
    pub raw_transcript: String,
    pub card: String,
    pub zone: String,
    pub confidence: f32,
    pub status: ActionStatus,
    pub status_reason: String,
    pub plan: Option<ValidatedActionPlan>,
    pub submitted_at_ms: u64,
    pub completed_at_ms: u64,
    pub verified_at_ms: u64,
    pub gesture_dispatched: bool,
}

#[derive(Debug, Default)]
pub struct CommandScheduler {
    queue: VecDeque<CommandRecord>,
    active: Option<CommandRecord>,
    last_finished: Option<CommandRecord>,
}

impl CommandScheduler {
    pub fn new() -> Self {
        Self::default()
    }

    pub fn enqueue(&mut self, mut rec: CommandRecord) -> Result<(), String> {
        if self.queue.len() >= MAX_QUEUE_LEN {
            return Err("Command queue is full".to_string());
        }
        rec.status = ActionStatus::Pending;
        self.queue.push_back(rec);
        Ok(())
    }

    pub fn expire_stale(&mut self, current_session_id: u64, now_ms: u64) -> usize {
        let mut expired = 0usize;
        let mut kept = VecDeque::with_capacity(self.queue.len());
        while let Some(mut item) = self.queue.pop_front() {
            if item.session_id != current_session_id
                || now_ms.saturating_sub(item.created_at_ms) > COMMAND_TTL_MS
            {
                item.status = ActionStatus::Expired;
                item.status_reason = if item.session_id != current_session_id {
                    "Session changed".to_string()
                } else {
                    "Command timed out".to_string()
                };
                self.last_finished = Some(item);
                expired += 1;
            } else {
                kept.push_back(item);
            }
        }
        self.queue = kept;
        expired
    }

    pub fn cancel_all(&mut self, now_ms: u64) -> usize {
        let mut count = 0usize;
        if let Some(mut act) = self.active.take() {
            act.status = ActionStatus::Cancelled;
            act.status_reason = "Cancelled by user".to_string();
            act.verified_at_ms = now_ms;
            self.last_finished = Some(act);
            count += 1;
        }
        while let Some(mut item) = self.queue.pop_front() {
            item.status = ActionStatus::Cancelled;
            item.status_reason = "Cancelled by user".to_string();
            item.verified_at_ms = now_ms;
            self.last_finished = Some(item);
            count += 1;
        }
        count
    }

    pub fn invalidate_session(&mut self, _new_session_id: u64) {
        if let Some(mut act) = self.active.take() {
            act.status = ActionStatus::Expired;
            act.status_reason = "Session ended".to_string();
            self.last_finished = Some(act);
        }
        while let Some(mut item) = self.queue.pop_front() {
            item.status = ActionStatus::Expired;
            item.status_reason = "Session ended".to_string();
            self.last_finished = Some(item);
        }
    }

    pub fn peek_head(&self) -> Option<&CommandRecord> {
        self.queue.front()
    }

    pub fn pop_head(&mut self) -> Option<CommandRecord> {
        self.queue.pop_front()
    }

    pub fn set_active(&mut self, rec: CommandRecord) {
        self.active = Some(rec);
    }

    pub fn active(&self) -> Option<&CommandRecord> {
        self.active.as_ref()
    }

    pub fn active_mut(&mut self) -> Option<&mut CommandRecord> {
        self.active.as_mut()
    }

    pub fn finish_active(&mut self, rec: CommandRecord) {
        self.active = None;
        self.last_finished = Some(rec);
    }

    pub fn pending_list(&self) -> Vec<CommandRecord> {
        self.queue.iter().cloned().collect()
    }

    pub fn last_command(&self) -> Option<&CommandRecord> {
        self.active.as_ref().or(self.last_finished.as_ref())
    }
}
