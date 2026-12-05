# JasmineAgent Framework

极简 Agent Loop：Rust 实现核心逻辑，通过 UniFFI 暴露给 Android(Kotlin)。当前阶段只做基础聊天（一问一答，非流式），带遥测。

## 目录结构

每个模块是**独立的 Cargo 包**（各自目录、各自 `Cargo.toml`、各自的 `target/`），没有根 workspace，改一个模块可以单独 `cargo test` / `cargo build`，不会连带编译无关模块。

| 包 | 职责 | 依赖 |
| --- | --- | --- |
| `ja-core` | 消息模型、`ChatProvider` 端口、`TurnObserver` 遥测端口、Agent Loop | 无平台/网络依赖 |
| `ja-telemetry` | tracing 初始化（文本/JSON/Android logcat）、指标实现 `TurnObserver` | `ja-core` |
| `ja-llm` | OpenAI 兼容 `/chat/completions` 适配器（ureq + rustls） | `ja-core` |
| `ja-ffi` | UniFFI 桥接，产出 `libjasmine_ffi.so`，组合以上三层 | 以上三者 |

依赖方向是单向的：`ja-core` 不知道网络，也不知道具体遥测实现；适配器和遥测都只实现它定义的端口。`ja-ffi` 是唯一的组装点，业务逻辑不写在里面。

## 单独构建 / 测试

```bash
cd ja-core && cargo test
cd ja-telemetry && cargo test
cd ja-llm && cargo test
cd ja-ffi && cargo test
```

`ja-ffi` 的集成测试用本地假服务器跑完整链路（不访问外网）。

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

- `ja-ffi/dist/jniLibs/<abi>/libjasmine_ffi.so`（arm64-v8a / armeabi-v7a / x86_64）
- `bindings/kotlin/dev/jasmine/agent/jasmine.kt`（UniFFI 生成的 Kotlin 绑定）

`.so` 已通过链接参数保证 16KB 页对齐（Android 15+ 要求），可用 `llvm-readelf -l` 确认 LOAD 段 `Align = 0x4000`。

## Android 接入要点

1. 把 `dist/jniLibs/<abi>/libjasmine_ffi.so` 放进 `app/src/main/jniLibs/<abi>/`，或打包进 AAR。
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
- **指标**：`ja-telemetry::AgentMetrics` 实现 `ja_core::TurnObserver`，统计 `turns_started/completed/failed`、prompt/completion tokens、总延迟、平均延迟、最近延迟，通过 `agent.metrics()` 或 `telemetry_snapshot()` 读取。
- **Android 输出**：日志转发到 logcat，tag 即 `TelemetryOptions.serviceName`；panic 也会写入 logcat。

## 当前边界

- 只支持非流式 `chat/completions`；后续加工具调用/多步推理时，扩展点在 `ja-core/src/agent.rs` 的 `Agent::send`。
- 同一 `JasmineAgent` 实例上的并发 `send` 会串行执行（内部 `Mutex` 保护历史）。
- 失败的轮次会回滚本轮用户消息，历史保持调用前状态。
