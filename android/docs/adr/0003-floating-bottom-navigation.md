# ADR-0003：底部悬浮导航胶囊

- 状态：Accepted
- 日期：2026-12-06
- 负责人：ui

## 背景

主界面需要一层底部导航，形态为可拖拽、松手吸附到左右边缘的悬浮胶囊：折叠时是一个 54dp 圆钮，点开成整条导航。已有一套参考实现（`Fusion/core/ui/.../components/navigation`），本次完整移植到 `:core:designsystem`，并在 `:feature:home` 接入为底部导航。

《Android Jetpack Compose 独立顶部悬浮操作栏组件开发需求.md》只约束顶部悬浮栏，且明确「不开发底部悬浮操作栏」。本次需求显式要求底部导航，因此该文件中的范围条款对新组件不再适用；其**工程约束**（独立组件、不依赖 Scaffold / Navigation / 具体页面、状态外置、样式可配置、样式默认值合理、组件内不做业务跳转）继续作为本组件的验收标准。

## 决策

- **组件归属**：放在 `:core:designsystem` 的 `floating/nav` 包（与 `floating/FloatingTopBar` 并列），模块依赖保持为空（`modules.yaml` 中 `:core:designsystem` 的 `main: []`），只用 Compose / Material3。
- **单一公开入口**：`FloatingNav(tabs, selectedIndex, label, icon, state, style, onSelect, onAction, modifier)`。展开样式（SPRING 圆形指示器 / LIQUID 液体凸起）由 `FloatingNavStyle.barStyle` 选择，两种实现均为 `internal`。
- **状态外置**：`FloatingNavState` / `FloatingNavMetrics` / `FloatingNavAction` 是可测试的纯数据与纯函数，组件自身不持有状态；tap 判定、自动收起与页面切换由宿主决定。
- **手势**：单个 `pointerInput` 内自写 `awaitEachGesture` + `dragUntilUp`，不用 `detectTapGestures` / `detectDragGestures`（两者同节点会互相抢手势，手指一动 tap 识别器就取消拖拽）。
- **吸附**：松手后按落点在左半/右半归到 `0` 或 `maxInsetPx`，并把结果写回存储 inset，避免下次按下跳回手指离开的位置。
- **Insets**：只避让系统导航栏／手势条（`WindowInsets.navigationBars`），不避让输入法——键盘弹起时导航应被键盘盖住，而不是浮到键盘上。可通过 `applyNavigationBarInsets = false` 关闭。
- **样式**：`FloatingNavStyle` 提供颜色、尺寸、透明度、动画时长与 Insets 开关，均有默认值；颜色为 `null` 时回落主题（浅色 `surfaceContainerLowest` / 深色 `secondaryContainer`，与顶部悬浮栏同一规则）。
- **接入**：`:feature:home` 顶层 `Box` 叠加 `FloatingNav`，三个入口「对话 / 页面 2 / 页面 3」，后两个是空白占位页；导航展开后 5 秒无操作自动收起。

## 备选方案

1. 用 `NavigationBar` / `Scaffold.bottomBar`：占用页面布局空间、带导航栏厚重感，且违背独立悬浮组件的约束。
2. 直接把参考实现的 `FusionTheme` 依赖照搬：`:core:designsystem` 不应认识其它项目的主题，改为 `MaterialTheme` + 样式覆盖。
3. 把选择页面的状态放进 `HomeViewModel`：导航的拖拽/展开属于纯 UI 状态，放进 UDF 链会增加与业务无关的事件与测试；当前以宿主 `remember` 持有，纯逻辑已由 `FloatingNavState` 单测覆盖。

## 影响

- 新增公开 API：`FloatingNav`、`FloatingNavState`、`FloatingNavMetrics`、`FloatingNavAction`、`FloatingNavStyle`、`FloatingNavBarStyle`、`NavIcon`、`NavIcons`、`TracingNavIcon`。`architecture/public-api.snapshot` 已同步更新。
- `:core:designsystem` 新增单元测试 `FloatingNavStateTest`（吸附、区间约束、tap 判定、展开/收起）。
- 主界面新增两个空白页，后续功能落地时替换 `HomeTab` 的名称、图标与页面内容。
- 参考实现的英文注释已改写为中文，保留了「为什么」的记录（反向区间崩溃、手势冲突、闭包捕获旧回调）。

## 复审条件

需要第三种展开样式、导航需要跨模块复用，或要把拖拽位置持久化到设置中时复审。
