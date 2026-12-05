# ADR-0002：测试分层与门禁补齐

- 状态：Accepted
- 日期：2026-12-01
- 负责人：architecture

## 背景

规范十五.4 要求 PR / Nightly / Release 三层门禁可实际运行，十四.6 要求测试按模块与层级分布。审计发现：Nightly 在无模拟器的 `ubuntu-latest` 上直接跑设备测试必然失败；缺少 Release 门禁；`:app` 设备测试源集为空；Data 集成测试不在 PR 阻断集中；ARCH-014/018/023 的校验实现存在浅检查。

## 决策

- **Data 集成测试迁入 JVM**：Room、MockWebServer、DataStore、Worker 测试使用 Robolectric 在 `:data/src/test` 执行，由 `prCheck` 阻断；删除 `:data/src/androidTest`。
- **App 设备测试**：使用 Hilt 测试装配（`JasmineTestRunner` + `@TestInstallIn`）运行真实 `MainActivity` 与 `AppViewModel`，覆盖深链暂存/重建/消费、非法深链拒绝、会话失效与显式恢复。
- **Hilt 绑定可替换**：把 Data 的会话绑定与列表绑定拆为 `SessionModule` / `ItemModule`，使 `:app` 测试只依赖 Domain 接口，不引用 Data 实现。
- **Nightly 使用模拟器**：`reactivecircus/android-emulator-runner` + KVM，触发条件改为定时与手动。
- **Release 门禁**：新增 `publicApiCheck`（公开签名快照）与 `releaseCheck`，在 `v*` tag 上运行并执行设备回归。
- **规则收紧**：ARCH-014 按顶层声明逐条判定；ARCH-018 检查取消重抛、跨层 `runCatching` 与宽泛 `Exception` 捕获；ARCH-023 按函数判定 I/O 是否被 `safeCall` 包裹。

## 备选方案

1. 保留设备测试并用固定覆盖率代替：违背十五.4“不得用覆盖率替代核心路径判断”。
2. 在 `:app` 测试中直接依赖 `:data` 绑定：会让测试装配依赖实现，且无法替换监管方为假实现。
3. 用字节码反序列化（binary-compatibility-validator）替代签名快照：需额外插件与发布工件，源码签名快照已能满足内部模块契约评审。

## 影响

- `:data` 的测试不再需要设备，PR 反馈更快。
- `:app/src/androidTest` 成为真实门禁，需要设备或模拟器。
- 公开签名变更必须显式更新 `architecture/public-api.snapshot` 并附 ADR。
- `modules.yaml`、`dependencies.snapshot`、`core-paths.yaml` 已同步新增的测试变体与任务映射。

## 复审条件

引入二进制兼容插件、拆分 `:domain` / `:data` 为多能力模块，或设备测试覆盖成本明显高于价值时复审。
