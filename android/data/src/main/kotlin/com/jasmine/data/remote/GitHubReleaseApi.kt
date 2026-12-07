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
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import javax.inject.Inject

/** 一条 GitHub 发布里界面用得上的部分。 */
data class RemoteRelease(
    val tagName: String,
    val title: String,
    val notes: String,
    val pageUrl: String,
    val apkUrl: String? = null,
    val apkSizeBytes: Long? = null,
    val apkSha256: String? = null,
    val publishedAt: String = "",
)

/**
 * GitHub Releases 的入口，带三层抗限流。
 *
 * 未认证调 API 每小时只有 60 次（按 IP 计），一部手机在同一个出口下很容易烧完。这里依次退让：
 * 1. 发条件请求（`If-None-Match`）：内容没变时回 304，GitHub 明确说明 304 **不计入配额**；
 * 2. 配额耗尽（`X-RateLimit-Remaining: 0`）后，到 `X-RateLimit-Reset` 之前不再碰 API；
 * 3. 期间改读不计数的 `.atom` 信息流，403 / 429 也走这条路。
 *
 * 两个地址做成参数，测试里可以指向 MockWebServer。
 */
data class GitHubReleaseEndpoints(
    val apiUrl: String = "https://api.github.com/repos/haiyutian25/Jasmine/releases/latest",
    val feedUrl: String = "https://github.com/haiyutian25/Jasmine/releases.atom",
    /** 仓库地址：配额耗尽时用它按固定资产名拼出安装包地址。 */
    val repoUrl: String = "https://github.com/haiyutian25/Jasmine",
    /** 发布产物的命名前缀，资产名是 `<前缀><tag>.apk`，与发布工作流一致。 */
    val apkAssetPrefix: String = "Jasmine-arm64-",
)

interface GitHubReleaseApi {
    /** 最新发布；仓库还没有发布过任何版本时返回 null。 */
    suspend fun latestRelease(currentVersion: String): AppResult<RemoteRelease?>
}

/** 发布附带的一个安装包。 */
data class RemoteApk(
    val url: String,
    val sizeBytes: Long?,
    val sha256: String?,
)

