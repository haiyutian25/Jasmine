use jasmine_core::AgentError;
use jasmine_protocol::ProviderError;
use jasmine_telemetry::InitError;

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

impl From<InitError> for FfiError {
    fn from(error: InitError) -> Self {
        Self::Internal {
            reason: error.to_string(),
        }
    }
}

/// 会话锁被上一次 panic 污染时的统一错误。
pub(crate) fn lock_error() -> FfiError {
    FfiError::internal("agent lock poisoned by a previous panic")
}
