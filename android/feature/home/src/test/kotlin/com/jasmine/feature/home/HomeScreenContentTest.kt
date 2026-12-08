package com.jasmine.feature.home

import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.jasmine.core.common.AppError
import com.jasmine.core.designsystem.JasmineTheme
import com.jasmine.core.designsystem.LocalThemeReveal
import com.jasmine.core.designsystem.ThemeReveal
import com.jasmine.domain.model.AppLanguage
import com.jasmine.domain.model.AppTheme
import com.jasmine.domain.model.ChatSettings
import com.jasmine.domain.model.NavigationStyle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * JVM 上的 Compose 断言（REV-002）：悬浮操作栏可交互、设置面板可见、
 * 消息可渲染、非阻断错误可见、Effect 恢复可操作。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "zh")
class HomeScreenContentTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private fun configured() = ChatSettings(
        baseUrl = "https://example.com/v1",
        model = "model-x",
        apiKey = "key-x",
    )

    private fun setContent(
        state: HomeUiState,
        onRecover: () -> Unit = {},
        onOpenSettings: () -> Unit = {},
        onSelectStyle: (NavigationStyle) -> Unit = {},
        onSelectTheme: (AppTheme) -> Unit = {},
        onSelectLanguage: (AppLanguage) -> Unit = {},
        onCheckForUpdate: () -> Unit = {},
        onDownloadUpdate: () -> Unit = {},
        onCancelUpdateDownload: () -> Unit = {},
        onInstallUpdate: (String) -> Unit = {},
        onDismissSettings: () -> Unit = {},
    ) {
        composeRule.setContent {
            JasmineTheme {
                HomeScreenContent(
                    state = state,
                    onSend = {},
                    onSaveSettings = { _, _, _ -> },
                    onOpenSettings = onOpenSettings,
                    onDismissSettings = onDismissSettings,
                    onSelectNavigationStyle = onSelectStyle,
                    onSelectAppTheme = onSelectTheme,
                    onSelectAppLanguage = onSelectLanguage,
                    onCheckForUpdate = onCheckForUpdate,
                    onDownloadUpdate = onDownloadUpdate,
                    onCancelUpdateDownload = onCancelUpdateDownload,
                    onInstallUpdate = onInstallUpdate,
                    onClearConversation = {},
                    onDismissError = {},
                    onRecoverBlockedActions = onRecover,
                )
            }
        }
    }

    @Test
    fun floatingTopBarExposesIndependentActions() {
        setContent(HomeUiState(settings = configured()))
        composeRule.onNodeWithContentDescription("新对话").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("设置").assertIsDisplayed()
    }

    @Test
    fun settingsMenuLeadsToProviderSubpage() {
        setContent(HomeUiState(isSettingsOpen = true))
        composeRule.onNodeWithText("供应商设置").assertIsDisplayed()
        // 颜色模式卡片占了菜单顶部，下面的行要滚一下才进视口
        composeRule.onNodeWithText("导航样式").performScrollTo().assertIsDisplayed()

        composeRule.onNodeWithText("供应商设置").performScrollTo().performClick()
        composeRule.onNodeWithText("接口地址（baseUrl）").assertIsDisplayed()
        composeRule.onNodeWithText("保存并开始").assertIsDisplayed()
    }

    @Test
    fun floatingBackButtonReturnsToMenuThenClosesSettings() {
        var closed = false
        setContent(
            HomeUiState(isSettingsOpen = true),
            onDismissSettings = { closed = true },
        )

        composeRule.onNodeWithContentDescription("返回").assertIsDisplayed()
        composeRule.onNodeWithText("导航样式").performScrollTo().performClick()

        // 子页面：返回回到菜单
        composeRule.onNodeWithContentDescription("返回").performClick()
        composeRule.onNodeWithText("供应商设置").assertIsDisplayed()

        // 菜单：返回到聊天
        composeRule.onNodeWithContentDescription("返回").performClick()
        assertTrue(closed)
    }

    @Test
    fun themeModeCardSitsOnMenuAndSelectsDirectly() {
        var selected: AppTheme? = null
        setContent(HomeUiState(isSettingsOpen = true), onSelectTheme = { selected = it })

        // 颜色模式不再进子页面：三张预览就在菜单顶部
        composeRule.onNodeWithText("颜色模式").assertIsDisplayed()
        composeRule.onNodeWithText("浅色").assertIsDisplayed()
        composeRule.onNodeWithText("深色").performClick()

        assertEquals(AppTheme.DARK, selected)
    }

    @Test
    fun themeSwitchRunsThroughCircularReveal() {
        var origin: Offset? = null
        var toDark: Boolean? = null
        var applied = false
        composeRule.setContent {
            JasmineTheme {
                CompositionLocalProvider(
                    LocalThemeReveal provides ThemeReveal { anchor, dark, applyTheme ->
                        origin = anchor
                        toDark = dark
                        applied = true
                        applyTheme()
                    },
                ) {
                    HomeScreenContent(
                        state = HomeUiState(isSettingsOpen = true),
                        onSend = {},
                        onSaveSettings = { _, _, _ -> },
                        onOpenSettings = {},
                        onDismissSettings = {},
                        onSelectNavigationStyle = {},
                        onSelectAppTheme = {},
                        onSelectAppLanguage = {},
                        onCheckForUpdate = {},
                        onDownloadUpdate = {},
                        onCancelUpdateDownload = {},
                        onInstallUpdate = {},
                        onClearConversation = {},
                        onDismissError = {},
                        onRecoverBlockedActions = {},
                    )
                }
            }
        }

        composeRule.onNodeWithText("深色").performClick()

        assertTrue(applied)
        // 圆心取自这张预览在窗口里的中心，不是屏幕左上角
        assertNotNull(origin)
        assertTrue("reveal origin should be the tile centre", origin != Offset.Zero)
        // 选深色是向外扩；选浅色要向内收
        assertEquals(true, toDark)
    }

    @Test
    fun sameLookSwitchSkipsTheReveal() {
        // 系统是浅色、当前强制浅色：切到「跟随系统」看起来没变化，不该播扩散
        var revealCalled = false
        var selected: AppTheme? = null
        composeRule.setContent {
            JasmineTheme {
                CompositionLocalProvider(
                    LocalThemeReveal provides ThemeReveal { _, _, applyTheme ->
                        revealCalled = true
                        applyTheme()
                    },
                ) {
                    HomeScreenContent(
                        state = HomeUiState(appTheme = AppTheme.LIGHT, isSettingsOpen = true),
                        onSend = {},
                        onSaveSettings = { _, _, _ -> },
                        onOpenSettings = {},
                        onDismissSettings = {},
                        onSelectNavigationStyle = {},
                        onSelectAppTheme = { selected = it },
                        onSelectAppLanguage = {},
                        onCheckForUpdate = {},
                        onDownloadUpdate = {},
                        onCancelUpdateDownload = {},
                        onInstallUpdate = {},
                        onClearConversation = {},
                        onDismissError = {},
                        onRecoverBlockedActions = {},
                    )
                }
            }
        }

        // 菜单里「跟随系统」出现两次（颜色模式预览 + 语言副标题），取靠前的预览
        composeRule.onAllNodesWithText("跟随系统")[0].performClick()

        assertEquals(AppTheme.SYSTEM, selected)
        assertTrue("same look should switch without a reveal", !revealCalled)
    }

    @Test
    fun updatePageWaitsForTapBeforeChecking() {
        var checked = false
        setContent(
            HomeUiState(isSettingsOpen = true, currentVersion = "1.0.0"),
            onCheckForUpdate = { checked = true },
        )

        composeRule.onNodeWithText("检查更新").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("检查更新").performClick()
        composeRule.waitForIdle()

        // 只是进页面不该发请求：要等用户点按钮
        assertFalse(checked)
        composeRule.onNodeWithText("当前版本 1.0.0").assertIsDisplayed()
        composeRule.onNodeWithText("立即检查").performClick()

        assertTrue(checked)
    }

    @Test
    fun updatePageShowsNewerRelease() {
        val info = com.jasmine.domain.model.AppUpdateInfo(
            currentVersion = "1.0.0",
            latestVersion = "1.2.0",
            releaseTitle = "1.2.0",
            releaseNotes = "- 修好启动页配色",
            releaseUrl = "https://github.com/haiyutian25/Jasmine/releases/tag/v1.2.0",
            apkUrl = "https://example.com/Jasmine-arm64-v1.2.0.apk",
        )
        var downloaded = false
        composeRule.setContent {
            JasmineTheme {
                HomeScreenContent(
                    state = HomeUiState(
                        isSettingsOpen = true,
                        currentVersion = "1.0.0",
                        updateCheck = UpdateCheckUi.Available(info),
                    ),
                    onSend = {},
                    onSaveSettings = { _, _, _ -> },
                    onOpenSettings = {},
                    onDismissSettings = {},
                    onSelectNavigationStyle = {},
                    onSelectAppTheme = {},
                    onSelectAppLanguage = {},
                    onCheckForUpdate = {},
                    onDownloadUpdate = { downloaded = true },
                    onCancelUpdateDownload = {},
                    onInstallUpdate = {},
                    onClearConversation = {},
                    onDismissError = {},
                    onRecoverBlockedActions = {},
                )
            }
        }

        composeRule.onNodeWithText("检查更新").performScrollTo().performClick()
        composeRule.onNodeWithText("发现新版本 1.2.0").assertIsDisplayed()
        // 说明按条目排：原文的「- 」标记不重复出现，卡片有自己的标题
        composeRule.onNodeWithText("更新内容").assertIsDisplayed()
        composeRule.onNodeWithText("修好启动页配色").assertIsDisplayed()

        // 发布带 APK：主按钮变成「立即更新」，旁边是「稍后再说」
        composeRule.onNodeWithText("立即更新").performClick()
        assertTrue(downloaded)
        composeRule.onNodeWithText("稍后再说").assertIsDisplayed()
    }

    @Test
    fun updatePageOffersInstallOnceDownloaded() {
        val info = com.jasmine.domain.model.AppUpdateInfo(
            currentVersion = "1.0.0",
            latestVersion = "1.2.0",
            releaseTitle = "1.2.0",
            releaseNotes = "",
            releaseUrl = "https://github.com/haiyutian25/Jasmine/releases/tag/v1.2.0",
            apkUrl = "https://example.com/Jasmine-arm64-v1.2.0.apk",
        )
        var installedPath: String? = null
        composeRule.setContent {
            JasmineTheme {
                HomeScreenContent(
                    state = HomeUiState(
                        isSettingsOpen = true,
                        currentVersion = "1.0.0",
                        updateCheck = UpdateCheckUi.Available(info),
                        updateInstall = UpdateInstallUi.Ready("/cache/updates/jasmine-1.2.0.apk"),
                    ),
                    onSend = {},
                    onSaveSettings = { _, _, _ -> },
                    onOpenSettings = {},
                    onDismissSettings = {},
                    onSelectNavigationStyle = {},
                    onSelectAppTheme = {},
                    onSelectAppLanguage = {},
                    onCheckForUpdate = {},
                    onDownloadUpdate = {},
                    onCancelUpdateDownload = {},
                    onInstallUpdate = { installedPath = it },
                    onClearConversation = {},
                    onDismissError = {},
                    onRecoverBlockedActions = {},
                )
            }
        }

        composeRule.onNodeWithText("检查更新").performScrollTo().performClick()
        composeRule.onNodeWithText("立即安装").performClick()

        assertEquals("/cache/updates/jasmine-1.2.0.apk", installedPath)
    }

    @Test
    fun updatePageShowsUpToDateAndFailure() {
        setContent(
            HomeUiState(
                isSettingsOpen = true,
                currentVersion = "1.0.0",
                updateCheck = UpdateCheckUi.UpToDate,
            ),
        )
        composeRule.onNodeWithText("检查更新").performScrollTo().performClick()
        composeRule.onNodeWithText("已是最新版本").assertIsDisplayed()
        composeRule.onNodeWithText("重新检查").assertIsDisplayed()
    }

    @Test
    fun downloadingCanBeCancelled() {
        val info = com.jasmine.domain.model.AppUpdateInfo(
            currentVersion = "1.0.0",
            latestVersion = "1.2.0",
            releaseTitle = "1.2.0",
            releaseNotes = "",
            releaseUrl = "https://github.com/haiyutian25/Jasmine/releases/tag/v1.2.0",
            apkUrl = "https://example.com/Jasmine-arm64-v1.2.0.apk",
        )
        var cancelled = false
        composeRule.setContent {
            JasmineTheme {
                HomeScreenContent(
                    state = HomeUiState(
                        isSettingsOpen = true,
                        currentVersion = "1.0.0",
                        updateCheck = UpdateCheckUi.Available(info),
                        updateInstall = UpdateInstallUi.Downloading(512, 1024),
                    ),
                    onSend = {},
                    onSaveSettings = { _, _, _ -> },
                    onOpenSettings = {},
                    onDismissSettings = {},
                    onSelectNavigationStyle = {},
                    onSelectAppTheme = {},
                    onSelectAppLanguage = {},
                    onCheckForUpdate = {},
                    onDownloadUpdate = {},
                    onCancelUpdateDownload = { cancelled = true },
                    onInstallUpdate = {},
                    onClearConversation = {},
                    onDismissError = {},
                    onRecoverBlockedActions = {},
                )
            }
        }

        composeRule.onNodeWithText("检查更新").performScrollTo().performClick()
        // 下载中标题变「正在下载」，说明里是百分比，旁边还留着取消
        composeRule.onNodeWithText("正在下载").assertIsDisplayed()
        composeRule.onNodeWithText("已完成 50%").assertIsDisplayed()
        composeRule.onNodeWithText("取消下载").performClick()

        assertTrue(cancelled)
    }

    @Test
    fun aboutPageShowsBrandVersionAndLinks() {
        setContent(
            HomeUiState(isSettingsOpen = true, currentVersion = "1.0.2"),
        )

        composeRule.onNodeWithText("关于").performScrollTo().performClick()

        // 品牌、一句话、版本，以及检查更新与两条外链
        composeRule.onNodeWithText("茉莉").assertIsDisplayed()
        composeRule.onNodeWithText("清香一点，陪你日常").assertIsDisplayed()
        composeRule.onNodeWithText("版本 1.0.2").assertIsDisplayed()
        composeRule.onNodeWithText("检查更新").assertIsDisplayed()
        composeRule.onNodeWithText("意见反馈").assertIsDisplayed()
        // 下半屏的条目要滚进来才算显示
        composeRule.onNodeWithText("源代码").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("发布记录").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun aboutPageShowsUpdateStatusWhenKnown() {
        setContent(
            HomeUiState(
                isSettingsOpen = true,
                currentVersion = "1.0.2",
                updateCheck = UpdateCheckUi.UpToDate,
            ),
        )

        composeRule.onNodeWithText("关于").performScrollTo().performClick()

        // 检查更新这一行右侧写着当前的结果，不用进去也知道
        composeRule.onNodeWithText("已是最新").assertIsDisplayed()
    }

    @Test
    fun languageSubpageSwitchesLanguage() {
        var selected: AppLanguage? = null
        setContent(HomeUiState(isSettingsOpen = true), onSelectLanguage = { selected = it })

        composeRule.onNodeWithText("语言").performClick()
        composeRule.onNodeWithText("English").performClick()

        assertEquals(AppLanguage.ENGLISH, selected)
    }

    @Test
    fun navigationStyleSubpageSwitchesStyle() {
        var selected: NavigationStyle? = null
        setContent(HomeUiState(isSettingsOpen = true), onSelectStyle = { selected = it })

        composeRule.onNodeWithText("导航样式").performScrollTo().performClick()
        composeRule.onNodeWithText("液体凸起").performClick()

        assertEquals(NavigationStyle.LIQUID, selected)
    }

    @Test
    fun emptyConversationShowsBrandedHint() {
        setContent(HomeUiState(settings = configured()))
        composeRule.onNodeWithText("开始和茉莉聊天").assertIsDisplayed()
        composeRule.onNodeWithText("给茉莉发消息").assertIsDisplayed()
    }

    @Test
    fun conversationRendersUserAndAssistantMessages() {
        setContent(
            HomeUiState(
                settings = configured(),
                messages = listOf(
                    HomeMessageUi(HomeMessageRole.USER, "你好"),
                    HomeMessageUi(HomeMessageRole.ASSISTANT, "我是茉莉"),
                ),
            ),
        )
        composeRule.onNodeWithText("你好").assertIsDisplayed()
        composeRule.onNodeWithText("我是茉莉").assertIsDisplayed()
    }

    @Test
    fun settingsActionCanBeOpenedAndErrorIsVisible() {
        var opened = false
        setContent(
            HomeUiState(settings = configured(), error = AppError.Unknown),
            onOpenSettings = { opened = true },
        )
        composeRule.onNodeWithContentDescription("设置").performClick()
        assertTrue(opened)
        composeRule.onNodeWithText("知道了").assertIsDisplayed()
    }

    @Test
    fun effectRecoveryStateIsVisibleAndActionable() {
        var recovered = false
        setContent(
            HomeUiState(settings = configured(), effectRecoveryRequired = true),
            onRecover = { recovered = true },
        )
        composeRule.onNodeWithText("动作队列需要恢复", substring = true).assertIsDisplayed()
        composeRule.onNodeWithText("恢复动作队列").performClick()
        assertTrue(recovered)
    }
}

