# ADR-0008：主题切换的圆形扩散转场

- 状态：Accepted
- 日期：2026-12-06
- 负责人：ui

## 背景

原型《圆形扩散明暗切换》里，点一下开关，新配色以按钮为圆心扩散开，旧配色从圆外退走，时长 0.7s、缓动 `cubic-bezier(.65,0,.35,1)`。要求把这一效果搬到应用里，并且由设置页那张「颜色模式」预览卡直接触发。

难点在于 Compose 里换主题是同一次重组的颜色替换：新旧两套配色不会同时存在，没法像原型的两个叠层那样直接做 clip-path。

## 决策

- **截图为旧画面**：点击时先用 `PixelCopy` 把当前窗口（本组件所在矩形）截成位图，**截完再**应用新主题。这样换色那一帧屏幕上不会出现「旧配色直接跳成新配色」的闪动。
- **方向照抄原型**：原型的深色层始终被圆形裁着——目标深色时圆从控件向外长（旧画面留在圆外），目标浅色时同一个圆向控件里收（旧画面留在圆内、浅色从画面外面渗回来）。`ThemeReveal.revealFrom(origin, toDark, applyTheme)` 的 `toDark` 就是这个方向。
- **挖洞显示新内容**：位图盖在新界面之上，只画「矩形减掉圆」的那一圈；圆内露出新主题。
  这一圈由 `PathFillType.EvenOdd`（大矩形 + 叠加一个圆）算出来，走普通的 `clipPath`（Intersect）。
  最初用的是 `clipPath(path, ClipOp.Difference)`，在硬件加速下不生效——整张旧画面被裁掉，效果退化成「瞬间换色」。
- **被打断**：扩散途中再点另一个模式，先让上一轮直接收尾，隔两帧（等画面干净）再重新截图。否则拍到的是「一半旧一半新」的中间帧，或者干脆没有动画。
- **入口**：`core:designsystem` 提供 `ThemeReveal`（`revealFrom(originInWindow, toDark, applyTheme)`）、`LocalThemeReveal` 与 `ThemeRevealHost`。`AppRoot` 在 `JasmineTheme` 内部套一层 `ThemeRevealHost`；设置页的预览卡用 `onGloballyPositioned` 记下自己在窗口里的中心，点击时把该点作为圆心。
- **动画参数**：`tween(900ms, CubicBezierEasing(0.65f, 0f, 0.35f, 1f))`；缓动照抄原型，时长从原型的 0.7s 放慢到 0.9s（0.7s 在手机上看偏快）。半径按「圆心到最远角」算，保证结束时整屏换完。
- **降级**：没有 `LocalThemeReveal`（单测、预览）、取不到 Activity 或截图失败时，直接调用 `applyTheme()`，功能不受影响；上一轮还在扩散时不重拍，直接换色。
- **同色不播**：目标明暗与当前屏幕一致时（如系统浅色 + 当前强制浅色，切到「跟随系统」）跳过扩散，直接写入偏好——两套配色相同，扩散本来也看不见，还白拍一张全屏位图。

## 备选方案

1. 嵌套两层 `JasmineTheme` 各画一遍界面：界面有状态（草稿、滚动位置、Effect），复制一份会重复副作用。
2. 用 `ViewAnimationUtils.createCircularReveal` 直接作用于 ComposeView：它裁的是整个 View，而 View 里的内容此刻只有一个配色，裁出来两侧没有差别。
3. 换主题后再截旧图：已经来不及，屏幕上只剩新配色。
4. 用 `GraphicsLayer.toImageBitmap()` 记录旧帧：需要在换色前就持续录制，开销比按需 PixelCopy 大得多。

## 影响

- 新增公开 API：`ThemeReveal`、`LocalThemeReveal`、`ThemeRevealHost`；`architecture/public-api.snapshot` 已更新。
- 一次全屏位图（约 10 MB）只在扩散的 0.9s 内存在，动画结束即释放引用。
- 截图期间系统栏由 SystemUI 单独绘制，不在这张位图里，所以动画过程中状态栏图标不会跟着消失。
- 动画是纯呈现，不写偏好；主题持久化仍由 ADR-0006 的仓库负责。

## 复审条件

需要支持「从任意控件触发」之外的入口（例如跟随系统的自动切换），或要改用预测式返回式的系统级转场时复审。
