package com.jasmine.feature.home

import com.jasmine.core.common.AppError
import com.jasmine.domain.model.AppLanguage
import com.jasmine.domain.model.AppTheme
import com.jasmine.domain.model.AppUpdateInfo
import com.jasmine.domain.model.ChatSettings
import com.jasmine.domain.model.NavigationStyle

internal sealed interface HomeMutation {
    data class MessagesLoaded(val messages: List<HomeMessageUi>) : HomeMutation
    data class SettingsLoaded(val settings: ChatSettings?) : HomeMutation
    data class NavigationStyleLoaded(val style: NavigationStyle) : HomeMutation
    data class AppThemeLoaded(val theme: AppTheme) : HomeMutation
    data class AppLanguageLoaded(val language: AppLanguage) : HomeMutation
    data object UpdateCheckStarted : HomeMutation
    data class UpdateCheckSucceeded(val info: AppUpdateInfo) : HomeMutation
    data class UpdateCheckFailed(val error: AppError) : HomeMutation
    data object UpdateDownloadStarted : HomeMutation
    data class UpdateDownloadProgress(
        val downloadedBytes: Long,
        val totalBytes: Long?,
    ) : HomeMutation
    data class UpdateDownloadSucceeded(val path: String) : HomeMutation
    data class UpdateDownloadFailed(val error: AppError) : HomeMutation
    data object UpdateDownloadCancelled : HomeMutation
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
