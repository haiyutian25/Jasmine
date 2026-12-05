package com.jasmine.domain.model

/**
 * 模型接入配置。由用户在 App 内填写并持久化，不随构建产物分发。
 */
data class ChatSettings(
    val baseUrl: String,
    val model: String,
    val apiKey: String,
) {
    val isConfigured: Boolean
        get() = baseUrl.isNotBlank() && model.isNotBlank() && apiKey.isNotBlank()
}
