//! 配置层：纯数据结构，不依赖网络与平台。
//!
//! - [`model`]：供应商连接参数（base_url / api_key / model / timeout）
//! - [`settings`]：Agent 运行参数（system prompt、历史裁剪、采样参数）
//!
//! 两者分开，便于同一 Agent 配置切换多个供应商。

pub mod model;
pub mod settings;

pub use model::ModelConfig;
pub use settings::AgentSettings;
