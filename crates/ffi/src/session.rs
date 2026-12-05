use std::sync::{Arc, Mutex};

use jasmine_core::Agent;
use jasmine_telemetry::AgentMetrics;

use crate::api::{FfiAgentConfig, FfiMessage, FfiMetrics, FfiTurnResult};
use crate::error::{FfiError, lock_error};

/// 对 Kotlin 暴露的唯一会话入口对象。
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
        let (model_config, settings) = config.into_parts();
        let provider = jasmine_model::OpenAiCompatibleProvider::new(model_config)?;
        let metrics = jasmine_telemetry::global_metrics();
        let agent = Agent::new(Arc::new(provider), settings).with_observer(metrics.clone());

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
