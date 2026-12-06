# ADR-0006：主题切换（跟随系统 / 浅色 / 深色）

- 状态：Accepted
- 日期：2026-12-06
- 负责人：ui

## 背景

配色改成参考工程的浅蓝灰页底之后，需要让用户自己决定明暗：跟随系统、始终浅色、始终深色。主题是应用级呈现，必须在根结点生效，而设置入口在 `:feature:home` 的设置页里。

## 决策

- **偏好模型**：领域新增 `AppTheme { SYSTEM, LIGHT, DARK }`，带 `isDark(systemDark)` 把「系统当前深色与否」折算成最终明暗，界面不需要各自再写一遍 when。
- **持久化**：沿用 `UiPreferencesRepository`（DataStore 键 `ui.appTheme`，默认 `SYSTEM`），与导航样式放在同一个偏好仓库里，读写路径一致。
- **应用级生效**：`AppViewModel` 暴露 `theme: StateFlow<AppTheme>`，`AppRoot` 用 `JasmineTheme(darkTheme = theme.isDark(isSystemInDarkTheme()))` 包住整个导航图；切换后整棵树重组，不需要重启 Activity。
- **设置入口**：设置菜单新增「外观」，子页面三个选项（跟随系统 / 浅色 / 深色），选中即写入，副标题显示当前选择。写入失败保留旧主题并弹提示。
- **状态同源**：`HomeViewModel` 也订阅同一仓库（设置页要显示当前选择），两边都只是观察者，唯一写入点是设置页。
- **粒子启动页**：舞台的加色混合改为按「当前主题底色的亮度」判断，而不是 `isSystemInDarkTheme()`，强制深色时开场也按深色画。

## 备选方案

1. 用 `AppCompatDelegate.setDefaultNightMode`：需要把主题换成 AppCompat，且与 Compose 的 `MaterialTheme` 两套状态并存，容易出现「系统栏已变、页面没变」。
2. 在 `HomeViewModel` 里持有主题、由 feature 驱动应用外观：feature 反向控制宿主，违背单向依赖。
3. 主题值写进 `ChatSettings`：业务配置里混入呈现偏好，且保存校验（必须三项非空）会误伤主题写入。

## 影响

- 新增公开 API：`AppTheme`、`UiPreferencesRepository.appTheme` / `saveAppTheme`；`architecture/public-api.snapshot` 已更新。
- `HomeUiState`（internal）新增 `appTheme` 与 `SetAppTheme` 事件；`AppViewModel` 构造参数新增偏好仓库。
- 新增测试：仓库默认值与持久化、reducer 与 ViewModel 的主题路径、Compose 断言（菜单 → 外观 → 深色）。
- 主题切换是即时换肤，没有转场动画；深色下的页面底色为 `#17191D`，卡片为 `#1B1C20`。

## 复审条件

需要按时间自动切换、需要跟随壁纸取色，或要把主题选择同步到账号时复审。
