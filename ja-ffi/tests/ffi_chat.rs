//! 端到端：用本地假服务器验证 FFI 对象 -> Agent Loop -> HTTP -> 遥测 的完整链路。
//! 不访问外网，也不依赖真实模型。

use std::io::{Read, Write};
use std::net::TcpListener;
use std::sync::Mutex;
use std::thread::{self, JoinHandle};

use jasmine_ffi::{FfiAgentConfig, FfiError, JasmineAgent};

/// 指标是进程级全局的，测试并行会互相污染计数，这里串行化。
static TEST_LOCK: Mutex<()> = Mutex::new(());

fn serialized() -> std::sync::MutexGuard<'static, ()> {
    TEST_LOCK.lock().unwrap_or_else(|poisoned| poisoned.into_inner())
}

fn test_config(base_url: String, api_key: &str) -> FfiAgentConfig {
    FfiAgentConfig {
        base_url,
        api_key: api_key.to_string(),
        model: "fake-model".to_string(),
        system_prompt: Some("be brief".to_string()),
        temperature: Some(0.0),
        max_tokens: Some(32),
        max_history_messages: None,
        timeout_secs: Some(5),
    }
}

/// 起一个只处理一次请求的假 OpenAI 服务，返回 (base_url, join handle)。
fn spawn_fake_openai(status_line: &'static str, body: &'static str) -> (String, JoinHandle<()>) {
    let listener = TcpListener::bind("127.0.0.1:0").unwrap();
    let addr = listener.local_addr().unwrap();
    let handle = thread::spawn(move || {
        let (mut stream, _) = listener.accept().unwrap();
        read_full_request(&mut stream);

        let response = format!(
            "HTTP/1.1 {status_line}\r\nContent-Type: application/json\r\nContent-Length: {}\r\nConnection: close\r\n\r\n{body}",
            body.len()
        );
        stream.write_all(response.as_bytes()).unwrap();
        stream.flush().unwrap();
    });
    (format!("http://{addr}/v1"), handle)
}

fn read_full_request(stream: &mut std::net::TcpStream) {
    let mut buffer = Vec::new();
    let mut chunk = [0u8; 1024];
    loop {
        let read = stream.read(&mut chunk).unwrap();
        if read == 0 {
            return;
        }
        buffer.extend_from_slice(&chunk[..read]);

        let Some(header_end) = find_subslice(&buffer, b"\r\n\r\n") else {
            continue;
        };
        let head = String::from_utf8_lossy(&buffer[..header_end]).to_string();
        let content_length = head
            .lines()
            .find_map(|line| {
                let (name, value) = line.split_once(':')?;
                if name.eq_ignore_ascii_case("content-length") {
                    value.trim().parse::<usize>().ok()
                } else {
                    None
                }
            })
            .unwrap_or(0);

        if buffer.len() >= header_end + 4 + content_length {
            return;
        }
    }
}

fn find_subslice(haystack: &[u8], needle: &[u8]) -> Option<usize> {
    haystack
        .windows(needle.len())
        .position(|window| window == needle)
}

const SUCCESS_BODY: &str = r#"{"model":"fake-model-001","choices":[{"message":{"role":"assistant","content":"pong"}}],"usage":{"prompt_tokens":6,"completion_tokens":1}}"#;

#[test]
fn ffi_send_completes_turn_and_updates_telemetry() {
    let _guard = serialized();
    let (base_url, server) = spawn_fake_openai("200 OK", SUCCESS_BODY);
    let agent = JasmineAgent::new(test_config(base_url, "test-key")).unwrap();
    agent.reset_metrics();

    let turn = agent.send("ping".to_string()).unwrap();
    server.join().unwrap();

    assert_eq!(turn.turn_id, 1);
    assert_eq!(turn.reply.content, "pong");
    assert_eq!(turn.reply.role, "assistant");
    assert_eq!(turn.model, "fake-model-001");
    assert_eq!(turn.prompt_tokens, Some(6));
    assert_eq!(turn.completion_tokens, Some(1));

    let history = agent.history().unwrap();
    assert_eq!(history.len(), 2);
    assert_eq!(history[0].role, "user");
    assert_eq!(history[1].role, "assistant");

    let metrics = agent.metrics();
    assert_eq!(metrics.turns_completed, 1);
    assert_eq!(metrics.turns_failed, 0);
    assert_eq!(metrics.prompt_tokens_total, 6);
    assert_eq!(metrics.completion_tokens_total, 1);

    agent.reset().unwrap();
    assert!(agent.history().unwrap().is_empty());
}

#[test]
fn ffi_http_error_maps_to_provider_error_and_rolls_back() {
    let _guard = serialized();
    let (base_url, server) = spawn_fake_openai("500 Internal Server Error", r#"{"error":"boom"}"#);
    let agent = JasmineAgent::new(test_config(base_url, "test-key")).unwrap();

    let error = agent.send("ping".to_string()).unwrap_err();
    server.join().unwrap();

    match error {
        FfiError::Provider { message } => assert!(message.contains("500"), "unexpected: {message}"),
        other => panic!("expected provider error, got {other:?}"),
    }
    assert!(agent.history().unwrap().is_empty());
}

#[test]
fn ffi_rejects_empty_api_key_as_config_error() {
    let _guard = serialized();
    let error = match JasmineAgent::new(test_config("https://example.com/v1".into(), " ")) {
        Ok(_) => panic!("expected configuration error"),
        Err(error) => error,
    };
    assert!(matches!(error, FfiError::Config { .. }));
}
