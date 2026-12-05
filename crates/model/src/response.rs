use jasmine_protocol::{ProviderError, TokenUsage};
use serde::Deserialize;

use crate::provider::ChatCompletion;

/// 错误体最多保留的字符数：够定位问题，又不至于把日志/UI 撑爆。
pub(crate) const MAX_ERROR_BODY_CHARS: usize = 2048;
/// 解码失败时回显的响应体长度。
const MAX_DECODE_BODY_CHARS: usize = 512;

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

/// 解析 `choices[0].message.content`；缺失即视为协议错误，不带回退内容。
pub(crate) fn parse_completion(
    raw: &str,
    fallback_model: &str,
) -> Result<ChatCompletion, ProviderError> {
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

pub(crate) fn truncate(value: &str, max_chars: usize) -> String {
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
