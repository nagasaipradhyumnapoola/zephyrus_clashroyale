use serde::{Deserialize, Serialize};
use std::fmt;

#[derive(Debug, Clone, Serialize, Deserialize, PartialEq, Eq)]
#[serde(tag = "code", content = "detail")]
pub enum ZephyrusError {
    InvalidArgument(String),
    InvalidSession(String),
    PermissionMissing(String),
    NotInEligibleGame(String),
    LowConfidence(String),
    InsufficientElixir { required: u8, available: u8 },
    CardUnavailable(String),
    AmbiguousLocation(String),
    StaleObservation { age_ms: u64, max_age_ms: u64 },
    InternalState(String),
}

impl fmt::Display for ZephyrusError {
    fn fmt(&self, f: &mut fmt::Formatter<'_>) -> fmt::Result {
        match self {
            ZephyrusError::InvalidArgument(msg) => write!(f, "Invalid argument: {msg}"),
            ZephyrusError::InvalidSession(msg) => write!(f, "Invalid session: {msg}"),
            ZephyrusError::PermissionMissing(msg) => write!(f, "Permission missing: {msg}"),
            ZephyrusError::NotInEligibleGame(msg) => write!(f, "Not in Clash Royale: {msg}"),
            ZephyrusError::LowConfidence(msg) => write!(f, "Low confidence: {msg}"),
            ZephyrusError::InsufficientElixir { required, available } => {
                write!(f, "Need {required} elixir, only {available} available")
            }
            ZephyrusError::CardUnavailable(msg) => write!(f, "Card unavailable: {msg}"),
            ZephyrusError::AmbiguousLocation(msg) => write!(f, "Ambiguous location: {msg}"),
            ZephyrusError::StaleObservation { age_ms, max_age_ms } => {
                write!(f, "Observation stale ({age_ms}ms > {max_age_ms}ms)")
            }
            ZephyrusError::InternalState(msg) => write!(f, "Internal error: {msg}"),
        }
    }
}

impl std::error::Error for ZephyrusError {}

pub type ZephyrusResult<T> = Result<T, ZephyrusError>;
