/// Agent Loop 运行参数。供应商连接参数见 [`crate::ModelConfig`]。
#[derive(Debug, Clone)]
pub struct AgentSettings {
    /// 非空时作为首条 system 消息注入，不进入 `history()`。
    pub system_prompt: String,
    /// 组装请求时最多携带的历史消息条数（不含 system）。None 表示全量。
    pub max_history_messages: Option<usize>,
    pub temperature: Option<f32>,
    pub max_tokens: Option<u32>,
}

impl Default for AgentSettings {
    fn default() -> Self {
        Self {
            system_prompt: String::new(),
            max_history_messages: None,
            temperature: None,
            max_tokens: None,
        }
    }
}

impl AgentSettings {
    pub fn with_system_prompt(mut self, prompt: impl Into<String>) -> Self {
        self.system_prompt = prompt.into();
        self
    }
}
