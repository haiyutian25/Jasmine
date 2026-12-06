# ADR-0004：设置页与界面偏好持久化

- 状态：Accepted
- 日期：2026-12-06
- 负责人：ui

## 背景

右上角设置入口原来打开的是一个模态浮层，供应商配置和未来的其它设置都塞在同一张卡片里。需求是把浮层改成正经的设置页：功能分菜单、每项一个子页面，供应商设置与导航样式切换都放在里面。

## 决策

- **设置页结构**：`SettingsRoute` 由菜单页与两个子页面组成（`供应商设置`、`导航样式`），子页面状态保存在 `rememberSaveable`；系统返回键先在子页面与菜单间回退，再关闭设置页。页面切换用 `if/else` 替换聊天页内容，而不是覆盖在它上面——覆盖层会把手势一起吞掉，点击子控件不可靠。
- **草稿不丢**：输入框草稿从 `Composer` 提升到 `HomeScreenContent`（`rememberSaveable`），进出设置页时内容与滚动位置都保留。
- **表单回填**：`HomeUiState` 由 `settingsConfigured: Boolean` 改为持有 `ChatSettings?`，并由它推导 `settingsConfigured`，供应商子页面据此回填接口地址、模型与密钥，不再要求每次重填。
- **导航样式持久化**：新增领域模型 `NavigationStyle` 与仓库 `UiPreferencesRepository`（DataStore，键 `ui.navigationStyle`），与模型接入配置分开，避免把界面偏好混进业务配置。选择立即写入，界面状态由 Flow 回灌；写入失败保持旧样式并提示。
- **解耦**：领域层的 `NavigationStyle` 与设计系统的 `FloatingNavBarStyle` 分开，映射只发生在 `:feature:home`，`:domain` 不依赖任何 UI 类型。

## 备选方案

1. 把导航样式放进 `ChatSettings`：会让业务配置承担界面偏好，也会牵动模型配置的校验与保存路径。
2. 设置页做成导航图里的独立目的地（`SettingsRoute` NavHost 节点）：更"标准"，但需要把设置状态从 `HomeViewModel` 拆出独立 VM，并让首页与设置页共享同一份配置；当前只有一个设置入口，收益不足。
3. 覆盖层 + 吞手势：实现过一版，子控件的点击与输入在测试里不可靠，已放弃。

## 影响

- 新增公开 API：`NavigationStyle`、`UiPreferencesRepository`，以及测试替身 `FakeUiPreferencesRepository`；`architecture/public-api.snapshot` 已更新。
- `HomeUiState`（internal）字段调整：`settingsConfigured` 变为派生属性，`isSettingsDialogVisible` 更名 `isSettingsOpen`，新增 `settings`、`navigationStyle`。
- 新增测试：`FloatingNavStateTest`（导航状态机）、`UiPreferencesRepositoryIntegrationTest`（默认值/持久化），并更新 reducer、ViewModel 与 Compose 断言（菜单 → 子页面、样式切换）。
- 供应商配置保存成功后仍会自动退出设置页（沿用原浮层的行为）。

## 复审条件

设置项超过 4 个、需要从设置页进入二级页面，或导航样式要跟随账号/设备同步时，改为导航图目的地并拆分独立 ViewModel。
