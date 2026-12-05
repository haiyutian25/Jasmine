package com.jasmine.data.repository

import com.jasmine.core.common.AppError
import com.jasmine.core.common.AppResult
import com.jasmine.data.agent.ChatApi
import com.jasmine.domain.model.ChatMessage
import com.jasmine.domain.model.ChatRole
import com.jasmine.domain.model.ChatSettings
import com.jasmine.domain.repository.ChatRepository
import com.jasmine.domain.repository.ChatSettingsRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import javax.inject.Inject
import javax.inject.Singleton

/**
 * 会话实现：配置变化时清空本地消息并重建底层 Agent，避免旧配置的上下文污染新会话。
 */
@Singleton
class ChatRepositoryImpl @Inject constructor(
    private val chatApi: ChatApi,
    private val chatSettings: ChatSettingsRepository,
) : ChatRepository {
    private val messagesState = MutableStateFlow<List<ChatMessage>>(emptyList())
    override val messages: StateFlow<List<ChatMessage>> = messagesState.asStateFlow()

    private var activeSettings: ChatSettings? = null

    override suspend fun sendMessage(text: String): AppResult<ChatMessage> {
        val settings = chatSettings.settings.value?.takeIf { it.isConfigured }
            ?: return AppResult.Failure(
                AppError.Business(code = "NOT_CONFIGURED", message = "请先填写模型配置"),
            )
        resetWhenSettingsChanged(settings)

        messagesState.update { it + ChatMessage(ChatRole.USER, text) }
        return when (val reply = chatApi.send(text, settings)) {
            is AppResult.Success -> {
                messagesState.update { it + reply.data }
                reply
            }
            is AppResult.Failure -> {
                // 与底层 Agent 的失败回滚保持一致，避免同一条输入在下次发送时重复出现
                messagesState.update { it.dropLast(1) }
                reply
            }
        }
    }

    override suspend fun resetConversation(): AppResult<Unit> {
        val settings = chatSettings.settings.value?.takeIf { it.isConfigured }
        messagesState.value = emptyList()
        activeSettings = null
        if (settings == null) return AppResult.Success(Unit)
        return chatApi.reset(settings)
    }

    private fun resetWhenSettingsChanged(settings: ChatSettings) {
        if (settings == activeSettings) return
        messagesState.value = emptyList()
        activeSettings = settings
    }
}
