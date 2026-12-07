package com.jasmine.feature.home

import com.jasmine.core.ui.EnqueueOutcome
import com.jasmine.core.ui.recoverBlockedActions

internal object HomeReducer {
    fun reduce(state: HomeUiState, mutation: HomeMutation): HomeUiState = when (mutation) {
        is HomeMutation.MessagesLoaded -> state.copy(messages = mutation.messages)
        is HomeMutation.SettingsLoaded -> state.copy(
            settings = mutation.settings,
            // 配置成功后自动退出设置页；未配置时不自动弹出，由用户点设置进入
            isSettingsOpen = if (mutation.settings?.isConfigured == true) false else state.isSettingsOpen,
            error = if (mutation.settings?.isConfigured == true) null else state.error,
        )
        is HomeMutation.NavigationStyleLoaded -> state.copy(navigationStyle = mutation.style)
        is HomeMutation.AppThemeLoaded -> state.copy(appTheme = mutation.theme)
        is HomeMutation.AppLanguageLoaded -> state.copy(appLanguage = mutation.language)
        HomeMutation.UpdateCheckStarted -> state.copy(updateCheck = UpdateCheckUi.Checking)
        is HomeMutation.UpdateCheckSucceeded -> state.copy(
            updateCheck = if (mutation.info.hasUpdate) {
                UpdateCheckUi.Available(mutation.info)
            } else {
                UpdateCheckUi.UpToDate
            },
        )
        is HomeMutation.UpdateCheckFailed -> state.copy(
            updateCheck = UpdateCheckUi.Failed(mutation.error),
        )
        HomeMutation.UpdateDownloadStarted -> state.copy(updateInstall = UpdateInstallUi.Downloading(0, null))
        is HomeMutation.UpdateDownloadProgress -> state.copy(
            updateInstall = UpdateInstallUi.Downloading(
                mutation.downloadedBytes,
                mutation.totalBytes,
            ),
        )
        is HomeMutation.UpdateDownloadSucceeded -> state.copy(
            updateInstall = UpdateInstallUi.Ready(mutation.path),
        )
        is HomeMutation.UpdateDownloadFailed -> state.copy(
            updateInstall = UpdateInstallUi.Failed(mutation.error),
        )
        HomeMutation.UpdateDownloadCancelled -> state.copy(updateInstall = UpdateInstallUi.Idle)
        HomeMutation.SettingsOpened -> state.copy(isSettingsOpen = true)
        HomeMutation.SettingsDismissed -> state.copy(isSettingsOpen = false)
        HomeMutation.SettingsSaveStarted -> state.copy(isSavingSettings = true, error = null)
        HomeMutation.SettingsSaveFinished -> state.copy(isSavingSettings = false)
        is HomeMutation.SettingsSaveFailed -> state.copy(
            isSavingSettings = false,
            error = mutation.error,
        )
        HomeMutation.SendStarted -> state.copy(isSending = true, error = null)
        HomeMutation.SendFinished -> state.copy(isSending = false)
        is HomeMutation.SendFailed -> state.copy(isSending = false, error = mutation.error)
        HomeMutation.ErrorCleared -> state.copy(error = null)
        is HomeMutation.EffectConsumed -> state.copy(
            pendingEffects = state.pendingEffects.filterNot { it.id == mutation.id },
        )
        HomeMutation.BlockedActionsRecovered -> {
            val decision = recoverBlockedActions(state.pendingEffects, state.blockedActions)
            state.copy(
                pendingEffects = decision.effects,
                blockedActions = decision.blockedActions,
                effectRecoveryRequired = decision.outcome == EnqueueOutcome.ACTION_BLOCKED,
            )
        }
    }
}
