use std::time::Duration;

use ja_core::{
    ChatCompletion, ChatProvider, ChatRequest, Message, ProviderError, TokenUsage,
};
use serde::{Deserialize, Serialize};
use tracing::{debug, warn};

pub const DEFAULT_BASE_URL: &str = "https://api.openai.com/v1";

const MAX_ERROR_BODY_CHARS: usize = 2048;
const MAX_DECODE_BODY_CHARS: usize = 512;

/// 供应商连接参数。与 Agent 侧的 `AgentConfig` 分开，便于多供应商切换。
#[derive(Debug, Clone)]
pub struct OpenAiConfig {
    pub base_url: String,
    pub api_key: String,
    pub model: String,
    pub timeout: Duration,
}

impl OpenAiConfig {
    pub fn new(
        base_url: impl Into<String>,
        api_key: impl Into<String>,
        model: impl Into<String>,
    ) -> Self {
        Self {
            base_url: base_url.into(),
            api_key: api_key.into(),
            model: model.into(),
            timeout: Duration::from_secs(60),
        }
    }

    pub fn with_timeout_secs(mut self, secs: u64) -> Self {
        self.timeout = Duration::from_secs(secs.max(1));
        self
    }

    pub fn endpoint(&self) -> String {
        format!("{}/chat/completions", self.base_url.trim_end_matches('/'))
    }
}

pub struct OpenAiCompatibleProvider {
    config: OpenAiConfig,
    agent: ureq::Agent,
}

impl OpenAiCompatibleProvider {
    pub fn new(config: OpenAiConfig) -> Result<Self, ProviderError> {
        if config.api_key.trim().is_empty() {
            return Err(ProviderError::Config("api_key must not be empty".into()));
        }
        if config.model.trim().is_empty() {
            return Err(ProviderError::Config("model must not be empty".into()));
        }
        if !config.base_url.starts_with("http://") && !config.base_url.starts_with("https://") {
            return Err(ProviderError::Config(format!(
                "base_url must start with http(s)://, got {}",
                config.base_url
            )));
        }

        let agent = ureq::AgentBuilder::new().timeout(config.timeout).build();
        Ok(Self { config, agent })
    }

    pub fn config(&self) -> &OpenAiConfig {
        &self.config
    }
}

impl ChatProvider for OpenAiCompatibleProvider {
    fn name(&self) -> &str {
        "openai-compatible"
    }

    fn complete(&self, request: ChatRequest) -> Result<ChatCompletion, ProviderError> {
        let endpoint = self.config.endpoint();
        let body = build_body(&self.config.model, &request);
        debug!(
            target: "jasmine::llm",
            endpoint = endpoint.as_str(),
            model = self.config.model.as_str(),
            messages = request.messages.len(),
            "sending chat completion request"
        );

        let response = self
            .agent
            .post(&endpoint)
            .set("content-type", "application/json")
            .set("accept", "application/json")
            .set("authorization", &format!("Bearer {}", self.config.api_key))
            .send_json(&body);

        let raw = match response {
            Ok(response) => response
                .into_string()
                .map_err(|err| ProviderError::Transport(err.to_string()))?,
            Err(ureq::Error::Status(status, response)) => {
                let body = response.into_string().unwrap_or_default();
                let body = truncate(&body, MAX_ERROR_BODY_CHARS);
                warn!(target: "jasmine::llm", status, body = body.as_str(), "provider returned error status");
                return Err(ProviderError::Http { status, body });
            }
            Err(err) => {
                warn!(target: "jasmine::llm", error = %err, "provider transport error");
                return Err(ProviderError::Transport(err.to_string()));
            }
        };

        parse_completion(&raw, &self.config.model)
    }
}

#[derive(Serialize)]
struct ApiRequest<'a> {
    model: &'a str,
    messages: Vec<ApiMessageRef<'a>>,
    #[serde(skip_serializing_if = "Option::is_none")]
    temperature: Option<f32>,
    #[serde(skip_serializing_if = "Option::is_none")]
    max_tokens: Option<u32>,
    stream: bool,
}

#[derive(Serialize)]
struct ApiMessageRef<'a> {
    role: &'a str,
    content: &'a str,
}

fn build_body<'a>(model: &'a str, request: &'a ChatRequest) -> ApiRequest<'a> {
    ApiRequest {
        model,
        messages: request
            .messages
            .iter()
            .map(|message: &Message| ApiMessageRef {
                role: message.role.as_str(),
                content: &message.content,
            })
            .collect(),
        temperature: request.temperature,
        max_tokens: request.max_tokens,
        stream: false,
    }
}

#[derive(Debug, Deserialize)]
struct ApiResponse {
    #[serde(default)]
    model: Option<String>,
    #[serde(default)]
    choices: Vec<ApiChoice>,
    #[serde(default)]
    usage: Option<ApiUsage>,
}

#[derive(Debug, Deserialize)]
struct ApiChoice {
    message: ApiMessage,
}

