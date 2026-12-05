//! 遥测：tracing 日志初始化 + Agent 指标。
//!
//! 与 `jasmine-protocol` 的关系是「实现端口，不反向依赖」：
//! `jasmine-protocol` 定义 [`jasmine_protocol::TurnObserver`]，这里提供 [`AgentMetrics`] 实现。

pub mod init;
pub mod metrics;

pub use init::{init, InitError, LogFormat, LogLevel, TelemetryOptions};
pub use metrics::{global_metrics, install_global_metrics, AgentMetrics, MetricsSnapshot};
