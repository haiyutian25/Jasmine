use jasmine_config::{AgentSettings, ModelConfig};
use jasmine_telemetry::{
    LogFormat as CoreLogFormat, LogLevel as CoreLogLevel, MetricsSnapshot,
    TelemetryOptions as CoreTelemetryOptions,
};

use crate::error::FfiError;

/// 初始化日志/遥测。进程内可重复调用，首次配置生效。
#[uniffi::export]
pub fn init_telemetry(options: TelemetryOptions) -> Result<(), FfiError> {
    jasmine_telemetry::init(&options.into()).map_err(Into::into)
}

/// 读取进程级指标快照（与具体 Agent 实例无关）。
#[uniffi::export]
pub fn telemetry_snapshot() -> FfiMetrics {
    jasmine_telemetry::global_metrics().snapshot().into()
}

#[uniffi::export]
pub fn telemetry_reset() {
    jasmine_telemetry::global_metrics().reset();
}

#[uniffi::export]
pub fn version() -> String {
    env!("CARGO_PKG_VERSION").to_string()
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, uniffi::Enum)]
pub enum LogLevel {
    Trace,
    Debug,
    Info,
    Warn,
    Error,
    Off,
}

impl From<LogLevel> for CoreLogLevel {
    fn from(level: LogLevel) -> Self {
        match level {
            LogLevel::Trace => CoreLogLevel::Trace,
            LogLevel::Debug => CoreLogLevel::Debug,
            LogLevel::Info => CoreLogLevel::Info,
            LogLevel::Warn => CoreLogLevel::Warn,
            LogLevel::Error => CoreLogLevel::Error,
            LogLevel::Off => CoreLogLevel::Off,
        }
    }
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, uniffi::Enum)]
pub enum LogFormat {
    Text,
    Json,
}

impl From<LogFormat> for CoreLogFormat {
    fn from(format: LogFormat) -> Self {
        match format {
            LogFormat::Text => CoreLogFormat::Text,
            LogFormat::Json => CoreLogFormat::Json,
        }
    }
}

#[derive(Debug, Clone, uniffi::Record)]
pub struct TelemetryOptions {
    pub service_name: String,
    pub level: LogLevel,
    pub format: LogFormat,
    /// None：Android 自动关闭颜色。
    pub ansi: Option<bool>,
}

impl From<TelemetryOptions> for CoreTelemetryOptions {
    fn from(options: TelemetryOptions) -> Self {
        Self {
            service_name: options.service_name,
            level: options.level.into(),
            format: options.format.into(),
            ansi: options.ansi,
        }
    }
}

#[derive(Debug, Clone, uniffi::Record)]
pub struct FfiAgentConfig {
    pub base_url: String,
    pub api_key: String,
    pub model: String,
    pub system_prompt: Option<String>,
    pub temperature: Option<f32>,
    pub max_tokens: Option<u32>,
    pub max_history_messages: Option<u32>,
    pub timeout_secs: Option<u32>,
}

#[derive(Debug, Clone, uniffi::Record)]
pub struct FfiMessage {
    pub role: String,
    pub content: String,
    pub timestamp_ms: u64,
}

impl From<jasmine_protocol::Message> for FfiMessage {
    fn from(message: jasmine_protocol::Message) -> Self {
        Self {
            role: message.role.as_str().to_string(),
            content: message.content,
            timestamp_ms: message.timestamp_ms,
        }
    }
}

#[derive(Debug, Clone, uniffi::Record)]
pub struct FfiTurnResult {
    pub turn_id: u64,
    pub reply: FfiMessage,
    pub model: String,
    pub latency_ms: u64,
    pub prompt_tokens: Option<u64>,
    pub completion_tokens: Option<u64>,
}

impl From<jasmine_core::TurnResult> for FfiTurnResult {
    fn from(result: jasmine_core::TurnResult) -> Self {
        let usage = result.usage;
        Self {
            turn_id: result.turn_id,
            reply: result.reply.into(),
            model: result.model,
            latency_ms: result.latency_ms,
            prompt_tokens: usage.map(|usage| usage.prompt_tokens),
            completion_tokens: usage.map(|usage| usage.completion_tokens),
        }
    }
}

#[derive(Debug, Clone, Copy, Default, PartialEq, Eq, uniffi::Record)]
pub struct FfiMetrics {
    pub turns_started: u64,
    pub turns_completed: u64,
    pub turns_failed: u64,
    pub prompt_tokens_total: u64,
    pub completion_tokens_total: u64,
    pub latency_ms_total: u64,
    pub latency_ms_last: u64,
    pub avg_latency_ms: u64,
}

impl From<MetricsSnapshot> for FfiMetrics {
    fn from(snapshot: MetricsSnapshot) -> Self {
        Self {
            turns_started: snapshot.turns_started,
            turns_completed: snapshot.turns_completed,
            turns_failed: snapshot.turns_failed,
            prompt_tokens_total: snapshot.prompt_tokens_total,
            completion_tokens_total: snapshot.completion_tokens_total,
            latency_ms_total: snapshot.latency_ms_total,
            latency_ms_last: snapshot.latency_ms_last,
            avg_latency_ms: snapshot.avg_latency_ms,
        }
    }
}

impl FfiAgentConfig {
    /// 拆成「供应商连接参数」与「Agent 运行参数」。
    pub(crate) fn into_parts(self) -> (ModelConfig, AgentSettings) {
        let model = ModelConfig::new(self.base_url, self.api_key, self.model)
            .with_timeout_secs(self.timeout_secs.unwrap_or(60) as u64);

        let settings = AgentSettings {
            system_prompt: self.system_prompt.unwrap_or_default(),
            max_history_messages: self.max_history_messages.map(|limit| limit as usize),
            temperature: self.temperature,
            max_tokens: self.max_tokens,
        };

        (model, settings)
    }
}
