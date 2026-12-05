use jasmine_protocol::{Message, TokenUsage};

/// 一轮对话的结果。
#[derive(Debug, Clone)]
pub struct TurnResult {
    pub turn_id: u64,
    pub reply: Message,
    pub model: String,
    pub latency_ms: u64,
    pub usage: Option<TokenUsage>,
}
