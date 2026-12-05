package com.jasmine.domain.model

/** 一轮对话中的角色。当前阶段只有用户与助手两种。 */
enum class ChatRole { USER, ASSISTANT }

/** 会话中的一条消息。 */
data class ChatMessage(
    val role: ChatRole,
    val content: String,
)
