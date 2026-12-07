package com.jasmine.feature.home

import androidx.annotation.MainThread
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.jasmine.core.common.AppResult
import com.jasmine.core.logger.Logger
import com.jasmine.core.ui.EffectKind
import com.jasmine.core.ui.EnqueueOutcome
import com.jasmine.core.ui.PendingEffect
import com.jasmine.core.ui.decideEffectEnqueue
import com.jasmine.domain.model.AppLanguage
import com.jasmine.domain.model.AppTheme
import com.jasmine.domain.model.ChatMessage
import com.jasmine.domain.model.ChatSettings
import com.jasmine.domain.model.NavigationStyle
import com.jasmine.domain.repository.AppLanguageRepository
import com.jasmine.domain.repository.ChatRepository
import com.jasmine.domain.repository.ChatSettingsRepository
import com.jasmine.domain.repository.UiPreferencesRepository
import com.jasmine.domain.usecase.CheckForUpdateUseCase
import com.jasmine.domain.usecase.SendMessageUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicLong
import javax.inject.Inject

@HiltViewModel
internal class HomeViewModel @Inject constructor(
    private val chatRepository: ChatRepository,
    private val chatSettingsRepository: ChatSettingsRepository,
    private val uiPreferencesRepository: UiPreferencesRepository,
    private val appLanguageRepository: AppLanguageRepository,
    private val sendMessage: SendMessageUseCase,
    private val checkForUpdateUseCase: CheckForUpdateUseCase,
    private val logger: Logger,
) : ViewModel() {
    private val _uiState = MutableStateFlow(
        HomeUiState(currentVersion = checkForUpdateUseCase.currentVersionName()),
    )
    val uiState: StateFlow<HomeUiState> = _uiState.asStateFlow()

    private val effectIds = AtomicLong()
    private var sendJob: Job? = null
    private var settingsJob: Job? = null
    private var resetJob: Job? = null
    private var updateJob: Job? = null

    init {
        // 语言由系统按应用保存，没有 Flow：启动时读一次，切换时 Activity 会重建
        dispatch(HomeMutation.AppLanguageLoaded(appLanguageRepository.current()))
        viewModelScope.launch {
            chatSettingsRepository.settings.collect { settings ->
                dispatch(HomeMutation.SettingsLoaded(settings))
            }
        }
        viewModelScope.launch {
            uiPreferencesRepository.navigationStyle.collect { style ->
                dispatch(HomeMutation.NavigationStyleLoaded(style))
            }
        }
        viewModelScope.launch {
            uiPreferencesRepository.appTheme.collect { theme ->
                dispatch(HomeMutation.AppThemeLoaded(theme))
            }
        }
        viewModelScope.launch {
            chatRepository.messages.collect { messages ->
                dispatch(HomeMutation.MessagesLoaded(messages.map(ChatMessage::toUi)))
            }
        }
    }

    @MainThread
    fun onEvent(event: HomeUiEvent) {
        when (event) {
            is HomeUiEvent.SendMessage -> send(event.text)
            is HomeUiEvent.SaveSettings -> saveSettings(event)
            HomeUiEvent.OpenSettings -> dispatch(HomeMutation.SettingsOpened)
            HomeUiEvent.DismissSettings -> dispatch(HomeMutation.SettingsDismissed)
            is HomeUiEvent.SetNavigationStyle -> saveNavigationStyle(event.style)
            is HomeUiEvent.SetAppTheme -> saveAppTheme(event.theme)
            is HomeUiEvent.SetAppLanguage -> saveAppLanguage(event.language)
            HomeUiEvent.CheckForUpdate -> checkForUpdate()
            HomeUiEvent.ClearConversation -> clearConversation()
            HomeUiEvent.DismissError -> dispatch(HomeMutation.ErrorCleared)
            HomeUiEvent.RecoverBlockedActions -> dispatch(HomeMutation.BlockedActionsRecovered)
            is HomeUiEvent.EffectHandleFailed -> logger.warn(
                "Effect handling failed: id=${event.id}, kind=${event.failure}",
            )
            is HomeUiEvent.EffectConsumed -> dispatch(HomeMutation.EffectConsumed(event.id))
        }
    }

    /**
     * 语言写进系统后 AppCompat 会重建 Activity；重建前先把选择写进状态，
     * 避免重建期间设置页短暂显示旧选项。
     */
    private fun saveAppLanguage(language: AppLanguage) {
        dispatch(HomeMutation.AppLanguageLoaded(language))
        appLanguageRepository.set(language)
    }

    /** 主题同样由仓库 Flow 回灌：写入成功后应用根结点会整体换肤。 */
    private fun saveAppTheme(theme: AppTheme) {
        viewModelScope.launch {
            when (val result = uiPreferencesRepository.saveAppTheme(theme)) {
                is AppResult.Success -> Unit
                is AppResult.Failure -> enqueueEffect(
                    key = "home.appTheme.failure",
                    effect = HomeUiEffect.ShowMessage(result.error.toHomeUiText()),
                )
            }
        }
    }

    /**
     * 样式由仓库的 Flow 回灌到 state，所以这里不本地改状态：写入成功后会自然刷新，
     * 写入失败时界面保持旧样式并提示。
     */
    private fun saveNavigationStyle(style: NavigationStyle) {
        viewModelScope.launch {
            when (val result = uiPreferencesRepository.saveNavigationStyle(style)) {
                is AppResult.Success -> Unit
                is AppResult.Failure -> enqueueEffect(
                    key = "home.navigationStyle.failure",
                    effect = HomeUiEffect.ShowMessage(result.error.toHomeUiText()),
                )
            }
        }
    }

    /** 查一次更新：结果分「已是最新」「有新版本」「失败」三档，失败留在页面上可重试。 */
    private fun checkForUpdate() {
        if (updateJob?.isActive == true) return
        dispatch(HomeMutation.UpdateCheckStarted)
        val job = viewModelScope.launch(start = CoroutineStart.LAZY) {
            when (val result = checkForUpdateUseCase()) {
                is AppResult.Success -> dispatch(HomeMutation.UpdateCheckSucceeded(result.data))
                is AppResult.Failure -> dispatch(HomeMutation.UpdateCheckFailed(result.error))
            }
        }
        updateJob = job
        job.start()
    }

    private fun saveSettings(event: HomeUiEvent.SaveSettings) {
        if (settingsJob?.isActive == true) return
        dispatch(HomeMutation.SettingsSaveStarted)
        val job = viewModelScope.launch(start = CoroutineStart.LAZY) {
            try {
                val settings = ChatSettings(
                    baseUrl = event.baseUrl,
                    model = event.model,
                    apiKey = event.apiKey,
                )
                when (val result = chatSettingsRepository.save(settings)) {
                    is AppResult.Success -> dispatch(HomeMutation.SettingsSaveFinished)
                    is AppResult.Failure -> {
                        dispatch(HomeMutation.SettingsSaveFailed(result.error))
                        enqueueEffect(
                            key = "home.settings.failure",
                            effect = HomeUiEffect.ShowMessage(result.error.toHomeUiText()),
                        )
                    }
                }
            } finally {
                dispatch(HomeMutation.SettingsSaveFinished)
            }
        }
        settingsJob = job
        job.start()
    }

    private fun send(text: String) {
        if (sendJob?.isActive == true) return
        dispatch(HomeMutation.SendStarted)
        val job = viewModelScope.launch(start = CoroutineStart.LAZY) {
            try {
                when (val result = sendMessage(text)) {
                    is AppResult.Success -> Unit
                    is AppResult.Failure -> {
                        dispatch(HomeMutation.SendFailed(result.error))
                        enqueueEffect(
                            key = "home.send.failure",
                            effect = HomeUiEffect.ShowMessage(result.error.toHomeUiText()),
                        )
                    }
                }
            } finally {
                dispatch(HomeMutation.SendFinished)
            }
        }
        sendJob = job
        job.start()
    }

    private fun clearConversation() {
        if (resetJob?.isActive == true) return
        val job = viewModelScope.launch(start = CoroutineStart.LAZY) {
            when (val result = chatRepository.resetConversation()) {
                is AppResult.Success -> dispatch(HomeMutation.ErrorCleared)
                is AppResult.Failure -> enqueueEffect(
                    key = "home.reset.failure",
                    effect = HomeUiEffect.ShowMessage(result.error.toHomeUiText()),
                )
            }
        }
        resetJob = job
        job.start()
    }

    @MainThread
    private fun enqueueEffect(key: String, effect: HomeUiEffect) {
        val pending = PendingEffect(effectIds.getAndIncrement(), key, EffectKind.MESSAGE, effect)
        var outcome: EnqueueOutcome? = null
        writeState { state ->
            val decision = decideEffectEnqueue(state.pendingEffects, state.blockedActions, pending)
            outcome = decision.outcome
            state.copy(
                pendingEffects = decision.effects,
                blockedActions = decision.blockedActions,
                effectRecoveryRequired = decision.outcome == EnqueueOutcome.ACTION_BLOCKED ||
                    decision.outcome == EnqueueOutcome.ACTION_OVERFLOW,
            )
        }
        when (outcome) {
            EnqueueOutcome.MESSAGE_REJECTED ->
                logger.warn("Pending message rejected because the effect queue is full: $key")
            EnqueueOutcome.ACTION_BLOCKED, EnqueueOutcome.ACTION_OVERFLOW ->
                logger.error("Pending action blocked because the effect queue is full: $key")
            EnqueueOutcome.ENQUEUED, EnqueueOutcome.MERGED, null -> Unit
        }
    }

    private inline fun writeState(transform: (HomeUiState) -> HomeUiState) {
        _uiState.update(transform)
    }

    private fun dispatch(mutation: HomeMutation) {
        writeState { HomeReducer.reduce(it, mutation) }
    }
}
