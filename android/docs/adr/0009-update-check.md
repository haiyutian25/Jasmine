# ADR-0009：检查更新（GitHub Releases）

- 状态：Accepted
- 日期：2026-12-07
- 负责人：platform

## 背景

克隆工程 `Fusion` 的设置页有一个「检查更新」入口，读的是 GitHub Releases：先打正式 API，被限流时退回 `.atom` 信息流。我们的设置页也要同样的入口与同一套接口，但界面保持自己的卡片 + 子页面布局。

## 决策

- **接口**：`https://api.github.com/repos/haiyutian25/Jasmine/releases/latest`；请求带 `Accept: application/vnd.github+json` 与 `User-Agent: Jasmine/<版本>`（GitHub 没有 UA 会直接 403）。
- **限流回退**：API 返回 403 / 429 时改读 `https://github.com/haiyutian25/Jasmine/releases.atom`。信息流不按 IP 计数，但只有 tag 与发布页，所以发布说明留空。
- **没有发布不算错误**：`404` 表示仓库还没发过 release，映射成「最新版本 = 当前版本」，界面显示「已是最新版本」，而不是一次失败。其它 4xx/5xx 照常按错误上报。
- **分层**：`domain` 有 `AppUpdateInfo`、`SemanticVersion`、`AppUpdateRepository` 与 `CheckForUpdateUseCase`；`data` 有 `GitHubReleaseApi`（访问 GitHub）与 `AppUpdateRepositoryImpl`（拼装版本号）。界面只拿到 `UpdateCheckUi` 的四种状态。
- **版本比较**：Go 语义的 semver 比较，`v` 前缀在仓库层剥掉；任一方不是合法 `x.y.z` 就按「没有更新」处理——宁可少提示，也不误报。
- **入口**：设置菜单最后一行「检查更新」，副标题显示当前版本；子页面进入即查一次，失败可点按钮重试。
- **不内置下载安装**：发现新版本时展示发布说明，并给「打开发布页」按钮跳系统浏览器。克隆工程有 APK 下载器与校验，但那需要签名与安装权限，超出本次范围。

## 备选方案

1. 用 GitHub API 的 `/releases` 列表再自己挑最新：多一次解析，且同样受限流影响。
2. 直接在界面里下载 APK：需要存储权限、`REQUEST_INSTALL_PACKAGES`、签名校验，且与我们自己的分发方式冲突。
3. 用 App 内 WebView 显示发布页：GitHub 在 WebView 里登录态与脚本都有坑，交给系统浏览器更稳。

## 影响

- 新增公开 API：`AppUpdateInfo`、`AppUpdateRepository`、`CheckForUpdateUseCase`、`GitHubReleaseApi`/`GitHubReleaseApiImpl`、`GitHubReleaseEndpoints`、`RemoteRelease`、`AppUpdateRepositoryImpl`、`UpdateEndpointsModule`；`architecture/public-api.snapshot` 已更新。
- `HomeViewModel` 构造参数新增 `CheckForUpdateUseCase`；`HomeUiState` 新增 `currentVersion` 与 `updateCheck`。
- 新增测试：`SemanticVersionTest`（7 条）、`GitHubReleaseApiTest`（解析 / 限流回退 / 404 / 500）、reducer 三条、ViewModel 四条、Compose 三条。
- 仓库地址写死在 `GitHubReleaseEndpoints` 的默认值里；换仓库只改这一处，测试通过注入指向 MockWebServer。

## 复审条件

需要自动下载并校验 APK、需要区分预发布与正式发布、或发布迁移到别处（如自建更新服务）时复审。
