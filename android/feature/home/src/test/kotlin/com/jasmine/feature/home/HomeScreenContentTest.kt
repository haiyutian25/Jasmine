package com.jasmine.feature.home

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.jasmine.core.common.AppError
import com.jasmine.core.designsystem.JasmineTheme
import com.jasmine.domain.model.AppLanguage
import com.jasmine.domain.model.AppTheme
import com.jasmine.domain.model.ChatSettings
import com.jasmine.domain.model.NavigationStyle
import org.junit.Assert.assertEquals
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
        composeRule.onNodeWithText("导航样式").assertIsDisplayed()

        composeRule.onNodeWithText("供应商设置").performClick()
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
        composeRule.onNodeWithText("导航样式").performClick()

        // 子页面：返回回到菜单
        composeRule.onNodeWithContentDescription("返回").performClick()
        composeRule.onNodeWithText("供应商设置").assertIsDisplayed()

        // 菜单：返回到聊天
        composeRule.onNodeWithContentDescription("返回").performClick()
        assertTrue(closed)
    }

    @Test
    fun appearanceSubpageSwitchesTheme() {
        var selected: AppTheme? = null
        setContent(HomeUiState(isSettingsOpen = true), onSelectTheme = { selected = it })

        composeRule.onNodeWithText("外观").performClick()
        composeRule.onNodeWithText("深色").performClick()

        assertEquals(AppTheme.DARK, selected)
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

        composeRule.onNodeWithText("导航样式").performClick()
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
        composeRule.onNodeWithText("Model provider").assertIsDisplayed()
        composeRule.onNodeWithText("Navigation style").assertIsDisplayed()
    }
}
