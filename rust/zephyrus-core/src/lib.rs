pub mod engine;
pub mod error;
pub mod jni_bridge;
pub mod session;
pub mod telemetry;

pub use engine::ZephyrusEngine;
pub use error::{ZephyrusError, ZephyrusResult};
pub use session::{LifecycleState, PermissionSnapshot, SessionSnapshot};
pub use telemetry::{LatencyBreakdown, LatencyMetrics, PipelineStage};

pub const CORE_VERSION: &str = "0.2.0-rust";
