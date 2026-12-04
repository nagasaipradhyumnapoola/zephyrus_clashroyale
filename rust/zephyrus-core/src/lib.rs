pub mod aliases;
pub mod engine;
pub mod error;
pub mod intent;
pub mod jni_bridge;
pub mod knowledge;
pub mod response;
pub mod session;
pub mod telemetry;

pub use engine::ZephyrusEngine;
pub use error::{ZephyrusError, ZephyrusResult};
pub use intent::{FeedbackModePref, IntentEnvelope, IntentKind, IntentParser, PlayStep};
pub use knowledge::KnowledgeBase;
pub use response::{EchoResponseEngine, SpeechPriority, SpokenUtterance};
pub use session::{LifecycleState, PermissionSnapshot, SessionSnapshot};
pub use telemetry::{LatencyBreakdown, LatencyMetrics, PipelineStage};

pub const CORE_VERSION: &str = "0.4.0-rust";
