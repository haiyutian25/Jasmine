package com.jasmine.feature.home

import com.jasmine.core.common.AppError
import com.jasmine.core.ui.EffectHandleFailure
import com.jasmine.core.ui.PendingEffect
import com.jasmine.core.ui.UiText
import com.jasmine.domain.model.AppLanguage
import com.jasmine.domain.model.AppTheme
import com.jasmine.domain.model.AppUpdateInfo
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
    /** 已安装版本名，检查更新页把它显示出来。 */
    val currentVersion: String = "",
    val updateCheck: UpdateCheckUi = UpdateCheckUi.Idle,
    val updateInstall: UpdateInstallUi = UpdateInstallUi.Idle,
    val error: AppError? = null,
    val pendingEffects: List<PendingEffect<HomeUiEffect>> = emptyList(),
    val blockedActions: List<PendingEffect<HomeUiEffect>> = emptyList(),
    val effectRecoveryRequired: Boolean = false,
) {
    val settingsConfigured: Boolean
        get() = settings?.isConfigured == true
}

/** 检查更新页的状态：查到的结果 + 下载安装的进度，两者独立。 */
internal sealed interface UpdateCheckUi {
    /** 还没查过。 */
    data object Idle : UpdateCheckUi

    data object Checking : UpdateCheckUi

    /** 发布页上没有比当前版本更新的版本。 */
    data object UpToDate : UpdateCheckUi

    data class Available(val info: AppUpdateInfo) : UpdateCheckUi

    data class Failed(val error: AppError) : UpdateCheckUi
}

/** 下载与安装的阶段，只在「发现新版本」之后有意义。 */
internal sealed interface UpdateInstallUi {
    /** 还没有开始下载。 */
    data object Idle : UpdateInstallUi

    data class Downloading(val downloadedBytes: Long, val totalBytes: Long?) : UpdateInstallUi

    /** 已经下好，等待用户点安装。 */
    data class Ready(val path: String) : UpdateInstallUi

    data class Failed(val error: AppError) : UpdateInstallUi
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
    data object CheckForUpdate : HomeUiEvent
    data object DownloadUpdate : HomeUiEvent
    /** 取消正在进行的下载；半截文件由下载器一并删掉。 */
    data object CancelUpdateDownload : HomeUiEvent
    data class InstallUpdate(val path: String) : HomeUiEvent
    data object ClearConversation : HomeUiEvent
    data object DismissError : HomeUiEvent
    data object RecoverBlockedActions : HomeUiEvent
    data class EffectHandleFailed(val id: Long, val failure: EffectHandleFailure) : HomeUiEvent
    data class EffectConsumed(val id: Long) : HomeUiEvent
}

internal sealed interface HomeUiEffect {
    data class ShowMessage(val text: UiText) : HomeUiEffect
}
