use serde::Deserialize;
use thiserror::Error;

use crate::message::Message;

/// 一次模型调用的入参。Agent 负责组装历史，供应商适配器只负责传输。
#[derive(Debug, Clone)]
pub struct ChatRequest {
    pub messages: Vec<Message>,
    pub temperature: Option<f32>,
    pub max_tokens: Option<u32>,
}

/// Token 用量（供应商不返回时为空）。
#[derive(Debug, Clone, Copy, PartialEq, Eq, Default)]
pub struct TokenUsage {
    pub prompt_tokens: u64,
    pub completion_tokens: u64,
}

impl TokenUsage {
    pub fn total(&self) -> u64 {
        self.prompt_tokens + self.completion_tokens
    }
}

/// 供应商返回的补全结果。
#[derive(Debug, Clone)]
pub struct ChatCompletion {
    pub content: String,
    pub model: String,
    pub usage: Option<TokenUsage>,
}

/// 端口：任何可完成一次 chat completion 的实现。
pub trait ChatProvider: Send + Sync {
    /// 用于日志/遥测的稳定标识，例如 `openai-compatible`。
    fn name(&self) -> &str;

    fn complete(&self, request: ChatRequest) -> Result<ChatCompletion, ProviderError>;
}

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
