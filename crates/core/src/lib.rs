//! Agent Loop 编排层。只依赖端口与配置，不认识具体供应商、平台或遥测实现。
//!
//! - [`conversation`]：对话历史与请求组装（system prompt、历史裁剪）
//! - [`executor`]：把一次请求交给供应商端口并计时
//! - [`turn`]：一轮对话的结果
//! - [`agent`]：按 `输入 -> 组装上下文 -> 调用 -> 落历史 -> 观测` 编排
//!
//! 后续加工具调用 / 多步推理，扩展点是 [`agent::Agent::send`] 内部的循环。

pub mod agent;
pub mod conversation;
pub mod executor;
pub mod turn;

pub use agent::{Agent, AgentError};
pub use conversation::Conversation;
pub use executor::{Execution, Executor};
pub use turn::TurnResult;