#[derive(Debug, Deserialize)]
struct ApiMessage {
    #[serde(default)]
    content: Option<String>,
}

#[derive(Debug, Deserialize)]
struct ApiUsage {
    #[serde(default)]
    prompt_tokens: u64,
    #[serde(default)]
    completion_tokens: u64,
}

fn parse_completion(raw: &str, fallback_model: &str) -> Result<ChatCompletion, ProviderError> {
    let parsed: ApiResponse = serde_json::from_str(raw).map_err(|err| {
        ProviderError::Decode(format!(
            "{err}; body={}",
            truncate(raw, MAX_DECODE_BODY_CHARS)
        ))
    })?;

    let content = parsed
        .choices
        .first()
        .and_then(|choice| choice.message.content.clone())
        .ok_or_else(|| {
            ProviderError::Decode(format!(
                "response has no message content; body={}",
                truncate(raw, MAX_DECODE_BODY_CHARS)
            ))
        })?;

    let usage = parsed.usage.map(|usage| TokenUsage {
        prompt_tokens: usage.prompt_tokens,
        completion_tokens: usage.completion_tokens,
    });

    Ok(ChatCompletion {
        content,
        model: parsed.model.unwrap_or_else(|| fallback_model.to_string()),
        usage,
    })
}

fn truncate(value: &str, max_chars: usize) -> String {
    if value.chars().count() <= max_chars {
        return value.to_string();
    }
    let mut truncated: String = value.chars().take(max_chars).collect();
    truncated.push_str("…(truncated)");
    truncated
}

#[cfg(test)]
mod tests {
    use super::*;
    use ja_core::Role;

    fn request() -> ChatRequest {
        ChatRequest {
            messages: vec![Message::system("be brief"), Message::user("ping")],
            temperature: Some(0.2),
            max_tokens: Some(64),
        }
    }

    #[test]
    fn endpoint_trims_trailing_slash() {
        let config = OpenAiConfig::new("https://example.com/v1/", "k", "m");
        assert_eq!(config.endpoint(), "https://example.com/v1/chat/completions");
    }

    #[test]
    fn rejects_invalid_config() {
        assert!(matches!(
            OpenAiCompatibleProvider::new(OpenAiConfig::new("https://x", "", "m")),
            Err(ProviderError::Config(_))
        ));
        assert!(matches!(
            OpenAiCompatibleProvider::new(OpenAiConfig::new("ftp://x", "k", "m")),
            Err(ProviderError::Config(_))
        ));
    }

    #[test]
    fn body_matches_openai_wire_format() {
        let request = request();
        let body = build_body("gpt-4o-mini", &request);
        let json = serde_json::to_value(&body).unwrap();
        assert_eq!(json["model"], "gpt-4o-mini");
        assert_eq!(json["stream"], false);
        assert_eq!(json["messages"][0]["role"], "system");
        assert_eq!(json["messages"][1]["role"], Role::User.as_str());
        let temperature = json["temperature"].as_f64().unwrap();
        assert!((temperature - 0.2).abs() < 1e-5);
        assert_eq!(json["max_tokens"], 64);
    }

    #[test]
    fn optional_fields_are_omitted() {
        let request = ChatRequest {
            messages: vec![Message::user("hi")],
            temperature: None,
            max_tokens: None,
        };
        let json = serde_json::to_value(build_body("m", &request)).unwrap();
        assert!(json.get("temperature").is_none());
        assert!(json.get("max_tokens").is_none());
    }

    #[test]
    fn parses_content_model_and_usage() {
        let raw = r#"{
            "model": "gpt-4o-mini-2024-07-18",
            "choices": [{"message": {"role": "assistant", "content": "pong"}}],
            "usage": {"prompt_tokens": 8, "completion_tokens": 2}
        }"#;
        let completion = parse_completion(raw, "fallback").unwrap();
        assert_eq!(completion.content, "pong");
        assert_eq!(completion.model, "gpt-4o-mini-2024-07-18");
        assert_eq!(completion.usage.unwrap().total(), 10);
    }

    #[test]
    fn falls_back_to_configured_model_without_usage() {
        let raw = r#"{"choices": [{"message": {"content": "ok"}}]}"#;
        let completion = parse_completion(raw, "local-model").unwrap();
        assert_eq!(completion.model, "local-model");
        assert!(completion.usage.is_none());
    }

    #[test]
    fn rejects_malformed_response() {
        assert!(matches!(
            parse_completion("not json", "m"),
            Err(ProviderError::Decode(_))
        ));
        assert!(matches!(
            parse_completion(r#"{"choices": []}"#, "m"),
            Err(ProviderError::Decode(_))
        ));
    }

    #[test]
    fn truncate_keeps_short_values() {
        assert_eq!(truncate("abc", 10), "abc");
        assert!(truncate(&"x".repeat(20), 5).ends_with("…(truncated)"));
    }
}
