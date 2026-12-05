# JasmineAgent Framework

极简 Agent Loop：Rust 实现核心逻辑，通过 UniFFI 暴露给 Android(Kotlin)。当前阶段只做基础聊天（一问一答，非流式），带遥测。

## 目录结构

Cargo workspace（根 `Cargo.toml`）统管全部 Rust crate，共享根 `target/`、`rust-toolchain.toml` 与 `.cargo/config.toml`（Android 16KB 页对齐链接参数）。

```
Cargo.toml           workspace：members / workspace.package / workspace.dependencies
rust-toolchain.toml  channel + components + 三个 Android target
.cargo/config.toml   Android 16KB 页对齐 rustflags（对所有成员生效）
crates/
├── protocol/        领域协议：Message/Role、ProviderError、TokenUsage + TurnObserver 端口
├── config/          配置：ModelConfig（连接参数）、AgentSettings（运行参数）
├── model/           模型层：ChatProvider 端口 + OpenAI 兼容 /chat/completions 适配器
├── core/            Agent Loop：Conversation、Executor、Agent 编排
├── telemetry/       tracing 初始化 + AgentMetrics（实现 TurnObserver）
└── ffi/             UniFFI 桥接，产出 libjasmine_ffi.so，唯一组装点
android/             Android 客户端（Gradle 多模块）
scripts/             构建脚本
```

| crate | 职责 | 依赖 |
| --- | --- | --- |
| `jasmine-protocol` | 消息模型、`ProviderError`、`TokenUsage`、`TurnObserver` 端口 | 无网络/平台依赖 |
| `jasmine-config` | `ModelConfig`（baseUrl/apiKey/model/timeout）、`AgentSettings` | 无依赖 |
| `jasmine-model` | `ChatProvider` 端口 + OpenAI 兼容适配器（ureq + rustls） | protocol、config |
| `jasmine-core` | 对话历史与请求组装、供应商调用与计时、Agent Loop 编排 | protocol、config、model |
| `jasmine-telemetry` | tracing 初始化（文本/JSON/Android logcat）、指标实现 `TurnObserver` | protocol |
| `jasmine-ffi` | UniFFI 类型/错误映射，组装其余 crate | 全部 |

依赖方向单向下行：`protocol` ← `config`/`model` ← `core` ← `telemetry`/`ffi`。`core` 不知道网络与具体遥测实现，适配器与遥测都只实现端口，`jasmine-ffi` 是唯一的组装点，业务逻辑不写在里面。

`tools` / `context` / `state` 三个 crate 暂未创建：当前阶段没有对应实现（无工具调用、无上下文压缩、无本地持久化），等有真实代码再按同样方式加入 workspace。

## 构建 / 测试

```bash
cargo test --workspace          # 全部 crate
cargo test -p jasmine-core      # 单个 crate
cargo build --release
```

`jasmine-ffi` 的集成测试用本地假服务器跑完整链路（不访问外网）。

## Android 构建

需要 NDK r26+、`cargo-ndk`，以及三个 rust target。脚本会自检并补齐 target。

```powershell
# 自动探测 ANDROID_HOME/ndk 下最新 NDK
.\scripts\build-android.ps1

# 指定 NDK / API level，或跳过 Kotlin 绑定生成
.\scripts\build-android.ps1 -NdkPath "D:\AndroidDev\android-sdk\ndk\28.2.13676358" -Platform 26
.\scripts\build-android.ps1 -SkipBindings
```

产物：

- `crates/ffi/dist/jniLibs/<abi>/libjasmine_ffi.so`（arm64-v8a / armeabi-v7a / x86_64）
- `bindings/kotlin/dev/jasmine/agent/jasmine.kt`（UniFFI 生成的 Kotlin 绑定）

`.so` 已通过链接参数保证 16KB 页对齐（Android 15+ 要求），可用 `llvm-readelf -l` 确认 LOAD 段 `Align = 0x4000`。

## Android 接入要点

1. 把 `crates/ffi/dist/jniLibs/<abi>/libjasmine_ffi.so` 放进 `android/data/src/main/jniLibs/<abi>/`（该目录已在 `.gitignore` 中），Kotlin 绑定放进 `android/data/src/main/generated/kotlin/`。
2. 加入 JNA（UniFFI 的 Kotlin 绑定依赖它）：`implementation("net.java.dev.jna:jna:5.14.0@aar")`。
3. `minSdk` 21+（脚本默认 API 21 编译）。
4. `send()` 是阻塞调用，放在 `Dispatchers.IO` 执行。

## Kotlin 调用示例

```kotlin
import dev.jasmine.agent.*

initTelemetry(
    TelemetryOptions(
        serviceName = "jasmine-agent",
        level = LogLevel.DEBUG,
        format = LogFormat.JSON,
        ansi = null
    )
)

val agent = JasmineAgent(
    FfiAgentConfig(
        baseUrl = "https://api.openai.com/v1",
        apiKey = BuildConfig.LLM_API_KEY,
        model = "gpt-4o-mini",
        systemPrompt = "You are a concise assistant.",
        temperature = 0.7f,
        maxTokens = 512u,
        maxHistoryMessages = 20u,
        timeoutSecs = 60u
    )
)

try {
    val turn = agent.send("你好")
    println(turn.reply.content)      // 回复
    println(turn.latencyMs)          // 本轮耗时
    val metrics = agent.metrics()    // turnsStarted / tokens / avgLatencyMs ...
} catch (e: FfiException) {
    // FfiException.Config / Provider / Internal
}
```

## 遥测

- **日志**：`tracing` 的 span/event。`agent.turn` span 带 `turn_id`、`provider`、`input_chars`；完成/失败各打一条带 `latency_ms`、token 数的日志。
- **指标**：`jasmine-telemetry::AgentMetrics` 实现 `jasmine-protocol::TurnObserver`，统计 `turns_started/completed/failed`、prompt/completion tokens、总延迟、平均延迟、最近延迟，通过 `agent.metrics()` 或 `telemetry_snapshot()` 读取。
- **Android 输出**：日志转发到 logcat，tag 即 `TelemetryOptions.serviceName`；panic 也会写入 logcat。

## 当前边界

- 只支持非流式 `chat/completions`；后续加工具调用/多步推理时，扩展点在 `crates/core/src/agent.rs` 的 `Agent::send`。
- 同一 `JasmineAgent` 实例上的并发 `send` 会串行执行（内部 `Mutex` 保护历史）。
- 失败的轮次会回滚本轮用户消息，历史保持调用前状态。
