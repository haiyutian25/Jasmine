//! Agent Loop 领域层。
//!
//! - [`message`]：对话消息模型
//! - [`provider`]：模型供应商端口（端口/适配器，`ja-llm` 提供适配器）
//! - [`observer`]：遥测端口（`ja-telemetry` 提供实现）
//! - [`agent`]：最小 Agent Loop，一次调用完成一轮对话
//! - [`config`]：Agent 运行参数

pub mod agent;
pub mod config;
pub mod error;
pub mod message;
pub mod observer;
pub mod provider;

pub use agent::{Agent, TurnResult};
pub use config::AgentConfig;
pub use error::AgentError;
pub use message::{now_millis, Message, Role};
pub use observer::TurnObserver;
pub use provider::{ChatCompletion, ChatProvider, ChatRequest, ProviderError, TokenUsage};
