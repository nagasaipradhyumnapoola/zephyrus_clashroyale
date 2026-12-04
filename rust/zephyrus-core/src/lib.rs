pub mod aliases;
pub mod delta;
pub mod elixir;
pub mod engine;
pub mod error;
pub mod game_state;
pub mod intent;
pub mod jni_bridge;
pub mod knowledge;
pub mod response;
pub mod session;
pub mod spatial;
pub mod telemetry;
pub mod vision;

pub use engine::ZephyrusEngine;
pub use error::{ZephyrusError, ZephyrusResult};
pub use game_state::{GameStateSnapshot, HandSlotState};
pub use intent::{FeedbackModePref, IntentEnvelope, IntentKind, IntentParser, PlayStep};
pub use knowledge::KnowledgeBase;
pub use response::{EchoResponseEngine, SpeechPriority, SpokenUtterance};
pub use session::{LifecycleState, PermissionSnapshot, SessionSnapshot};
pub use spatial::{CalibratedRois, ScreenGeometry, ScreenPoint, ZoneResolution};
pub use telemetry::{LatencyBreakdown, LatencyMetrics, PipelineStage};

pub const CORE_VERSION: &str = "0.5.0-rust";
