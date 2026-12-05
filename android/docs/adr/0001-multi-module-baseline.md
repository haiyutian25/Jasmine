# ADR-0001：建立多模块基线并固定工具链

- 状态：Accepted
- 日期：2026-11-30
- 负责人：architecture

## 背景

工作区需要一套可直接编译、可被自动校验的 Android 多模块示例，严格对应《Android 现代化应用架构设计规范 V3.2》。规范要求模块边界由构建系统强制、版本必须可复现。

## 决策

- 模块集合：`:app`、`:domain`、`:data`、`:core:{common,network,database,datastore,designsystem,ui,logger,workmanager,testing}`、`:feature:{auth,home,profile}`、`:docs-test`。
- 工具链锁定：AGP 9.5.3、Gradle 9.9.3、Kotlin 2.4.21、KSP 2.3.13、Compose BOM 2026.11.01、compileSdk 37（minor 2）、targetSdk 37、minSdk 26、JVM target 17。
- AGP 9.6.0 在 Google Maven 返回 404（2026-11-30 实测），因此选择可解析的最高稳定版 9.5.3；升级需评审并同步本文档。
- convention plugins 使用显式 `Plugin<Project>` 实现，通过 Version Catalog API 声明依赖，避免预编译脚本在 AGP 9 下的访问器差异。
- `jasmine.architecture` 在根工程注册 `architectureCheck`，校验模块矩阵、公开契约、UiState/Reducer 约束、Effect 旁路、Worker 归属、Manifest 与依赖快照。
- 关闭 Gradle 配置缓存：`architectureCheck` 需读取实时模块图，属于工具限制而非放松架构约束。

## 备选方案

1. 使用 AGP 9.6.0：构建无法解析插件，放弃。
2. 用 Konsist 实现全部规则：部分模块图断言需要 Gradle 模型，混合方案更直接。
3. 保留配置缓存并跳过架构任务缓存：仍会在执行期访问 Project，放弃。

## 影响

- 新增模块必须同时更新 `modules.yaml`、`architecture/dependencies.snapshot` 与依赖矩阵。
- 版本升级必须更新本 ADR 与附录 A 对应条目。

## 复审条件

AGP 9.6.0 或更高版本在 Google Maven 可解析，或需要调整 compileSdk 小版本策略时复审。
