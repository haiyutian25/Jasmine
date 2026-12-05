use serde::Deserialize;
use thiserror::Error;

/// 供应商错误。所有变体都是可序列化文本，便于跨 FFI 边界传递与上报。
#[derive(Debug, Clone, Error, Deserialize)]
pub enum ProviderError {
    #[error("invalid provider configuration: {0}")]
    Config(String),
    #[error("transport failure: {0}")]
    Transport(String),
    #[error("provider returned HTTP {status}: {body}")]
    Http { status: u16, body: String },
    #[error("failed to decode provider response: {0}")]
    Decode(String),
}
