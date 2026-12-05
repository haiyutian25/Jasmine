package com.jasmine.domain.usecase

import com.jasmine.core.common.AppError
import com.jasmine.core.common.AppResult
import com.jasmine.core.common.FieldViolation
import com.jasmine.domain.model.ChatMessage
import com.jasmine.domain.repository.ChatRepository
import javax.inject.Inject

/**
 * 发送一条消息：先做业务校验（非空、长度上限），再交给 Repository。
 * 校验规则属于 Domain，不放进 ViewModel。
 */
class SendMessageUseCase @Inject constructor(
    private val repository: ChatRepository,
) {
    suspend operator fun invoke(text: String): AppResult<ChatMessage> {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) {
            return AppResult.Failure(
                AppError.Validation(listOf(FieldViolation(field = "message", code = "EMPTY"))),
            )
        }
        if (trimmed.length > MAX_MESSAGE_LENGTH) {
            return AppResult.Failure(
                AppError.Validation(listOf(FieldViolation(field = "message", code = "TOO_LONG"))),
            )
        }
        return repository.sendMessage(trimmed)
    }

    companion object {
        const val MAX_MESSAGE_LENGTH = 8_000
    }
}
