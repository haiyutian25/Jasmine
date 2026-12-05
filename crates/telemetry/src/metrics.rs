use std::sync::atomic::{AtomicU64, Ordering};
use std::sync::{Arc, OnceLock};

use jasmine_protocol::{ProviderError, TokenUsage, TurnObserver};

/// Agent 运行期指标。全部为原子累加，可在任意线程安全读取。
#[derive(Debug, Default)]
pub struct AgentMetrics {
    turns_started: AtomicU64,
    turns_completed: AtomicU64,
    turns_failed: AtomicU64,
    prompt_tokens_total: AtomicU64,
    completion_tokens_total: AtomicU64,
    latency_ms_total: AtomicU64,
    latency_ms_last: AtomicU64,
}

/// 指标快照，跨 FFI 边界时由桥接层映射成 record。
#[derive(Debug, Clone, Copy, Default, PartialEq, Eq)]
pub struct MetricsSnapshot {
    pub turns_started: u64,
    pub turns_completed: u64,
    pub turns_failed: u64,
    pub prompt_tokens_total: u64,
    pub completion_tokens_total: u64,
    pub latency_ms_total: u64,
    pub latency_ms_last: u64,
    pub avg_latency_ms: u64,
}

impl AgentMetrics {
    pub fn snapshot(&self) -> MetricsSnapshot {
        let completed = self.turns_completed.load(Ordering::Relaxed);
        let failed = self.turns_failed.load(Ordering::Relaxed);
        let latency_total = self.latency_ms_total.load(Ordering::Relaxed);
        let finished = completed + failed;
        MetricsSnapshot {
            turns_started: self.turns_started.load(Ordering::Relaxed),
            turns_completed: completed,
            turns_failed: failed,
            prompt_tokens_total: self.prompt_tokens_total.load(Ordering::Relaxed),
            completion_tokens_total: self.completion_tokens_total.load(Ordering::Relaxed),
            latency_ms_total: latency_total,
            latency_ms_last: self.latency_ms_last.load(Ordering::Relaxed),
            avg_latency_ms: if finished == 0 { 0 } else { latency_total / finished },
        }
    }

    /// 归零，主要给测试与「新会话」场景使用。
    pub fn reset(&self) {
        for counter in [
            &self.turns_started,
            &self.turns_completed,
            &self.turns_failed,
            &self.prompt_tokens_total,
            &self.completion_tokens_total,
            &self.latency_ms_total,
            &self.latency_ms_last,
        ] {
            counter.store(0, Ordering::Relaxed);
        }
    }
}

fn error_kind(error: &ProviderError) -> &'static str {
    match error {
        ProviderError::Config(_) => "config",
        ProviderError::Transport(_) => "transport",
        ProviderError::Http { .. } => "http",
        ProviderError::Decode(_) => "decode",
    }
}

impl TurnObserver for AgentMetrics {
    fn on_turn_started(&self, turn_id: u64, input_chars: usize) {
        self.turns_started.fetch_add(1, Ordering::Relaxed);
        tracing::debug!(target: "jasmine::telemetry", turn_id, input_chars, "turn started");
    }

    fn on_turn_completed(&self, turn_id: u64, latency_ms: u64, usage: Option<TokenUsage>) {
        self.turns_completed.fetch_add(1, Ordering::Relaxed);
        self.latency_ms_total.fetch_add(latency_ms, Ordering::Relaxed);
        self.latency_ms_last.store(latency_ms, Ordering::Relaxed);
        if let Some(usage) = usage {
            self.prompt_tokens_total.fetch_add(usage.prompt_tokens, Ordering::Relaxed);
            self.completion_tokens_total
                .fetch_add(usage.completion_tokens, Ordering::Relaxed);
        }
        tracing::debug!(
            target: "jasmine::telemetry",
            turn_id,
            latency_ms,
            prompt_tokens = usage.unwrap_or_default().prompt_tokens,
            completion_tokens = usage.unwrap_or_default().completion_tokens,
            "turn metrics recorded"
        );
    }

    fn on_turn_failed(&self, turn_id: u64, latency_ms: u64, error: &ProviderError) {
        self.turns_failed.fetch_add(1, Ordering::Relaxed);
        self.latency_ms_total.fetch_add(latency_ms, Ordering::Relaxed);
        self.latency_ms_last.store(latency_ms, Ordering::Relaxed);
        tracing::warn!(
            target: "jasmine::telemetry",
            turn_id,
            latency_ms,
            error_kind = error_kind(error),
            error = %error,
            "turn failed"
        );
    }
}

static GLOBAL: OnceLock<Arc<AgentMetrics>> = OnceLock::new();

/// 进程级指标实例；首次调用时创建。
pub fn global_metrics() -> Arc<AgentMetrics> {
    GLOBAL.get_or_init(|| Arc::new(AgentMetrics::default())).clone()
}

/// 显式安装一个指标实例（在初始化前调用才生效）。
pub fn install_global_metrics(metrics: Arc<AgentMetrics>) -> Arc<AgentMetrics> {
    GLOBAL.get_or_init(|| metrics).clone()
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn aggregates_tokens_and_latency() {
        let metrics = AgentMetrics::default();
        metrics.on_turn_started(1, 10);
        metrics.on_turn_completed(
            1,
            120,
            Some(TokenUsage {
                prompt_tokens: 7,
                completion_tokens: 5,
            }),
        );
        metrics.on_turn_started(2, 5);
        metrics.on_turn_failed(2, 30, &ProviderError::Transport("offline".into()));

        let snap = metrics.snapshot();
        assert_eq!(snap.turns_started, 2);
        assert_eq!(snap.turns_completed, 1);
        assert_eq!(snap.turns_failed, 1);
        assert_eq!(snap.prompt_tokens_total, 7);
        assert_eq!(snap.completion_tokens_total, 5);
        assert_eq!(snap.latency_ms_last, 30);
        // 成功 + 失败轮次一起计入平均延迟：(120 + 30) / 2
        assert_eq!(snap.avg_latency_ms, 75);
    }

    #[test]
    fn reset_zeroes_everything() {
        let metrics = AgentMetrics::default();
        metrics.on_turn_started(1, 1);
        metrics.on_turn_completed(1, 9, None);
        metrics.reset();
        assert_eq!(metrics.snapshot(), MetricsSnapshot::default());
    }
}
