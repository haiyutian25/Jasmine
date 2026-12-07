package com.jasmine.feature.home

import com.jasmine.core.common.AppError
import com.jasmine.core.common.AppResult
import com.jasmine.core.common.NetworkKind
import com.jasmine.core.logger.Logger
import com.jasmine.core.testing.MainDispatcherRule
import com.jasmine.core.ui.EffectKind
import com.jasmine.domain.fake.FakeAppLanguageRepository
import com.jasmine.domain.fake.FakeAppUpdateRepository
import com.jasmine.domain.fake.FakeChatRepository
import com.jasmine.domain.fake.FakeChatSettingsRepository
import com.jasmine.domain.fake.FakeUiPreferencesRepository
import com.jasmine.domain.model.AppLanguage
import com.jasmine.domain.model.AppTheme
import com.jasmine.domain.model.ChatSettings
import com.jasmine.domain.model.NavigationStyle
import com.jasmine.domain.usecase.CheckForUpdateUseCase
import com.jasmine.domain.usecase.SendMessageUseCase
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class HomeViewModelTest {
    @get:Rule
    val mainRule = MainDispatcherRule()

    @Test
    fun sendAppendsBothMessagesAndStopsSending() = runTest(mainRule.dispatcher) {
        val environment = Environment()
        val viewModel = environment.viewModel()

        viewModel.onEvent(HomeUiEvent.SendMessage("你好"))
        advanceUntilIdle()

        assertEquals(listOf("你好"), environment.chat.sent)
        assertEquals(
            listOf(HomeMessageRole.USER, HomeMessageRole.ASSISTANT),
            viewModel.uiState.value.messages.map(HomeMessageUi::role),
        )
        assertFalse(viewModel.uiState.value.isSending)
        assertEquals(null, viewModel.uiState.value.error)
    }

    @Test
    fun repeatedSendIsDroppedWhileInFlight() = runTest(mainRule.dispatcher) {
        val environment = Environment()
        val gate = CompletableDeferred<Unit>()
        environment.chat.sendGate = { gate.await() }
        val viewModel = environment.viewModel()

        viewModel.onEvent(HomeUiEvent.SendMessage("第一条"))
        viewModel.onEvent(HomeUiEvent.SendMessage("第二条"))
        advanceUntilIdle()

        assertEquals(listOf("第一条"), environment.chat.sent)
        assertTrue(viewModel.uiState.value.isSending)

        gate.complete(Unit)
        advanceUntilIdle()
        assertEquals(1, environment.chat.sent.size)
        assertFalse(viewModel.uiState.value.isSending)
    }

    @Test
    fun failureKeepsNoUserMessageAndEnqueuesMessageEffect() = runTest(mainRule.dispatcher) {
        val environment = Environment()
        val error = AppError.Network(NetworkKind.TIMEOUT)
        environment.chat.sendResult = AppResult.Failure(error)
        val viewModel = environment.viewModel()

        viewModel.onEvent(HomeUiEvent.SendMessage("你好"))
        advanceUntilIdle()

        assertEquals(error, viewModel.uiState.value.error)
        assertFalse(viewModel.uiState.value.isSending)
        assertTrue(viewModel.uiState.value.messages.isEmpty())
        val pending = viewModel.uiState.value.pendingEffects.single()
        assertEquals(EffectKind.MESSAGE, pending.kind)

        viewModel.onEvent(HomeUiEvent.EffectConsumed(pending.id))
        assertTrue(viewModel.uiState.value.pendingEffects.isEmpty())
    }

    @Test
    fun dismissErrorClearsError() = runTest(mainRule.dispatcher) {
        val environment = Environment()
        environment.chat.sendResult = AppResult.Failure(AppError.Unknown)
        val viewModel = environment.viewModel()

        viewModel.onEvent(HomeUiEvent.SendMessage("你好"))
        advanceUntilIdle()
        viewModel.onEvent(HomeUiEvent.DismissError)

        assertEquals(null, viewModel.uiState.value.error)
    }

    @Test
    fun unconfiguredStateIsExposedToUi() = runTest(mainRule.dispatcher) {
        val environment = Environment(configured = false)
        val viewModel = environment.viewModel()
        advanceUntilIdle()

        assertFalse(viewModel.uiState.value.settingsConfigured)
        assertFalse(viewModel.uiState.value.isSettingsOpen)
        assertEquals(NavigationStyle.SPRING, viewModel.uiState.value.navigationStyle)
    }

    @Test
    fun savingSettingsPersistsAndEnablesChat() = runTest(mainRule.dispatcher) {
        val environment = Environment(configured = false)
        val viewModel = environment.viewModel()
        advanceUntilIdle()

        viewModel.onEvent(HomeUiEvent.SaveSettings("https://example.com", "model-x", "key-x"))
        advanceUntilIdle()

        assertEquals(
            ChatSettings("https://example.com", "model-x", "key-x"),
            environment.settings.saved.single(),
        )
        assertTrue(viewModel.uiState.value.settingsConfigured)
        assertFalse(viewModel.uiState.value.isSavingSettings)
        assertFalse(viewModel.uiState.value.isSettingsOpen)
    }

    @Test
    fun settingsSaveFailureShowsErrorAndEffect() = runTest(mainRule.dispatcher) {
        val environment = Environment(configured = false)
        environment.settings.saveResult = AppResult.Failure(AppError.Database)
        val viewModel = environment.viewModel()

        viewModel.onEvent(HomeUiEvent.SaveSettings("https://example.com", "model-x", "key-x"))
        advanceUntilIdle()

        assertEquals(AppError.Database, viewModel.uiState.value.error)
        assertFalse(viewModel.uiState.value.isSavingSettings)
        assertTrue(viewModel.uiState.value.pendingEffects.isNotEmpty())
    }

    @Test
    fun navigationStyleIsSavedAndExposed() = runTest(mainRule.dispatcher) {
        val environment = Environment()
        val viewModel = environment.viewModel()
        advanceUntilIdle()

        viewModel.onEvent(HomeUiEvent.SetNavigationStyle(NavigationStyle.LIQUID))
        advanceUntilIdle()

        assertEquals(NavigationStyle.LIQUID, environment.uiPreferences.saved.single())
        assertEquals(NavigationStyle.LIQUID, viewModel.uiState.value.navigationStyle)
    }

    @Test
    fun appThemeIsSavedAndExposed() = runTest(mainRule.dispatcher) {
        val environment = Environment()
        val viewModel = environment.viewModel()
        advanceUntilIdle()

        viewModel.onEvent(HomeUiEvent.SetAppTheme(AppTheme.DARK))
        advanceUntilIdle()

        assertEquals(AppTheme.DARK, environment.uiPreferences.savedThemes.single())
        assertEquals(AppTheme.DARK, viewModel.uiState.value.appTheme)
    }

    @Test
    fun appLanguageIsSavedAndExposed() = runTest(mainRule.dispatcher) {
        val environment = Environment()
        val viewModel = environment.viewModel()
        advanceUntilIdle()

        viewModel.onEvent(HomeUiEvent.SetAppLanguage(AppLanguage.ENGLISH))
        advanceUntilIdle()

        assertEquals(AppLanguage.ENGLISH, environment.appLanguage.saved.single())
        assertEquals(AppLanguage.ENGLISH, viewModel.uiState.value.appLanguage)
    }

    @Test
    fun currentVersionIsReadAtStartup() = runTest(mainRule.dispatcher) {
        val environment = Environment()
        environment.appUpdate.currentVersion = "2.3.4"

        val viewModel = environment.viewModel()

        assertEquals("2.3.4", viewModel.uiState.value.currentVersion)
    }

    @Test
    fun checkForUpdateReportsNewerRelease() = runTest(mainRule.dispatcher) {
        val environment = Environment()
        environment.appUpdate.updateAvailable("1.2.0")
        val viewModel = environment.viewModel()

        viewModel.onEvent(HomeUiEvent.CheckForUpdate)
        advanceUntilIdle()

        val check = viewModel.uiState.value.updateCheck
        assertTrue(check is UpdateCheckUi.Available)
        assertEquals("1.2.0", (check as UpdateCheckUi.Available).info.latestVersion)
    }

    @Test
    fun checkForUpdateWithoutNewerReleaseSaysUpToDate() = runTest(mainRule.dispatcher) {
        val environment = Environment()
        val viewModel = environment.viewModel()

        viewModel.onEvent(HomeUiEvent.CheckForUpdate)
        advanceUntilIdle()

        assertEquals(UpdateCheckUi.UpToDate, viewModel.uiState.value.updateCheck)
    }

    @Test
    fun failedUpdateCheckStaysOnPageForRetry() = runTest(mainRule.dispatcher) {
        val environment = Environment()
        val error = AppError.Network(NetworkKind.TIMEOUT)
        environment.appUpdate.result = AppResult.Failure(error)
        val viewModel = environment.viewModel()

        viewModel.onEvent(HomeUiEvent.CheckForUpdate)
        advanceUntilIdle()

        assertEquals(UpdateCheckUi.Failed(error), viewModel.uiState.value.updateCheck)
    }

    private class Environment(configured: Boolean = true) {
        val chat = FakeChatRepository()
        val settings = FakeChatSettingsRepository(
            if (configured) ChatSettings("https://example.com", "model", "key") else null,
        )
        val uiPreferences = FakeUiPreferencesRepository()
        val appLanguage = FakeAppLanguageRepository()
        val appUpdate = FakeAppUpdateRepository()
        val logger = object : Logger {
            override fun warn(message: String) = Unit
            override fun error(message: String, throwable: Throwable?) = Unit
        }

        fun viewModel() = HomeViewModel(
            chat,
            settings,
            uiPreferences,
            appLanguage,
            SendMessageUseCase(chat),
            CheckForUpdateUseCase(appUpdate),
            logger,
        )
    }
}
