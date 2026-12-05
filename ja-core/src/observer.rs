use crate::provider::{ProviderError, TokenUsage};

/// 遥测端口：`ja-core` 只认识这个端口，具体实现（指标、上报、埋点）在 `ja-telemetry`。
///
/// 实现必须是线程安全的；Agent 会在调用路径上同步触发这些回调，
/// 所以实现方不得做阻塞 IO。
pub trait TurnObserver: Send + Sync {
    fn on_turn_started(&self, turn_id: u64, input_chars: usize);

    fn on_turn_completed(&self, turn_id: u64, latency_ms: u64, usage: Option<TokenUsage>);

    fn on_turn_failed(&self, turn_id: u64, latency_ms: u64, error: &ProviderError);
}
