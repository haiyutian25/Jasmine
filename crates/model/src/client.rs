use jasmine_config::ModelConfig;
use jasmine_protocol::ProviderError;
use tracing::{debug, warn};

use crate::provider::{ChatCompletion, ChatProvider, ChatRequest};
use crate::request::build_body;
use crate::response::{MAX_ERROR_BODY_CHARS, parse_completion, truncate};

pub struct OpenAiCompatibleProvider {
    config: ModelConfig,
    agent: ureq::Agent,
}

impl OpenAiCompatibleProvider {
    pub fn new(config: ModelConfig) -> Result<Self, ProviderError> {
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

    pub fn config(&self) -> &ModelConfig {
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
            target: "jasmine::model",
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
                warn!(target: "jasmine::model", status, body = body.as_str(), "provider returned error status");
                return Err(ProviderError::Http { status, body });
            }
            Err(err) => {
                warn!(target: "jasmine::model", error = %err, "provider transport error");
                return Err(ProviderError::Transport(err.to_string()));
            }
        };

        parse_completion(&raw, &self.config.model)
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn rejects_invalid_config() {
        assert!(matches!(
            OpenAiCompatibleProvider::new(ModelConfig::new("https://x", "", "m")),
            Err(ProviderError::Config(_))
        ));
        assert!(matches!(
            OpenAiCompatibleProvider::new(ModelConfig::new("ftp://x", "k", "m")),
            Err(ProviderError::Config(_))
        ));
    }

    #[test]
    fn exposes_provider_name_and_config() {
        let provider =
            OpenAiCompatibleProvider::new(ModelConfig::new("https://x", "k", "m")).unwrap();
        assert_eq!(provider.name(), "openai-compatible");
        assert_eq!(provider.config().model, "m");
    }
}
