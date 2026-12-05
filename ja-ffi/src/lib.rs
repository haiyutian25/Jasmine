//! UniFFI 桥接层。
//!
//! 只做三件事：类型映射、错误映射、把 `ja-core` / `ja-llm` / `ja-telemetry` 组装起来。
//! 业务逻辑一律不落在这里。

uniffi::setup_scaffolding!("jasmine");

mod agent;
mod error;
mod types;

pub use agent::{init_telemetry, telemetry_reset, telemetry_snapshot, JasmineAgent};
pub use error::FfiError;
pub use types::{
    FfiAgentConfig, FfiMessage, FfiMetrics, FfiTurnResult, LogFormat, LogLevel, TelemetryOptions,
};