class GitHubReleaseApiImpl @Inject constructor(
    @PublicClient private val client: OkHttpClient,
    @IoDispatcher private val ioDispatcher: CoroutineDispatcher,
    private val endpoints: GitHubReleaseEndpoints,
    private val json: Json,
    private val errorMapper: RemoteErrorMapper,
) : GitHubReleaseApi {

    /** 上一次成功读到的发布与它的 ETag，用来发条件请求。 */
    private var cached: CachedRelease? = null

    /** 配额耗尽后的静默期（毫秒时间戳），期间只读信息流。 */
    private var apiBlockedUntilMillis: Long = 0L

    override suspend fun latestRelease(currentVersion: String): AppResult<RemoteRelease?> =
        withContext(ioDispatcher) {
            // 1. 配额还没恢复：直接走不计数的信息流
            if (nowMillis() < apiBlockedUntilMillis) {
                return@withContext fetchFromFeed(currentVersion)
            }

            when (val direct = fetchFromApi(currentVersion)) {
                is AppResult.Success -> direct
                is AppResult.Failure ->
                    // 2. 被限流了：记下恢复时间，这一次改读信息流
                    if (direct.error.isRateLimited()) {
                        blockApiUntilReset()
                        fetchFromFeed(currentVersion)
                    } else {
                        direct
                    }
            }
        }

    /** 走正式接口：带发布说明、发布页与安装包信息；有 ETag 就发条件请求。 */
    private fun fetchFromApi(currentVersion: String): AppResult<RemoteRelease?> =
        safeCall(errorMapper::map) {
            val builder = Request.Builder()
                .url(endpoints.apiUrl)
                .header("Accept", "application/vnd.github+json")
                .header("User-Agent", userAgent(currentVersion))
                .get()
            cached?.etag?.let { builder.header("If-None-Match", it) }

            client.newCall(builder.build()).execute().use { response ->
                rememberRateLimit(response)

                // 304：内容没变，GitHub 不计这次配额，直接用缓存
                if (response.code == HTTP_NOT_MODIFIED) {
                    return@safeCall cached?.release
                        ?: throw IllegalStateException("304 但没有可用的缓存")
                }
                // 仓库还没有发布：不是错误，按「已是最新」处理
                if (response.code == HTTP_NOT_FOUND) return@safeCall null
                if (!response.isSuccessful) throw HttpStatusException(response.code)

                val release = json.parseToJsonElement(response.body.string()).jsonObject
                val tag = release["tag_name"]?.jsonPrimitive?.contentOrNull.orEmpty()
                val apk = release["assets"].asApkAsset()
                val parsed = RemoteRelease(
                    tagName = tag,
                    title = release["name"]?.jsonPrimitive?.contentOrNull
                        ?.takeIf { it.isNotBlank() }
                        ?: tag,
                    notes = release["body"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                    pageUrl = release["html_url"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                    apkUrl = apk?.url,
                    apkSizeBytes = apk?.sizeBytes,
                    apkSha256 = apk?.sha256,
                    publishedAt = release["published_at"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                )
                cached = CachedRelease(release = parsed, etag = response.header("ETag"))
                parsed
            }
        }

    /**
     * 记住配额状态：剩余为 0 就按 `X-RateLimit-Reset` 静默到重置时刻。
     *
     * 头部缺失时什么都不做——不能因为读不到就以为被限流了。
     */
    private fun rememberRateLimit(response: okhttp3.Response) {
        val remaining = response.header("X-RateLimit-Remaining")?.toIntOrNull() ?: return
        if (remaining > 0) return
        val resetSeconds = response.header("X-RateLimit-Reset")?.toLongOrNull() ?: return
        apiBlockedUntilMillis = resetSeconds * 1_000
    }

    /** 403 / 429 没给重置时间时，保守地退避一段时间，避免每次点击都先撞一次墙。 */
    private fun blockApiUntilReset() {
        if (apiBlockedUntilMillis > nowMillis()) return
        apiBlockedUntilMillis = nowMillis() + BLIND_BACKOFF_MILLIS
    }

    private fun nowMillis(): Long = System.nanoTime() / 1_000_000

    /**
     * 从 assets 里挑出安装包：只认 `.apk` 结尾的那一个。
     *
     * 校验值取 GitHub 自己算的 `digest`（`sha256:...`）；没有就不校验，
     * 下载完仍会核对大小，不会把明显残缺的包交给安装器。
     */
    private fun JsonElement?.asApkAsset(): RemoteApk? {
        val assets = (this as? JsonArray) ?: return null
        var apk: RemoteApk? = null
        assets.forEach { asset ->
            val fields = asset as? JsonObject ?: return@forEach
            val name = fields["name"]?.jsonPrimitive?.contentOrNull.orEmpty()
            if (!name.endsWith(".apk")) return@forEach
            apk = RemoteApk(
                url = fields["browser_download_url"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                sizeBytes = fields["size"]?.jsonPrimitive?.longOrNull,
                sha256 = fields["digest"]?.jsonPrimitive?.contentOrNull
                    ?.takeIf { it.startsWith("sha256:", ignoreCase = true) }
                    ?.substringAfter(':'),
            )
        }
        return apk
    }

    /**
     * 走信息流：只有 tag 与发布页，说明留空。
     *
     * 安装包地址按发布工作流的固定命名拼出来（tag 形如 `v1.0.1`），
     * 读不到校验值就只核大小，仍然能在应用内下载安装。
     */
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
                    apkUrl = "${endpoints.repoUrl}/releases/download/$tag/" +
                        "${endpoints.apkAssetPrefix}$tag.apk",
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

    /** 一次成功读到的发布，连同 ETag。 */
    private data class CachedRelease(
        val release: RemoteRelease?,
        val etag: String?,
    )

    private companion object {
        const val HTTP_NOT_MODIFIED = 304
        const val HTTP_NOT_FOUND = 404
        const val USER_AGENT_PREFIX = "Jasmine/"

        /** 被限流但服务端没给重置时间时的保守静默时长。 */
        const val BLIND_BACKOFF_MILLIS = 10 * 60_000L

        val RELEASE_TAG_LINK = Regex("<link[^>]+href=\"([^\"]+/releases/tag/[^\"]+)\"")
    }
}
