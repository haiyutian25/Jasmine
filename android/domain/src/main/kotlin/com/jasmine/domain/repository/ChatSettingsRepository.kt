package com.jasmine.domain.repository

import com.jasmine.core.common.AppResult
import com.jasmine.domain.model.ChatSettings
import kotlinx.coroutines.flow.StateFlow

/** 模型接入配置的读写入口；null 表示尚未配置。 */
interface ChatSettingsRepository {
    val settings: StateFlow<ChatSettings?>

    suspend fun save(settings: ChatSettings): AppResult<Unit>
}
