use jasmine_config::AgentSettings;
use jasmine_protocol::Message;

/// 对话历史。system prompt 不进入这里，由 [`Conversation::request_messages`] 现拼。
#[derive(Debug, Default)]
pub struct Conversation {
    history: Vec<Message>,
}

impl Conversation {
    pub fn new() -> Self {
        Self::default()
    }

    pub fn history(&self) -> &[Message] {
        &self.history
    }

    pub fn len(&self) -> usize {
        self.history.len()
    }

    pub fn is_empty(&self) -> bool {
        self.history.is_empty()
    }

    pub fn push(&mut self, message: Message) {
        self.history.push(message);
    }

    /// 回滚最近一条，用于失败轮次撤销用户消息。
    pub fn pop(&mut self) -> Option<Message> {
        self.history.pop()
    }

    pub fn clear(&mut self) {
        self.history.clear();
    }

    /// 组装一次请求的消息列表：system prompt 在前，历史按 `max_history_messages` 截取尾部。
    pub fn request_messages(&self, settings: &AgentSettings) -> Vec<Message> {
        let mut messages = Vec::with_capacity(self.history.len() + 1);
        if !settings.system_prompt.trim().is_empty() {
            messages.push(Message::system(settings.system_prompt.clone()));
        }

        let history = match settings.max_history_messages {
            Some(limit) if self.history.len() > limit => &self.history[self.history.len() - limit..],
            _ => &self.history[..],
        };
        messages.extend_from_slice(history);
        messages
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn system_prompt_is_prefixed_and_not_stored() {
        let mut conversation = Conversation::new();
        conversation.push(Message::user("hi"));
        let settings = AgentSettings::default().with_system_prompt("be brief");

        let messages = conversation.request_messages(&settings);
        assert_eq!(messages.len(), 2);
        assert_eq!(messages[0].role, jasmine_protocol::Role::System);
        assert_eq!(conversation.len(), 1);
    }

    #[test]
    fn history_is_trimmed_to_tail() {
        let mut conversation = Conversation::new();
        for text in ["one", "two", "three"] {
            conversation.push(Message::user(text));
        }
        let mut settings = AgentSettings::default();
        settings.max_history_messages = Some(2);

        let messages = conversation.request_messages(&settings);
        assert_eq!(messages.len(), 2);
        assert_eq!(messages[0].content, "two");
        assert_eq!(messages[1].content, "three");
    }

    #[test]
    fn pop_rolls_back_last_message() {
        let mut conversation = Conversation::new();
        conversation.push(Message::user("hi"));
        assert!(conversation.pop().is_some());
        assert!(conversation.is_empty());
    }
}
