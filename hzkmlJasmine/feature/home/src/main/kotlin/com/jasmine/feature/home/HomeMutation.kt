package com.jasmine.feature.home

import com.jasmine.core.common.AppError

internal sealed interface HomeMutation {
    data class MessagesLoaded(val messages: List<HomeMessageUi>) : HomeMutation
    data class SettingsLoaded(val configured: Boolean) : HomeMutation
    data object SettingsOpened : HomeMutation
    data object SettingsDismissed : HomeMutation
    data object SettingsSaveStarted : HomeMutation
    data object SettingsSaveFinished : HomeMutation
    data class SettingsSaveFailed(val error: AppError) : HomeMutation
    data object SendStarted : HomeMutation
    data object SendFinished : HomeMutation
    data class SendFailed(val error: AppError) : HomeMutation
    data object ErrorCleared : HomeMutation
    data class EffectConsumed(val id: Long) : HomeMutation
    data object BlockedActionsRecovered : HomeMutation
}
