package com.jasmine.data.repository

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import com.jasmine.core.common.AppError
import com.jasmine.core.common.AppResult
import com.jasmine.core.common.ApplicationScope
import com.jasmine.core.common.FieldViolation
import com.jasmine.core.common.safeCall
import com.jasmine.core.logger.Logger
import com.jasmine.data.local.LocalErrorMapper
import com.jasmine.domain.model.ChatSettings
import com.jasmine.domain.repository.ChatSettingsRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject
import javax.inject.Singleton

/**
 * 用户填写并保存在本地 DataStore 的模型配置。
 * 读取失败时降级为「未配置」并提供重新填写入口，不会把失败当成有效配置。
 */
@Singleton
class ChatSettingsRepositoryImpl @Inject constructor(
    private val dataStore: DataStore<Preferences>,
    @ApplicationScope scope: CoroutineScope,
    private val localErrorMapper: LocalErrorMapper,
    private val logger: Logger,
) : ChatSettingsRepository {
    private val state: StateFlow<ChatSettings?> = dataStore.data
        .catch { cause ->
            if (cause is CancellationException) throw cause
            logger.error("Chat settings unavailable (${cause.javaClass.simpleName})", cause)
            emit(emptyPreferences())
        }
        .map { preferences ->
            val baseUrl = preferences[BASE_URL].orEmpty()
            val model = preferences[MODEL].orEmpty()
            val apiKey = preferences[API_KEY].orEmpty()
            ChatSettings(baseUrl, model, apiKey).takeIf { it.isConfigured }
        }
        .stateIn(scope, SharingStarted.Eagerly, null)

    override val settings: StateFlow<ChatSettings?> = state

    override suspend fun save(settings: ChatSettings): AppResult<Unit> {
        if (!settings.isConfigured) {
            return AppResult.Failure(
                AppError.Validation(listOf(FieldViolation(field = "chatSettings", code = "INCOMPLETE"))),
            )
        }
        return safeCall(localErrorMapper::map) {
            dataStore.edit { preferences ->
                preferences[BASE_URL] = settings.baseUrl.trim()
                preferences[MODEL] = settings.model.trim()
                preferences[API_KEY] = settings.apiKey.trim()
            }
            return@safeCall Unit
        }
    }

    private companion object {
        val BASE_URL = stringPreferencesKey("chat.baseUrl")
        val MODEL = stringPreferencesKey("chat.model")
        val API_KEY = stringPreferencesKey("chat.apiKey")
    }
}
