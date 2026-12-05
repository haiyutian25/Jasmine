use jasmine_protocol::Message;
use serde::Serialize;

use crate::provider::ChatRequest;

#[derive(Serialize)]
pub(crate) struct ApiRequest<'a> {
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

/// 把内部请求映射为 OpenAI 线上格式（当前只支持非流式）。
pub(crate) fn build_body<'a>(model: &'a str, request: &'a ChatRequest) -> ApiRequest<'a> {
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

#[cfg(test)]
mod tests {
    use super::*;
    use jasmine_protocol::Role;

    fn request() -> ChatRequest {
        ChatRequest {
            messages: vec![Message::system("be brief"), Message::user("ping")],
            temperature: Some(0.2),
            max_tokens: Some(64),
        }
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
}
