# ADR-0009：检查更新（GitHub Releases）

- 状态：Accepted
- 日期：2026-12-07
- 负责人：platform

## 背景

克隆工程 `Fusion` 的设置页有一个「检查更新」入口，读的是 GitHub Releases：先打正式 API，被限流时退回 `.atom` 信息流。我们的设置页也要同样的入口与同一套接口，但界面保持自己的卡片 + 子页面布局。

## 决策

- **接口**：`https://api.github.com/repos/haiyutian25/Jasmine/releases/latest`；请求带 `Accept: application/vnd.github+json` 与 `User-Agent: Jasmine/<版本>`（GitHub 没有 UA 会直接 403）。
- **抗限流（三层退让）**：未认证的 API 每小时只有 60 次、按 IP 计，同一出口下很容易烧完。
  1. 发条件请求：缓存上次的 `ETag`，之后带 `If-None-Match`；内容没变时 304，**GitHub 明确说明 304 不计入配额**。
  2. 读 `X-RateLimit-Remaining` / `X-RateLimit-Reset`：剩余为 0 时记下重置时刻，在此之前完全不再碰 API。
  3. 静默期内（以及遇到 403 / 429 时）改读 `https://github.com/haiyutian25/Jasmine/releases.atom`——信息流不按 IP 计数。服务端没给重置时间时保守退避 10 分钟。
- **信息流也带说明**：`.atom` 的 `content` 就是发布正文（转义过的 HTML），先解码实体再剥标签转成纯文本，末尾工作流附的 `SHA-256` 段落整段切掉——手机上那串哈希读不了也复制不走，说明只留改了什么。信息流里没有资产大小与校验值，所以这一路只按发布工作流的固定命名 `Jasmine-arm64-<tag>.apk` 拼下载地址、不做 SHA-256 校验，静默期内照样能在应用内更新。
- **没有发布不算错误**：`404` 表示仓库还没发过 release，映射成「最新版本 = 当前版本」，界面显示「已是最新版本」，而不是一次失败。其它 4xx/5xx 照常按错误上报。
- **分层**：`domain` 有 `AppUpdateInfo`、`SemanticVersion`、`AppUpdateRepository` 与 `CheckForUpdateUseCase`；`data` 有 `GitHubReleaseApi`（访问 GitHub）与 `AppUpdateRepositoryImpl`（拼装版本号）。界面只拿到 `UpdateCheckUi` 的四种状态。
- **版本比较**：Go 语义的 semver 比较，`v` 前缀在仓库层剥掉；任一方不是合法 `x.y.z` 就按「没有更新」处理——宁可少提示，也不误报。
- **入口**：设置菜单最后一行「检查更新」，副标题显示当前版本；子页面**进入时不发请求**，由用户点「立即检查」才查，失败可重试。这样打开设置不会产生一次后台流量，也不会在无网时白白闪一条错误。
- **应用内下载安装**：发布里带 `.apk` 资产时，页面主按钮变「下载更新」→「立即安装」。下载走 `ApkDownloader`：边下边写缓存、按大小与 SHA-256 校验，任一不符即删文件并报错；下载中可取消，取消会中止请求并删掉半截文件；装的时候用 `FileProvider` 把 `cacheDir/updates` 下的 APK 以 `content://` 交给系统安装器，未知来源授权由系统弹窗处理（清单里声明 `REQUEST_INSTALL_PACKAGES`）。发布里没有 APK 时退回「打开发布页」。
- **清理时机**：安装包**不能在拉起安装器之后立刻删**——安装器异步读这个文件，删早了会报「解析软件包时出现问题」。改为在下次 `HomeViewModel` 初始化、以及下次点「立即检查」时清掉上一轮的残留，既不会让安装失败，也不会一直占十几兆。
- **失败要说清是哪一步**：下载器把「内容与预期不符（大小 / SHA-256）」和「写不进缓存（多半是空间不够）」单独分类成 `UPDATE_INTEGRITY` / `UPDATE_STORAGE`，超时也从一般的连接失败里分出来；界面按码给中文说明，而不是一律「发生未知错误」——用户才知道该重下、该清空间，还是该换网络。

## 备选方案

1. 用 GitHub API 的 `/releases` 列表再自己挑最新：多一次解析，且同样受限流影响。
2. 直接在界面里下载 APK：需要存储权限、`REQUEST_INSTALL_PACKAGES`、签名校验，且与我们自己的分发方式冲突。
3. 用 App 内 WebView 显示发布页：GitHub 在 WebView 里登录态与脚本都有坑，交给系统浏览器更稳。

## 影响

- 新增公开 API：`AppUpdateInfo`（含 `apkUrl` / `apkSizeBytes` / `apkSha256` / `canInstallInApp`）、`AppUpdateRepository`（新增 `downloadApk`）、`CheckForUpdateUseCase`（新增 `download`）、`GitHubReleaseApi`/`GitHubReleaseApiImpl`、`RemoteRelease`、`RemoteApk`、`ApkDownloader`、`AppUpdateRepositoryImpl`、`UpdateEndpointsModule`；`architecture/public-api.snapshot` 已更新。
- `HomeViewModel` 构造参数新增 `CheckForUpdateUseCase`；`HomeUiState` 新增 `currentVersion`、`updateCheck` 与 `updateInstall`；ViewModel 额外暴露 `pendingInstall`，由界面拉起安装器后置空，避免重组重复安装。
- 清单新增 `REQUEST_INSTALL_PACKAGES` 与 `FileProvider`（`${applicationId}.fileprovider`，只暴露 `cache-path/updates`）。
- 新增测试：`SemanticVersionTest`、`GitHubReleaseApiTest`（解析 / 限流回退 / 404 / 500 / APK 资产）、`ApkDownloader` 的校验路径、reducer 与 ViewModel 的检查与下载状态、Compose 的「进页面不自动查」「下载」「立即安装」。
- 仓库地址写死在 `GitHubReleaseEndpoints` 的默认值里；换仓库只改这一处，测试通过注入指向 MockWebServer。

## 复审条件

需要后台静默更新、需要区分预发布与正式发布、或发布迁移到别处（如自建更新服务）时复审。

## 附：发布工作流的触发方式

`.github/workflows/release.yml` **只在需要发版时跑**——手动在 Actions 页面点 `Run workflow`，或推一个 `v*.*.*` 标签。普通提交不会触发，所以 Actions 里不会因为每次推送都多一条「判断后跳过」的记录。

手动触发时 `bump`（默认勾选）会把补丁号 +1 并提交回仓库，再按新版本号发布；不勾则直接发 `libs.versions.toml` 里的当前版本。标签触发则以标签为准，并要求它与文件里的版本一致，防止「代码是 1.0.2、标签是 1.0.3」这种错位。
