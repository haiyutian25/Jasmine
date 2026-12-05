package com.jasmine.data.agent

import com.jasmine.core.common.AppResult
import com.jasmine.core.common.IoDispatcher
import com.jasmine.core.common.safeCall
import com.jasmine.domain.model.ChatMessage
import com.jasmine.domain.model.ChatRole
import com.jasmine.domain.model.ChatSettings
import dev.jasmine.agent.FfiAgentConfig
import dev.jasmine.agent.JasmineAgent
import dev.jasmine.agent.LogFormat
import dev.jasmine.agent.LogLevel
import dev.jasmine.agent.TelemetryOptions
import dev.jasmine.agent.initTelemetry
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * DataSource：包装 UniFFI 生成的 Kotlin 绑定，把阻塞的 Agent 调用切到 IO 线程。
 * 生成代码位于 `dev.jasmine.agent`，原生库为 `libjasmine_ffi.so`。
 *
 * Agent 按配置（baseUrl/model/apiKey）缓存：配置变化时重建，历史随旧实例丢弃。
 */
@Singleton
class ChatApi @Inject constructor(
    @IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) {
    private var cached: CachedAgent? = null

    suspend fun send(text: String, settings: ChatSettings): AppResult<ChatMessage> =
        withContext(ioDispatcher) {
            safeCall(ChatErrorMapper::map) {
                val turn = agentFor(settings).send(text)
                ChatMessage(ChatRole.ASSISTANT, turn.reply.content)
            }
        }

    suspend fun reset(settings: ChatSettings): AppResult<Unit> = withContext(ioDispatcher) {
        safeCall(ChatErrorMapper::map) { agentFor(settings).reset() }
    }

    private fun agentFor(settings: ChatSettings): JasmineAgent = synchronized(this) {
        val key = AgentKey(settings.baseUrl, settings.model, settings.apiKey)
        cached?.takeIf { it.key == key }?.agent ?: createAgent(settings).also { agent ->
            cached = CachedAgent(key, agent)
        }
    }

    private fun createAgent(settings: ChatSettings): JasmineAgent {
        initTelemetry(
            TelemetryOptions(
                serviceName = "jasmine-agent",
                level = LogLevel.INFO,
                format = LogFormat.TEXT,
                ansi = false,
            ),
        )
        return JasmineAgent(
            FfiAgentConfig(
                baseUrl = settings.baseUrl,
                apiKey = settings.apiKey,
                model = settings.model,
                systemPrompt = SYSTEM_PROMPT,
                temperature = 0.7f,
                maxTokens = 1024u,
                maxHistoryMessages = 20u,
                timeoutSecs = 60u,
            ),
        )
    }

    private data class AgentKey(val baseUrl: String, val model: String, val apiKey: String)

    private class CachedAgent(val key: AgentKey, val agent: JasmineAgent)

    private companion object {
        const val SYSTEM_PROMPT = "你是茉莉，一个简洁、友好的中文助手。回答尽量简短。"
    }
}
