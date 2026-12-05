//! OpenAI 兼容 chat completions 适配器（任何 `/chat/completions` 兼容网关都可用）。

mod openai;

pub use openai::{OpenAiCompatibleProvider, OpenAiConfig, DEFAULT_BASE_URL};
