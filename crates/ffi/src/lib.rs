//! UniFFI 桥接层。
//!
//! 只做三件事：类型映射、错误映射、把各 crate 组装起来。
//! 业务逻辑一律不落在这里。

uniffi::setup_scaffolding!("jasmine");

mod api;
mod error;
mod session;

pub use api::{
    FfiAgentConfig, FfiMessage, FfiMetrics, FfiTurnResult, LogFormat, LogLevel, TelemetryOptions,
    init_telemetry, telemetry_reset, telemetry_snapshot, version,
};
pub use error::FfiError;
pub use session::JasmineAgent;
