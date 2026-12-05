package com.jasmine.domain.fake

import com.jasmine.core.common.AppResult
import com.jasmine.domain.model.ChatMessage
import com.jasmine.domain.model.ChatRole
import com.jasmine.domain.repository.ChatRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

class FakeChatRepository : ChatRepository {
    private val state = MutableStateFlow<List<ChatMessage>>(emptyList())
    override val messages: StateFlow<List<ChatMessage>> = state.asStateFlow()

    val sent = mutableListOf<String>()
    var sendResult: AppResult<ChatMessage> =
        AppResult.Success(ChatMessage(ChatRole.ASSISTANT, "pong"))
    var resetResult: AppResult<Unit> = AppResult.Success(Unit)
    var sendGate: suspend () -> Unit = {}

    override suspend fun sendMessage(text: String): AppResult<ChatMessage> {
        sent += text
        sendGate()
        return when (val result = sendResult) {
            is AppResult.Success -> {
                state.update { it + ChatMessage(ChatRole.USER, text) + result.data }
                result
            }
            is AppResult.Failure -> result
        }
    }

    override suspend fun resetConversation(): AppResult<Unit> {
        if (resetResult is AppResult.Success) {
            state.value = emptyList()
        }
        return resetResult
    }

    fun emit(messages: List<ChatMessage>) {
        state.value = messages
    }
}
