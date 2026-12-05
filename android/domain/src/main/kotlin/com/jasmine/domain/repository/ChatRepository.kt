package com.jasmine.domain.repository

import com.jasmine.core.common.AppResult
import com.jasmine.domain.model.ChatMessage
import kotlinx.coroutines.flow.StateFlow

/**
 * 会话数据入口。消息以本地状态为单一数据源，发送失败时回滚本轮用户消息。
 */
interface ChatRepository {
    /** 当前账号的对话消息，随发送与重置更新。 */
    val messages: StateFlow<List<ChatMessage>>

    /** 追加一条用户消息并等待助理回复；失败时不保留本轮用户消息。 */
    suspend fun sendMessage(text: String): AppResult<ChatMessage>

    /** 清空当前账号的对话与底层 Agent 历史。 */
    suspend fun resetConversation(): AppResult<Unit>
}
