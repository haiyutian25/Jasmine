# ADR-0005：粒子文字启动页

- 状态：Accepted
- 日期：2026-12-06
- 负责人：ui

## 背景

主界面需要一段开场效果：粒子聚成应用名、文字落定、尾迹散开。参考实现来自另一个工程（`Fusion` 的 `components/particle`），本次整体复制到 `:core:designsystem`，并按 Jasmine 的主题体系适配。

## 决策

- **代码位置**：`:core:designsystem/particle`，四个文件原样保留分工——`ParticleReel`（舞台与时间轴）、`ParticleField`（粒子场与文字墨迹采样）、`ParticleMotion`（时间轴常数与进度函数）、`ParticleLaunchReel`（启动外壳）。
- **主题适配**：参考实现只耦合了三处主题；改为 `MaterialTheme.colorScheme`（背景/前景/主色/次色/第三色）与 `isSystemInDarkTheme()`（暗色下才用加色混合），不引入任何 Fusion 类型。
- **文案**：粒子聚成的单词由 `Fusion` 改为 `Jasmine`，集中在 `PARTICLE_WORD` 一个常量里。
- **接入**：`MainActivity` 用 `Box` 把 `ParticleLaunchReel` 盖在 `AppRoot` 之上，落字后停留 1.1s 自动交还，点按立即跳过；`rememberSaveable` 保证旋屏不重播。开关是 `MainActivity.SHOW_LAUNCH_REEL`，改 `false` 即回到直接进聊天页。
- **不做的事**：不改动画节奏与粒子参数（保持参考实现的手感），不把它做成可配置项，也不接入设置页的重播入口——当前只需要启动一次。

## 备选方案

1. 重写成 Jasmine 自己的风格（配色/字体/时间轴都调）：会丢掉参考实现调好的手感，收益不明显，先原样复制。
2. 放在 `:feature:home`：启动页属于应用级呈现，`MainActivity` 是唯一正确的宿主；放进 feature 会让 app 依赖 feature 的 UI。
3. 用 Android 12 SplashScreen API：只能显示静态图标，做不出粒子聚拢的效果。

## 影响

- 新增公开 API：`ParticleReel`、`ParticleLaunchReel`；`architecture/public-api.snapshot` 已更新。
- 启动多约 4.2 秒的开场动画（可点按跳过）；不参与导航，返回键在动画期间仍按系统默认处理。
- 粒子在低端机上是 3600 个点的逐帧绘制，参考实现已在暗色下用加色混合、按颜色分桶；如果后续发现掉帧，优先降 `PARTICLE_COUNT`。

## 复审条件

需要把开场动画做成设置项、需要按事件（深链/通知）跳过开场，或要移植设置页的重播入口时复审。
