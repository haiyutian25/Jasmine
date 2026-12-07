package com.jasmine.feature.home

import com.jasmine.core.common.AppError
import com.jasmine.core.common.NetworkKind
import com.jasmine.core.ui.EffectKind
import com.jasmine.core.ui.PendingEffect
import com.jasmine.domain.model.AppLanguage
import com.jasmine.domain.model.AppTheme
import com.jasmine.domain.model.AppUpdateInfo
import com.jasmine.domain.model.ChatSettings
import com.jasmine.domain.model.NavigationStyle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HomeReducerTest {
    @Test
    fun sendStartedClearsPreviousErrorAndMarksSending() {
        val failed = HomeUiState(error = AppError.Unknown)
        val started = HomeReducer.reduce(failed, HomeMutation.SendStarted)
        assertTrue(started.isSending)
        assertNull(started.error)
    }

    @Test
    fun sendFailedStopsSendingAndKeepsError() {
        val started = HomeUiState(isSending = true)
        val failed = HomeReducer.reduce(started, HomeMutation.SendFailed(AppError.Network(NetworkKind.TIMEOUT)))
        assertFalse(failed.isSending)
        assertEquals(AppError.Network(NetworkKind.TIMEOUT), failed.error)

        val finished = HomeReducer.reduce(failed, HomeMutation.SendFinished)
        assertFalse(finished.isSending)
        assertEquals(AppError.Network(NetworkKind.TIMEOUT), finished.error)
    }

    @Test
    fun settingsLoadedDoesNotAutoOpenPageButClosesItWhenReady() {
        val missing = HomeReducer.reduce(HomeUiState(), HomeMutation.SettingsLoaded(null))
        assertFalse(missing.settingsConfigured)
        assertFalse(missing.isSettingsOpen)

        val opened = HomeReducer.reduce(missing, HomeMutation.SettingsOpened)
        assertTrue(opened.isSettingsOpen)

        val ready = HomeReducer.reduce(
            opened,
            HomeMutation.SettingsLoaded(ChatSettings("https://example.com", "model", "key")),
        )
        assertTrue(ready.settingsConfigured)
        assertFalse(ready.isSettingsOpen)
        // 设置页要能回填表单
        assertEquals("https://example.com", ready.settings?.baseUrl)
    }

    @Test
    fun settingsPageVisibilityFollowsUserIntent() {
        val dismissed = HomeReducer.reduce(HomeUiState(isSettingsOpen = true), HomeMutation.SettingsDismissed)
        assertFalse(dismissed.isSettingsOpen)

        val reopened = HomeReducer.reduce(dismissed, HomeMutation.SettingsOpened)
        assertTrue(reopened.isSettingsOpen)
    }

    @Test
    fun appThemeIsTakenFromTheRepository() {
        val dark = HomeReducer.reduce(HomeUiState(), HomeMutation.AppThemeLoaded(AppTheme.DARK))
        assertEquals(AppTheme.DARK, dark.appTheme)

        val system = HomeReducer.reduce(dark, HomeMutation.AppThemeLoaded(AppTheme.SYSTEM))
        assertEquals(AppTheme.SYSTEM, system.appTheme)
    }

    @Test
    fun appLanguageIsTakenFromTheRepository() {
        val english = HomeReducer.reduce(
            HomeUiState(),
            HomeMutation.AppLanguageLoaded(AppLanguage.ENGLISH),
        )
        assertEquals(AppLanguage.ENGLISH, english.appLanguage)
    }

    @Test
    fun navigationStyleIsTakenFromTheRepository() {
        val spring = HomeReducer.reduce(HomeUiState(), HomeMutation.NavigationStyleLoaded(NavigationStyle.SPRING))
        assertEquals(NavigationStyle.SPRING, spring.navigationStyle)

        val liquid = HomeReducer.reduce(spring, HomeMutation.NavigationStyleLoaded(NavigationStyle.LIQUID))
        assertEquals(NavigationStyle.LIQUID, liquid.navigationStyle)
    }

    @Test
    fun settingsSaveFailedStopsSavingAndReportsError() {
        val saving = HomeUiState(isSavingSettings = true)
        val failed = HomeReducer.reduce(saving, HomeMutation.SettingsSaveFailed(AppError.Database))
        assertFalse(failed.isSavingSettings)
        assertEquals(AppError.Database, failed.error)
    }

    @Test
    fun messagesReplaceWholeConversation() {
        val state = HomeUiState(messages = listOf(HomeMessageUi(HomeMessageRole.USER, "旧")))
        val loaded = HomeReducer.reduce(
            state,
            HomeMutation.MessagesLoaded(listOf(HomeMessageUi(HomeMessageRole.ASSISTANT, "新"))),
        )
        assertEquals(listOf(HomeMessageUi(HomeMessageRole.ASSISTANT, "新")), loaded.messages)
    }

    @Test
    fun errorClearedRemovesBannerOnly() {
        val state = HomeUiState(error = AppError.Unknown, isSending = false)
        val cleared = HomeReducer.reduce(state, HomeMutation.ErrorCleared)
        assertNull(cleared.error)
        assertFalse(cleared.isSending)
    }

    @Test
    fun recoveryReplaysBlockedActionsWithoutDroppingQueue() {
        val action = PendingEffect(
            1,
            "send",
            EffectKind.MESSAGE,
            HomeUiEffect.ShowMessage(com.jasmine.core.ui.UiText.RawString("x")),
        )
        val state = HomeUiState(blockedActions = listOf(action), effectRecoveryRequired = true)
        val recovered = HomeReducer.reduce(state, HomeMutation.BlockedActionsRecovered)
        assertEquals(listOf(action), recovered.pendingEffects)
        assertTrue(recovered.blockedActions.isEmpty())
        assertFalse(recovered.effectRecoveryRequired)
    }

    @Test
    fun updateCheckMovesThroughCheckingToAvailable() {
        val checking = HomeReducer.reduce(HomeUiState(), HomeMutation.UpdateCheckStarted)
        assertEquals(UpdateCheckUi.Checking, checking.updateCheck)

        val available = HomeReducer.reduce(
            checking,
            HomeMutation.UpdateCheckSucceeded(
                AppUpdateInfo(
                    currentVersion = "1.0.0",
                    latestVersion = "1.2.0",
                    releaseTitle = "1.2.0",
                    releaseNotes = "",
                    releaseUrl = "https://example.com/releases/1.2.0",
                ),
            ),
        )
        assertEquals(
            UpdateCheckUi.Available(
                AppUpdateInfo(
                    currentVersion = "1.0.0",
                    latestVersion = "1.2.0",
                    releaseTitle = "1.2.0",
                    releaseNotes = "",
                    releaseUrl = "https://example.com/releases/1.2.0",
                ),
            ),
            available.updateCheck,
        )
    }

    @Test
    fun updateCheckWithoutNewerVersionBecomesUpToDate() {
        val state = HomeReducer.reduce(
            HomeUiState(),
            HomeMutation.UpdateCheckSucceeded(
                AppUpdateInfo(
                    currentVersion = "1.0.0",
                    latestVersion = "1.0.0",
                    releaseTitle = "1.0.0",
                    releaseNotes = "",
                    releaseUrl = "",
                ),
            ),
        )
        assertEquals(UpdateCheckUi.UpToDate, state.updateCheck)
    }

    @Test
    fun failedUpdateCheckKeepsErrorForRetry() {
        val error = AppError.Network(NetworkKind.TIMEOUT)
        val state = HomeReducer.reduce(HomeUiState(), HomeMutation.UpdateCheckFailed(error))
        assertEquals(UpdateCheckUi.Failed(error), state.updateCheck)
    }
}
