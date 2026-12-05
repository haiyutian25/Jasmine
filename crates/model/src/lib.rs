//! 模型层：定义「供应商端口」并提供一个 OpenAI 兼容实现。
//!
//! - [`provider`]：端口与调用参数（核心只依赖这里，不依赖具体供应商）
//! - [`client`]：`/chat/completions` 适配器
//! - `request` / `response`：线上格式（实现细节，不对外暴露）

mod client;
mod request;
mod response;

pub mod provider;

pub use client::OpenAiCompatibleProvider;
pub use jasmine_config::model::DEFAULT_BASE_URL;
pub use provider::{ChatCompletion, ChatProvider, ChatRequest};
