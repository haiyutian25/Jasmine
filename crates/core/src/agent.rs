use std::sync::Arc;

use jasmine_config::AgentSettings;
use jasmine_model::{ChatCompletion, ChatProvider, ChatRequest};
use jasmine_protocol::{Message, ProviderError, TurnObserver};
use thiserror::Error;
use tracing::{info, info_span, warn};

use crate::conversation::Conversation;
use crate::executor::Executor;
use crate::turn::TurnResult;

/// Agent Loop 对外错误。
#[derive(Debug, Clone, Error)]
pub enum AgentError {
    #[error(transparent)]
    Provider(#[from] ProviderError),
}

/// 最小 Agent Loop。
///
/// 当前阶段只有「一轮 = 一次模型调用」，但结构上已经按
/// `输入 -> 上下文组装 -> 供应商调用 -> 落历史 -> 观测` 分步。
pub struct Agent {
    executor: Executor,
    settings: AgentSettings,
    conversation: Conversation,
    observer: Option<Arc<dyn TurnObserver>>,
    next_turn_id: u64,
}

impl Agent {
    pub fn new(provider: Arc<dyn ChatProvider>, settings: AgentSettings) -> Self {
        Self {
            executor: Executor::new(provider),
            settings,
            conversation: Conversation::new(),
            observer: None,
            next_turn_id: 1,
        }
    }

    /// 注入遥测实现；不注入时仅输出 tracing 事件。
    pub fn with_observer(mut self, observer: Arc<dyn TurnObserver>) -> Self {
        self.observer = Some(observer);
        self
    }

    pub fn settings(&self) -> &AgentSettings {
        &self.settings
    }

    /// 不含 system prompt 的对话历史。
    pub fn history(&self) -> &[Message] {
        self.conversation.history()
    }

    pub fn reset(&mut self) {
        self.conversation.clear();
        info!(target: "jasmine::agent", "conversation history reset");
    }

    /// 执行一轮对话。失败时回滚本轮写入的用户消息，历史保持调用前状态。
    pub fn send(&mut self, user_input: &str) -> Result<TurnResult, AgentError> {
        let turn_id = self.next_turn_id;
        self.next_turn_id += 1;
        let input_chars = user_input.chars().count();

        let span = info_span!(
            target: "jasmine::agent",
            "agent.turn",
            turn_id,
            provider = self.executor.provider_name(),
            input_chars,
        );
        let _entered = span.enter();

        if let Some(observer) = &self.observer {
            observer.on_turn_started(turn_id, input_chars);
        }

        self.conversation.push(Message::user(user_input));
        let request = ChatRequest {
            messages: self.conversation.request_messages(&self.settings),
            temperature: self.settings.temperature,
            max_tokens: self.settings.max_tokens,
        };

        let execution = self.executor.execute(request);
        let latency_ms = execution.latency_ms;

        let completion = match execution.completion {
            Ok(completion) => completion,
            Err(error) => {
                self.conversation.pop();
                warn!(
                    target: "jasmine::agent",
                    turn_id,
                    latency_ms,
                    error = %error,
                    "turn failed"
                );
                if let Some(observer) = &self.observer {
                    observer.on_turn_failed(turn_id, latency_ms, &error);
                }
                return Err(error.into());
            }
        };

        let ChatCompletion { content, model, usage } = completion;
        let reply = Message::assistant(content);

        info!(
            target: "jasmine::agent",
            turn_id,
            latency_ms,
            model = model.as_str(),
            prompt_tokens = usage.map(|u| u.prompt_tokens),
            completion_tokens = usage.map(|u| u.completion_tokens),
            "turn completed"
        );

        self.conversation.push(reply.clone());
        if let Some(observer) = &self.observer {
            observer.on_turn_completed(turn_id, latency_ms, usage);
        }

        Ok(TurnResult {
            turn_id,
            reply,
            model,
            latency_ms,
            usage,
        })
    }
}

#[cfg(test)]
mod tests {
    use super::*;
    use jasmine_protocol::{Role, TokenUsage};
    use std::sync::Mutex;

    #[derive(Default)]
    struct MockProvider {
        fail_with: Mutex<Option<ProviderError>>,
        seen: Mutex<Vec<Vec<Message>>>,
    }

