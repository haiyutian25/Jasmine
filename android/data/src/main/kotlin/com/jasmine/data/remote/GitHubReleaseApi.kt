package com.jasmine.data.remote

import com.jasmine.core.common.AppError
import com.jasmine.core.common.AppResult
import com.jasmine.core.common.IoDispatcher
import com.jasmine.core.common.NetworkKind
import com.jasmine.core.common.safeCall
import com.jasmine.core.network.auth.PublicClient
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.OkHttpClient
import okhttp3.Request
import javax.inject.Inject

/** 一条 GitHub 发布里界面用得上的部分。 */
data class RemoteRelease(
    val tagName: String,
    val title: String,
    val notes: String,
    val pageUrl: String,
    val publishedAt: String = "",
)

/**
 * GitHub Releases 的两个入口：API 与发布信息流。
 *
 * API 按 IP 限流（未登录时每小时几十次），限流后改用 `.atom` 信息流拿同一个 tag。
 * 两个地址做成参数，测试里可以指向 MockWebServer。
 */
data class GitHubReleaseEndpoints(
    val apiUrl: String = "https://api.github.com/repos/haiyutian25/Jasmine/releases/latest",
    val feedUrl: String = "https://github.com/haiyutian25/Jasmine/releases.atom",
)

interface GitHubReleaseApi {
    /** 最新发布；仓库还没有发布过任何版本时返回 null。 */
    suspend fun latestRelease(currentVersion: String): AppResult<RemoteRelease?>
}

class GitHubReleaseApiImpl @Inject constructor(
    @PublicClient private val client: OkHttpClient,
    @IoDispatcher private val ioDispatcher: CoroutineDispatcher,
    private val endpoints: GitHubReleaseEndpoints,
    private val json: Json,
    private val errorMapper: RemoteErrorMapper,
) : GitHubReleaseApi {

    override suspend fun latestRelease(currentVersion: String): AppResult<RemoteRelease?> =
        withContext(ioDispatcher) {
            when (val direct = fetchFromApi(currentVersion)) {
                is AppResult.Success -> direct
                is AppResult.Failure ->
                    // 限流了就退回不计数量的信息流，否则照常报错
                    if (direct.error.isRateLimited()) fetchFromFeed(currentVersion) else direct
            }
        }

    /** 走正式接口：带发布说明与发布页地址。 */
    private fun fetchFromApi(currentVersion: String): AppResult<RemoteRelease?> =
        safeCall(errorMapper::map) {
            val request = Request.Builder()
                .url(endpoints.apiUrl)
                .header("Accept", "application/vnd.github+json")
                .header("User-Agent", userAgent(currentVersion))
                .get()
                .build()
            client.newCall(request).execute().use { response ->
                // 仓库还没有发布：不是错误，按「已是最新」处理
                if (response.code == HTTP_NOT_FOUND) return@safeCall null
                if (!response.isSuccessful) throw HttpStatusException(response.code)

                val release = json.parseToJsonElement(response.body.string()).jsonObject
                val tag = release["tag_name"]?.jsonPrimitive?.contentOrNull.orEmpty()
                RemoteRelease(
                    tagName = tag,
                    title = release["name"]?.jsonPrimitive?.contentOrNull
                        ?.takeIf { it.isNotBlank() }
                        ?: tag,
                    notes = release["body"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                    pageUrl = release["html_url"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                    publishedAt = release["published_at"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                )
            }
        }

    /** 走信息流：只有 tag 和发布页，说明留空。 */
    private fun fetchFromFeed(currentVersion: String): AppResult<RemoteRelease?> =
        safeCall(errorMapper::map) {
            val request = Request.Builder()
                .url(endpoints.feedUrl)
                .header("User-Agent", userAgent(currentVersion))
                .get()
                .build()
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) throw HttpStatusException(response.code)

                val releaseUrl = RELEASE_TAG_LINK.find(response.body.string())
                    ?.groupValues
                    ?.getOrNull(1)
                    ?: throw IllegalStateException("GitHub 发布信息流里没有 release 链接")
                val tag = releaseUrl.substringAfter("/releases/tag/")
                RemoteRelease(
                    tagName = tag,
                    title = tag,
                    notes = "",
                    pageUrl = releaseUrl,
                )
            }
        }

    private fun userAgent(currentVersion: String): String =
        "$USER_AGENT_PREFIX${currentVersion.ifBlank { "unknown" }}"

    /** 403 与 429 都当成「被限流」：两者都可能只是这一次请求太密。 */
    private fun AppError.isRateLimited(): Boolean = when (this) {
        is AppError.Permission -> true
        is AppError.Network -> kind == NetworkKind.RATE_LIMITED
        else -> false
    }

    private companion object {
        const val HTTP_NOT_FOUND = 404
        const val USER_AGENT_PREFIX = "Jasmine/"
        val RELEASE_TAG_LINK = Regex("<link[^>]+href=\"([^\"]+/releases/tag/[^\"]+)\"")
    }
}
