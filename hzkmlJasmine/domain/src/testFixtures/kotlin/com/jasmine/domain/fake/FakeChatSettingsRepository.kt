package com.jasmine.domain.fake

import com.jasmine.core.common.AppResult
import com.jasmine.domain.model.ChatSettings
import com.jasmine.domain.repository.ChatSettingsRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class FakeChatSettingsRepository(initial: ChatSettings? = null) : ChatSettingsRepository {
    private val state = MutableStateFlow(initial)
    override val settings: StateFlow<ChatSettings?> = state.asStateFlow()

    val saved = mutableListOf<ChatSettings>()
    var saveResult: AppResult<Unit> = AppResult.Success(Unit)

    override suspend fun save(settings: ChatSettings): AppResult<Unit> {
        saved += settings
        return when (val result = saveResult) {
            is AppResult.Success -> {
                state.value = settings
                result
            }
            is AppResult.Failure -> result
        }
    }

    fun emit(value: ChatSettings?) {
        state.value = value
    }
}
