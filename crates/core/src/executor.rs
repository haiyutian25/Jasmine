use std::sync::Arc;
use std::time::Instant;

use jasmine_model::{ChatCompletion, ChatProvider, ChatRequest};
use jasmine_protocol::ProviderError;

/// 一次供应商调用的结果与耗时。失败时也带耗时，便于遥测区分「快失败」与「超时」。
pub struct Execution {
    pub completion: Result<ChatCompletion, ProviderError>,
    pub latency_ms: u64,
}

/// 把请求交给供应商端口，并测量耗时。Agent 只关心结果，不关心传输细节。
pub struct Executor {
    provider: Arc<dyn ChatProvider>,
}

impl Executor {
    pub fn new(provider: Arc<dyn ChatProvider>) -> Self {
        Self { provider }
    }

    pub fn provider_name(&self) -> &str {
        self.provider.name()
    }

    pub fn execute(&self, request: ChatRequest) -> Execution {
        let started = Instant::now();
        let completion = self.provider.complete(request);
        Execution {
            completion,
            latency_ms: started.elapsed().as_millis() as u64,
        }
    }
}
