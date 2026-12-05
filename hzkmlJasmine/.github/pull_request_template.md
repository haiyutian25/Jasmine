## 变更说明

<!-- 描述本次变更的功能与影响范围。 -->

## 核心路径（必填）

<!-- 链接 build-logic/architecture/core-paths.yaml 中的具体 ID；清单外的核心行为改动视为未覆盖。 -->
- [ ] 关联核心路径 ID：

## ARCH 自动校验

- [ ] `./gradlew architectureCheck` 通过（ARCH-001～ARCH-033）
- [ ] `./gradlew prCheck` 通过（编译、单元测试、Lint、Detekt、依赖快照）
- [ ] 新增或修改的模块已同步 `modules.yaml` 与 `architecture/dependencies.snapshot`
- [ ] 公开契约变更（Route / graph / slot / DeepLinks / Domain API）附 ADR

## REV 评审清单（逐项核对，不可跳过）

- [ ] REV-001 Repository 缓存、同步、账号清理策略已声明
- [ ] REV-002 UiEffect 生命周期门控、幂等性、队列上限与恢复状态正确
- [ ] REV-003 持续观察流只有瞬态 Network 自动重订阅，其余显式恢复
- [ ] REV-004 suspend 函数 main-safe，Data 层内部切换线程
- [ ] REV-005 刷新/查询/提交事件具备显式并发策略并有 StandardTestDispatcher 测试
- [ ] REV-006 深链参数、登录态、账号与恢复后字符串均已校验
- [ ] REV-007 日志无令牌、密码、手机号、证件号、支付信息与完整请求体
- [ ] REV-008 Unknown / Database 错误已记录并可上报
- [ ] REV-009 令牌刷新类型区分、single-flight、令牌代次比较正确
- [ ] REV-010 Worker 具备 accountId + generation、幂等键、outbox、退避与终止策略
- [ ] REV-011 Global State 属于 Data 单例，AppUiState 不聚合 Feature 状态
- [ ] REV-012 登录根导航只由 AppViewModel / AppNavigation 处理
- [ ] REV-013 共享业务规则在 `:domain`，Feature 私有规则位于纯 Kotlin `domain` 包
- [ ] REV-014 公开 Domain / Core API 变更完成兼容性评审
- [ ] REV-015 远程 / 本地错误映射分别覆盖且未重复处理认证失效
- [ ] REV-016 UiState 发布后不被原持有者修改（集合已防御性拷贝）
- [ ] REV-017 AppCoordinator（如引入）不持有 NavController/UiState，覆盖取消与恢复
- [ ] REV-018 模块拆分、公开契约变更、策略偏离均有 ADR
- [ ] REV-019 存量豁免有负责人、截止日期且未新增违规
- [ ] REV-020 核心路径测试与 CI 证据完整
