use std::sync::{Arc, Mutex};

use ja_core::Agent;
use ja_telemetry::AgentMetrics;

use crate::error::FfiError;
use crate::types::{
    lock_error, FfiAgentConfig, FfiMessage, FfiMetrics, FfiTurnResult, TelemetryOptions,
};

/// 初始化日志/遥测。进程内可重复调用，首次配置生效。
#[uniffi::export]
pub fn init_telemetry(options: TelemetryOptions) -> Result<(), FfiError> {
    ja_telemetry::init(&options.into()).map_err(Into::into)
}

/// 读取进程级指标快照（与具体 Agent 实例无关）。
#[uniffi::export]
pub fn telemetry_snapshot() -> FfiMetrics {
    ja_telemetry::global_metrics().snapshot().into()
}

#[uniffi::export]
pub fn telemetry_reset() {
    ja_telemetry::global_metrics().reset();
}

#[uniffi::export]
pub fn version() -> String {
    env!("CARGO_PKG_VERSION").to_string()
}

/// 对 Kotlin 暴露的唯一入口对象。
///
/// 内部用 `Mutex` 串行化会话：同一 Agent 上的并发调用会排队，
/// 避免历史被交错写入。
#[derive(uniffi::Object)]
pub struct JasmineAgent {
    inner: Mutex<Agent>,
    metrics: Arc<AgentMetrics>,
}

#[uniffi::export]
impl JasmineAgent {
    #[uniffi::constructor]
    pub fn new(config: FfiAgentConfig) -> Result<Arc<Self>, FfiError> {
        let (llm_config, agent_config) = config.into_parts();
        let provider = ja_llm::OpenAiCompatibleProvider::new(llm_config)?;
        let metrics = ja_telemetry::global_metrics();
        let agent = Agent::new(Arc::new(provider), agent_config).with_observer(metrics.clone());

        Ok(Arc::new(Self {
            inner: Mutex::new(agent),
            metrics,
        }))
    }

    /// 发送一条用户消息并等待回复（阻塞调用，建议在 IO 线程调用）。
    pub fn send(&self, message: String) -> Result<FfiTurnResult, FfiError> {
        let mut agent = self.inner.lock().map_err(|_| lock_error())?;
        Ok(agent.send(&message)?.into())
    }

    /// 当前对话历史（不含 system prompt）。
    pub fn history(&self) -> Result<Vec<FfiMessage>, FfiError> {
        let agent = self.inner.lock().map_err(|_| lock_error())?;
        Ok(agent.history().iter().cloned().map(Into::into).collect())
    }

    pub fn reset(&self) -> Result<(), FfiError> {
        let mut agent = self.inner.lock().map_err(|_| lock_error())?;
        agent.reset();
        Ok(())
    }

    /// 本 Agent 使用的指标实例快照。
    pub fn metrics(&self) -> FfiMetrics {
        self.metrics.snapshot().into()
    }

    pub fn reset_metrics(&self) {
        self.metrics.reset();
    }
}
