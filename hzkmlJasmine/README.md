# Jasmine · Android 多模块架构示例

严格对应 `Android_现代化应用架构设计规范_修订版V3.md`（V3.2）的可编译示例工程。模块边界、状态管理、错误模型、Effective 队列、认证刷新、账号隔离与架构校验均按规范落地。

## 技术基线（已锁定）

| 项目 | 版本 |
|---|---|
| AGP | 9.5.3 |
| Gradle | 9.9.3（Wrapper 内置 SHA-256 校验） |
| Kotlin / KSP | 2.4.21 / 2.3.13 |
| compileSdk / targetSdk / minSdk | 37（minor 2） / 37 / 26 |
| JVM target | 17 |
| Compose BOM | 2026.11.01 |
| Hilt | 2.60.1 |
| Room / WorkManager / DataStore | 2.8.5 / 2.12.0 / 1.3.0 |
| Robolectric（仅测试） | 4.18.1（JVM 上运行 Compose 断言，`@Config(sdk = [36])`） |

AGP 9.6.0 在 Google Maven 实测为 404，因此锁定可解析的最高稳定版 9.5.1，理由见 `docs/adr/0001-multi-module-baseline.md`。

## 模块

```
:app                 组合根、AppViewModel、AppNavigation、唯一 @ApplicationScope
:feature:auth        登录（会话状态由 Data 层发布，Feature 不跳转）
:feature:home        列表 / 刷新 / 收藏 / Reducer / PendingEffect
:feature:profile     资料展示与登出
:domain              纯 Kotlin：SessionState、Repository 接口、UseCase
:data                Repository 实现、Room、DataStore、outbox、Worker、错误映射
:core:common         AppResult / AppError / safeCall / asAppResult / 重订阅策略 / 限定符
:core:network        OkHttp、令牌刷新 single-flight、网络监测
:core:database       Room 构建辅助
:core:datastore      DataStore 构建辅助
:core:designsystem   主题与基础组件
:core:ui             UiText、PendingEffect 队列、HandlePendingEffects
:core:logger         脱敏日志
:core:workmanager    WorkManager / HiltWorkerFactory 装配
:core:testing        MainDispatcherRule
:docs-test           公开契约参考代码编译（ARCH-033）
```

依赖方向由 `architectureCheck` 校验，任何越界都会以 ARCH ID 失败。

## 常用命令

```bash
./gradlew :app:assembleDebug          # 构建 APK
./gradlew test testDebugUnitTest      # 全部 JVM 单元 / 集成 / UI 断言测试
./gradlew architectureCheck           # ARCH-001..033 + Detekt + 公开示例编译
./gradlew publicApiCheck              # REV-014 公开 API 兼容快照
./gradlew prCheck                     # PR 门禁
./gradlew nightlyCheck                # Nightly 主机侧门禁
./gradlew releaseCheck                # Release 门禁（含公开 API 与示例编译）
./gradlew connectedDebugAndroidTest   # 设备测试（需模拟器/真机）
```

## 示例交互

- 演示账号与密码均为 `demo`。
- 登录成功后由 `AppViewModel` 订阅 `SessionRepository.sessionState`，`AppNavigation` 独占根图切换。
- Home 从 JSONPlaceholder 拉取数据写入 Room，Room 作为 SSOT 向上推送。
- 收藏先写本地并写入 outbox，再经 WorkManager 同步；Worker 校验 `accountId + generation`。
- 深链 `jasmine://app/home` 会先暂存到 `SavedStateHandle`，登录后再消费；非法深链直接拒绝。
- `Settings →` 无需额外配置；无网络时展示可重试的非阻断错误。

## 架构校验与评审

- `build-logic/architecture/modules.yaml`：模块与允许依赖（含测试变体）。
- `build-logic/architecture/rules.yaml`：ARCH/REV 追踪。
- `build-logic/architecture/core-paths.yaml`：核心路径与门禁层级。
- `architecture/dependencies.snapshot`：主源集依赖快照。
- `architecture/public-api.snapshot`：公开签名快照（`updatePublicApiSnapshot` 更新，需 ADR）。
- `.github/pull_request_template.md`：REV-001～020 逐项留痕。
- `config/detekt/detekt.yml`：Detekt 规则。
- `.github/workflows/ci.yml`：PR / Nightly（定时+模拟器）/ Release（tag）三层门禁。

## 测试分布

| 层级 | 位置 | 任务 | 门禁 |
|---|---|---|---|
| 领域、重订阅、错误模型 | `:domain`、`:core:common` | `test` | PR |
| Reducer / ViewModel / Effect 队列 | 各 Feature、`:core:ui` | `testDebugUnitTest` | PR |
| Compose UI 断言与 Effect 生命周期 | 各 Feature、`:core:ui`（Robolectric） | `testDebugUnitTest` | PR |
| Repository / Room / MockWebServer / Worker | `:data`（Robolectric） | `testDebugUnitTest` | PR |
| 根导航、深链、会话恢复 | `:app/src/androidTest`（Hilt） | `connectedDebugAndroidTest` | Nightly / Release |

## 已知边界

- Compose UI 断言与 Data 集成测试均通过 Robolectric 在 JVM 上执行，`prCheck` 即可覆盖，不依赖设备。
- `:app` 的根导航与深链测试使用真实 `MainActivity` + Hilt 测试装配，需设备或模拟器；本机远程设备不可达时由 CI 的 Nightly / Release 模拟器执行。
- 部分远程 MIUI 设备上 Compose instrumentation 无法完成 Activity 握手，故 UI 断言统一走 JVM 路径。
- 本工程未覆盖安全、性能、无障碍、国际化与发布流程，这些需要独立规范补充。
