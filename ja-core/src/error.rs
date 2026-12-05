use thiserror::Error;

use crate::provider::ProviderError;

/// Agent Loop 对外错误。
#[derive(Debug, Clone, Error)]
pub enum AgentError {
    #[error(transparent)]
    Provider(#[from] ProviderError),
}
