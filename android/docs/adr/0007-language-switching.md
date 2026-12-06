# ADR-0007：语言切换（骨架 + 设置页先行）

- 状态：Accepted
- 日期：2026-12-06
- 负责人：ui

## 背景

需要让用户选择界面语言。参考工程的做法是把语言交给 Android 原生的「按应用设置语言」，本轮先落地机制与设置页的双语文案，其余页面的文案按批次后续抽取。

## 决策

- **存储即系统设置**：语言用 `AppCompatDelegate.setApplicationLocales` 写入平台（Android 13+ 与系统「应用 → 语言」共用；13 以下由清单里的 `AppLocalesMetadataHolderService` + `autoStoreLocales=true` 代存），不额外进 DataStore，避免同一偏好两处真相。
- **依赖与宿主**：`:app` 引入 `androidx.appcompat`，`Theme.Jasmine` 的父级改为 `Theme.AppCompat.DayNight.NoActionBar`，`MainActivity` 改为 `AppCompatActivity`。语言变化时 AppCompat 会重建 Activity，`stringResource` 全部按新语言重新解析。
- **领域接口**：`AppLanguage { SYSTEM(""), CHINESE("zh"), ENGLISH("en") }` 与 `AppLanguageRepository`（同步读写，无 Flow——换语言必然重建 Activity，不需要观察）。
- **状态**：`HomeViewModel` 启动时读一次当前语言放进 `HomeUiState.appLanguage`；选择后先写状态再写系统，避免重建瞬间显示旧选项。
- **文案**：`feature:home` 新增 `res/values/strings.xml`（中文，默认）与 `res/values-en/strings.xml`（英文），先覆盖设置页全部文案（菜单、供应商表单、外观、语言、导航样式、返回与勾选的无障碍描述）。枚举的 `label()` 改为返回 `@StringRes`，在 Compose 里用 `stringResource` 解析。
- **入口样式**：沿用本项目设置页的卡片 + 子页面（四张卡片：供应商设置 / 外观 / 语言 / 导航样式），不照搬参考工程的列表项 + 下拉菜单。

## 备选方案

1. 语言进 `UiPreferencesRepository` + `attachBaseContext` 手动包 Configuration：需要在 `attachBaseContext` 同步读到语言，只能阻塞读 DataStore 或维护一份内存快照，实现更脆。
2. 只做 Android 13+ 的 `LocaleManager`：26–32 的设备没有对应能力。
3. 一次性抽取全部文案：范围过大，聊天页与导航标签留到后续批次。

## 影响

- 新增公开 API：`AppLanguage`、`AppLanguageRepository`，测试替身 `FakeAppLanguageRepository`；`architecture/public-api.snapshot` 已更新。
- `Theme.Jasmine` 父级改为 AppCompat 主题；`:app` 多一个依赖（appcompat 1.7.1），窗口底色随 DayNight 变化，Compose 仍负责实际绘制。
- 切换语言会重建 Activity：ViewModel 与 `rememberSaveable` 的状态（当前设置子页、草稿）保留，滚动位置可能回到顶部。
- 目前只有设置页支持英文；聊天页、底部导航标签仍是中文硬编码，后续批次抽取。

## 复审条件

抽取聊天页与导航文案时、或需要支持第三种语言时复审；若发现 AppCompat 主题影响启动画面/系统栏，再评估改用 13+ LocaleManager + 低版本 Configuration 覆盖。
