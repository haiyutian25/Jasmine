use jasmine_protocol::{Message, ProviderError, TokenUsage};

/// 一次模型调用的入参。Agent 负责组装历史，供应商适配器只负责传输。
#[derive(Debug, Clone)]
pub struct ChatRequest {
    pub messages: Vec<Message>,
    pub temperature: Option<f32>,
    pub max_tokens: Option<u32>,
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
