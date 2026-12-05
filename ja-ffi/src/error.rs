use ja_core::{AgentError, ProviderError};

/// 跨 FFI 错误。Kotlin 侧会生成 sealed class + 子类型。
///
/// 字段名用 `reason` 而不是 `message`：UniFFI 生成 `override val message`，
/// 与名为 `message` 的字段在 Kotlin 2.x 下会冲突。
#[derive(Debug, thiserror::Error, uniffi::Error)]
pub enum FfiError {
    #[error("invalid configuration: {reason}")]
    Config { reason: String },
    #[error("provider failure: {reason}")]
    Provider { reason: String },
    #[error("internal failure: {reason}")]
    Internal { reason: String },
}

impl FfiError {
    pub(crate) fn internal(reason: impl Into<String>) -> Self {
        Self::Internal {
            reason: reason.into(),
        }
    }
}

impl From<ProviderError> for FfiError {
    fn from(error: ProviderError) -> Self {
        match error {
            ProviderError::Config(_) => Self::Config {
                reason: error.to_string(),
            },
            other => Self::Provider {
                reason: other.to_string(),
            },
        }
    }
}

impl From<AgentError> for FfiError {
    fn from(error: AgentError) -> Self {
        match error {
            AgentError::Provider(provider_error) => provider_error.into(),
        }
    }
}

impl From<ja_telemetry::InitError> for FfiError {
    fn from(error: ja_telemetry::InitError) -> Self {
        Self::Internal {
            reason: error.to_string(),
        }
    }
}