    impl ChatProvider for MockProvider {
        fn name(&self) -> &str {
            "mock"
        }

        fn complete(&self, request: ChatRequest) -> Result<ChatCompletion, ProviderError> {
            self.seen.lock().unwrap().push(request.messages);
            if let Some(error) = self.fail_with.lock().unwrap().clone() {
                return Err(error);
            }
            Ok(ChatCompletion {
                content: "pong".into(),
                model: "mock-1".into(),
                usage: Some(TokenUsage {
                    prompt_tokens: 3,
                    completion_tokens: 1,
                }),
            })
        }
    }

    #[derive(Default)]
    struct RecordingObserver {
        started: Mutex<u32>,
        completed: Mutex<u32>,
        failed: Mutex<u32>,
    }

    impl TurnObserver for RecordingObserver {
        fn on_turn_started(&self, _turn_id: u64, _input_chars: usize) {
            *self.started.lock().unwrap() += 1;
        }

        fn on_turn_completed(&self, _turn_id: u64, _latency_ms: u64, _usage: Option<TokenUsage>) {
            *self.completed.lock().unwrap() += 1;
        }

        fn on_turn_failed(&self, _turn_id: u64, _latency_ms: u64, _error: &ProviderError) {
            *self.failed.lock().unwrap() += 1;
        }
    }

    fn agent(settings: AgentSettings, provider: Arc<MockProvider>) -> Agent {
        Agent::new(provider, settings)
    }

    #[test]
    fn system_prompt_prefixed_once_and_not_in_history() {
        let provider = Arc::new(MockProvider::default());
        let mut agent = agent(
            AgentSettings::default().with_system_prompt("be brief"),
            provider.clone(),
        );
        agent.send("hi").unwrap();
        agent.send("again").unwrap();

        let seen = provider.seen.lock().unwrap();
        assert_eq!(seen[1].len(), 4); // system + user + assistant + user
        assert_eq!(seen[1][0].role, Role::System);
        assert_eq!(agent.history().len(), 4);
        assert!(agent.history().iter().all(|m| m.role != Role::System));
    }

    #[test]
    fn history_is_trimmed_to_limit() {
        let provider = Arc::new(MockProvider::default());
        let mut settings = AgentSettings::default();
        settings.max_history_messages = Some(2);
        let mut agent = agent(settings, provider.clone());
        agent.send("one").unwrap();
        agent.send("two").unwrap();
        agent.send("three").unwrap();

        let seen = provider.seen.lock().unwrap();
        let last = seen.last().unwrap();
        // 历史在 push 当前用户消息后裁剪到最近 2 条：[assistant("two"), user("three")]
        assert_eq!(last.len(), 2);
        assert_eq!(last[0].role, Role::Assistant);
        assert_eq!(last[1].content, "three");
    }

    #[test]
    fn failed_turn_rolls_back_history_and_notifies_observer() {
        let provider = Arc::new(MockProvider::default());
        *provider.fail_with.lock().unwrap() = Some(ProviderError::Transport("boom".into()));
        let observer = Arc::new(RecordingObserver::default());
        let mut agent =
            agent(AgentSettings::default(), provider).with_observer(observer.clone());

        let error = agent.send("hi").unwrap_err();
        assert!(matches!(error, AgentError::Provider(ProviderError::Transport(_))));
        assert!(agent.history().is_empty());
        assert_eq!(*observer.started.lock().unwrap(), 1);
        assert_eq!(*observer.failed.lock().unwrap(), 1);
        assert_eq!(*observer.completed.lock().unwrap(), 0);
    }

    #[test]
    fn successful_turn_returns_usage_and_advances_turn_id() {
        let observer = Arc::new(RecordingObserver::default());
        let mut agent = agent(
            AgentSettings::default(),
            Arc::new(MockProvider::default()),
        )
        .with_observer(observer.clone());

        let first = agent.send("hi").unwrap();
        let second = agent.send("hi").unwrap();
        assert_eq!(first.turn_id, 1);
        assert_eq!(second.turn_id, 2);
        assert_eq!(first.reply.content, "pong");
        assert_eq!(first.usage.unwrap().total(), 4);
        assert_eq!(*observer.completed.lock().unwrap(), 2);
    }
}
