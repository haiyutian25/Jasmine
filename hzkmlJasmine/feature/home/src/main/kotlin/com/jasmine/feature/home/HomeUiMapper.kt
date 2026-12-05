package com.jasmine.feature.home

import com.jasmine.core.common.AppError
import com.jasmine.core.ui.UiText
import com.jasmine.core.ui.toGeneralUiText
import com.jasmine.domain.model.ChatMessage
import com.jasmine.domain.model.ChatRole

internal fun ChatMessage.toUi() = HomeMessageUi(
    role = when (role) {
        ChatRole.USER -> HomeMessageRole.USER
        ChatRole.ASSISTANT -> HomeMessageRole.ASSISTANT
    },
    content = content,
)

internal fun AppError.toHomeUiText(): UiText = when (this) {
    is AppError.Business -> UiText.RawString(message ?: "请求失败：$code")
    is AppError.Validation -> UiText.RawString(
        violations.joinToString("；") { violation ->
            when (violation.code) {
                "EMPTY" -> "请输入内容"
                "TOO_LONG" -> "内容过长，请分批发送"
                "INCOMPLETE" -> "请完整填写接口地址、模型与 API Key"
                else -> violation.message ?: "${violation.field}: ${violation.code}"
            }
        },
    )
    else -> toGeneralUiText() ?: UiText.RawString("操作暂时不可用")
}
