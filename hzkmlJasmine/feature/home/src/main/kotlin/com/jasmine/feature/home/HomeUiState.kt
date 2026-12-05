package com.jasmine.feature.home

import com.jasmine.core.common.AppError
import com.jasmine.core.ui.EffectHandleFailure
import com.jasmine.core.ui.PendingEffect
import com.jasmine.core.ui.UiText

internal data class HomeUiState(
    val messages: List<HomeMessageUi> = emptyList(),
    val isSending: Boolean = false,
    val settingsConfigured: Boolean = false,
    val isSavingSettings: Boolean = false,
    val isSettingsDialogVisible: Boolean = false,
    val error: AppError? = null,
    val pendingEffects: List<PendingEffect<HomeUiEffect>> = emptyList(),
    val blockedActions: List<PendingEffect<HomeUiEffect>> = emptyList(),
    val effectRecoveryRequired: Boolean = false,
)

internal data class HomeMessageUi(
    val role: HomeMessageRole,
    val content: String,
)

internal enum class HomeMessageRole { USER, ASSISTANT }

internal sealed interface HomeUiEvent {
    data class SendMessage(val text: String) : HomeUiEvent
    data class SaveSettings(val baseUrl: String, val model: String, val apiKey: String) : HomeUiEvent
    data object OpenSettings : HomeUiEvent
    data object DismissSettings : HomeUiEvent
    data object ClearConversation : HomeUiEvent
    data object DismissError : HomeUiEvent
    data object RecoverBlockedActions : HomeUiEvent
    data class EffectHandleFailed(val id: Long, val failure: EffectHandleFailure) : HomeUiEvent
    data class EffectConsumed(val id: Long) : HomeUiEvent
}

internal sealed interface HomeUiEffect {
    data class ShowMessage(val text: UiText) : HomeUiEffect
}