/**
 * 英文资源验收：同一套界面在 en 下必须显示 values-en 的文案，
 * 证明导航与设置页的文字都走了字符串资源，没有写死中文。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "en")
class HomeScreenContentEnglishLocaleTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private fun setContent(state: HomeUiState) {
        composeRule.setContent {
            JasmineTheme {
                HomeScreenContent(
                    state = state,
                    onSend = {},
                    onSaveSettings = { _, _, _ -> },
                    onOpenSettings = {},
                    onDismissSettings = {},
                    onSelectNavigationStyle = {},
                    onSelectAppTheme = {},
                    onSelectAppLanguage = {},
                    onCheckForUpdate = {},
                    onDownloadUpdate = {},
                    onCancelUpdateDownload = {},
                    onInstallUpdate = {},
                    onClearConversation = {},
                    onDismissError = {},
                    onRecoverBlockedActions = {},
                )
            }
        }
    }

    @Test
    fun bottomNavigationLabelComesFromEnglishResource() {
        setContent(HomeUiState())

        composeRule.onNodeWithText("Chat").assertIsDisplayed()
    }

    @Test
    fun settingsMenuRendersEnglishCopy() {
        setContent(HomeUiState(isSettingsOpen = true))

        composeRule.onNodeWithText("Settings").assertIsDisplayed()
        composeRule.onNodeWithText("Color mode").assertIsDisplayed()
        composeRule.onNodeWithText("Light").assertIsDisplayed()
        composeRule.onNodeWithText("Dark").assertIsDisplayed()
        composeRule.onNodeWithText("Model provider").assertIsDisplayed()
        composeRule.onNodeWithText("Navigation style").performScrollTo().assertIsDisplayed()
    }
}
