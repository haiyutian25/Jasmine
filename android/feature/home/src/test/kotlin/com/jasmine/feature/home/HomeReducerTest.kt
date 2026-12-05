package com.jasmine.feature.home

import com.jasmine.core.common.AppError
import com.jasmine.core.common.NetworkKind
import com.jasmine.core.ui.EffectKind
import com.jasmine.core.ui.PendingEffect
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
    fun settingsLoadedDoesNotAutoOpenPanelButClosesItWhenReady() {
        val missing = HomeReducer.reduce(HomeUiState(), HomeMutation.SettingsLoaded(false))
        assertFalse(missing.settingsConfigured)
        assertFalse(missing.isSettingsDialogVisible)

        val opened = HomeReducer.reduce(missing, HomeMutation.SettingsOpened)
        assertTrue(opened.isSettingsDialogVisible)

        val ready = HomeReducer.reduce(opened, HomeMutation.SettingsLoaded(true))
        assertTrue(ready.settingsConfigured)
        assertFalse(ready.isSettingsDialogVisible)
    }

    @Test
    fun settingsPanelVisibilityFollowsUserIntent() {
        val dismissed = HomeReducer.reduce(HomeUiState(isSettingsDialogVisible = true), HomeMutation.SettingsDismissed)
        assertFalse(dismissed.isSettingsDialogVisible)

        val reopened = HomeReducer.reduce(dismissed, HomeMutation.SettingsOpened)
        assertTrue(reopened.isSettingsDialogVisible)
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
}
