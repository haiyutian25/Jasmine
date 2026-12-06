package com.jasmine.feature.home

import com.jasmine.core.common.AppError
import com.jasmine.core.ui.EffectHandleFailure
import com.jasmine.core.ui.PendingEffect
import com.jasmine.core.ui.UiText
import com.jasmine.domain.model.AppLanguage
import com.jasmine.domain.model.AppTheme
import com.jasmine.domain.model.ChatSettings
import com.jasmine.domain.model.NavigationStyle

internal data class HomeUiState(
    val messages: List<HomeMessageUi> = emptyList(),
    val isSending: Boolean = false,
    /** 已保存的模型配置；null 表示还没配过。设置页用它回填表单。 */
    val settings: ChatSettings? = null,
    val isSavingSettings: Boolean = false,
    val isSettingsOpen: Boolean = false,
    val navigationStyle: NavigationStyle = NavigationStyle.SPRING,
    val appTheme: AppTheme = AppTheme.SYSTEM,
    val appLanguage: AppLanguage = AppLanguage.SYSTEM,
    val error: AppError? = null,
    val pendingEffects: List<PendingEffect<HomeUiEffect>> = emptyList(),
    val blockedActions: List<PendingEffect<HomeUiEffect>> = emptyList(),
    val effectRecoveryRequired: Boolean = false,
) {
    val settingsConfigured: Boolean
        get() = settings?.isConfigured == true
}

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
    data class SetNavigationStyle(val style: NavigationStyle) : HomeUiEvent
    data class SetAppTheme(val theme: AppTheme) : HomeUiEvent
    data class SetAppLanguage(val language: AppLanguage) : HomeUiEvent
    data object ClearConversation : HomeUiEvent
    data object DismissError : HomeUiEvent
    data object RecoverBlockedActions : HomeUiEvent
    data class EffectHandleFailed(val id: Long, val failure: EffectHandleFailure) : HomeUiEvent
    data class EffectConsumed(val id: Long) : HomeUiEvent
}

internal sealed interface HomeUiEffect {
    data class ShowMessage(val text: UiText) : HomeUiEffect
}
