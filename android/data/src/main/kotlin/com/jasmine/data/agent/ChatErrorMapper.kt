package com.jasmine.data.agent

import com.jasmine.core.common.AppError
import com.jasmine.core.common.NetworkKind
import dev.jasmine.agent.FfiException

/**
 * 把 Rust 侧 `FfiError`（Config / Provider / Internal）映射为统一 `AppError`。
 * 桥接层只带回文本，这里按其中的 HTTP 状态与错误类别归类，避免把底层细节泄漏到上层。
 */
internal object ChatErrorMapper {
    private val httpStatus = Regex("HTTP (\\d{3})")

    fun map(error: Exception): AppError = when (error) {
        is FfiException.Config, is FfiException.Internal -> AppError.Unknown
        is FfiException.Provider -> networkError(error.reason)
        else -> AppError.Unknown
    }

    private fun networkError(message: String): AppError {
        val status = httpStatus.find(message)?.groupValues?.get(1)?.toIntOrNull()
        return when {
            status != null && status >= 500 -> AppError.Network(NetworkKind.SERVER_ERROR, status)
            status != null && status >= 400 -> AppError.Network(NetworkKind.CLIENT_ERROR, status)
            message.contains("transport", ignoreCase = true) ->
                AppError.Network(NetworkKind.CONNECTION_FAILURE)
            message.contains("decode", ignoreCase = true) -> AppError.Unknown
            else -> AppError.Network(NetworkKind.UNKNOWN)
        }
    }
}
