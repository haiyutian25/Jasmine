package com.jasmine.data

import com.jasmine.core.common.AppError
import com.jasmine.core.common.AppResult
import com.jasmine.core.common.NetworkKind
import com.jasmine.core.logger.Logger
import com.jasmine.data.remote.GitHubReleaseApiImpl
import com.jasmine.data.remote.GitHubReleaseEndpoints
import com.jasmine.data.remote.RemoteErrorMapper
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** GitHub Releases 的两个入口：正常解析、限流回退到信息流、仓库还没有发布。 */
class GitHubReleaseApiTest {
    private val server = MockWebServer()

    @Before
    fun startServer() {
        server.start()
    }

    @After
    fun stopServer() {
        server.close()
    }

    private fun kotlinx.coroutines.test.TestScope.api(): GitHubReleaseApiImpl =
        GitHubReleaseApiImpl(
            client = OkHttpClient(),
            ioDispatcher = StandardTestDispatcher(testScheduler),
            endpoints = GitHubReleaseEndpoints(
                apiUrl = server.url("/releases/latest").toString(),
                feedUrl = server.url("/releases.atom").toString(),
            ),
            json = Json { ignoreUnknownKeys = true },
            errorMapper = RemoteErrorMapper(object : Logger {
                override fun warn(message: String) = Unit
                override fun error(message: String, throwable: Throwable?) = Unit
            }),
        )

    private val releaseJson = """
        {
          "tag_name": "v1.2.0",
          "name": "1.2.0 更新",
          "body": "- 修好启动页配色",
          "html_url": "https://github.com/haiyutian25/Jasmine/releases/tag/v1.2.0",
          "published_at": "2026-12-06T10:00:00Z"
        }
    """.trimIndent()

    @Test
    fun latestReleaseIsParsedFromApi() = runTest {
        server.enqueue(MockResponse.Builder().body(releaseJson).build())

        val result = api().latestRelease("1.0.0")

        val release = (result as AppResult.Success).data
        assertEquals("v1.2.0", release?.tagName)
        assertEquals("1.2.0 更新", release?.title)
        assertEquals("- 修好启动页配色", release?.notes)
        assertTrue(release?.pageUrl?.endsWith("/releases/tag/v1.2.0") == true)
        // 请求带 User-Agent，GitHub 没有它直接 403
        assertEquals("Jasmine/1.0.0", server.takeRequest().headers["User-Agent"])
    }

    @Test
    fun rateLimitedApiFallsBackToFeed() = runTest {
        server.enqueue(MockResponse.Builder().code(403).build())
        server.enqueue(
            MockResponse.Builder()
                .body(
                    """
                    <feed>
                      <entry>
                        <link rel="alternate" href="https://github.com/haiyutian25/Jasmine/releases/tag/v1.3.0"/>
                      </entry>
                    </feed>
                    """.trimIndent(),
                )
                .build(),
        )

        val result = api().latestRelease("1.0.0")

        val release = (result as AppResult.Success).data
        assertEquals("v1.3.0", release?.tagName)
        // 信息流没有正文，说明留空
        assertEquals("", release?.notes)
    }

    @Test
    fun repositoryWithoutReleaseIsNotAnError() = runTest {
        server.enqueue(MockResponse.Builder().code(404).build())

        val result = api().latestRelease("1.0.0")

        assertTrue(result is AppResult.Success)
        assertNull((result as AppResult.Success).data)
    }

    @Test
    fun serverErrorIsReportedNotSwallowed() = runTest {
        server.enqueue(MockResponse.Builder().code(500).build())

        val result = api().latestRelease("1.0.0")

        assertEquals(
            AppResult.Failure(AppError.Network(NetworkKind.SERVER_ERROR, 500)),
            result,
        )
    }

    // ---- 抗限流的三层退让 ----

    @Test
    fun firstCallSendsNoConditionalHeaderButStoresTheEtag() = runTest {
        server.enqueue(
            MockResponse.Builder()
                .body(releaseJson)
                .addHeader("ETag", "\"abc123\"")
                .build(),
        )

        api().latestRelease("1.0.0")

        // 第一次没有缓存，不该带 If-None-Match
        assertEquals(null, server.takeRequest().headers["If-None-Match"])
    }

    @Test
    fun etagIsSentBackAndNotModifiedReusesTheCache() = runTest {
        server.enqueue(
            MockResponse.Builder()
                .body(releaseJson)
                .addHeader("ETag", "\"abc123\"")
                .build(),
        )
        server.enqueue(MockResponse.Builder().code(304).build())
        val api = api()

        api.latestRelease("1.0.0")
        val second = api.latestRelease("1.0.0")
        server.takeRequest()
        val conditional = server.takeRequest()

        // 第二次带 If-None-Match，回了 304 仍然拿得到版本，且这次不计配额
        assertEquals("\"abc123\"", conditional.headers["If-None-Match"])
        assertEquals("v1.2.0", (second as AppResult.Success).data?.tagName)
    }

    @Test
    fun exhaustedQuotaSkipsTheApiUntilReset() = runTest {
        // 第一次：配额用完，头部说重置时间在很久以后
        server.enqueue(
            MockResponse.Builder()
                .code(403)
                .addHeader("X-RateLimit-Remaining", "0")
                .addHeader("X-RateLimit-Reset", "9999999999")
                .build(),
        )
        server.enqueue(
            MockResponse.Builder()
                .body(
                    """
                    <feed><entry>
                      <link rel="alternate" href="https://github.com/haiyutian25/Jasmine/releases/tag/v1.4.0"/>
                    </entry></feed>
                    """.trimIndent(),
                )
                .build(),
        )
        // 第二次：本该直接走信息流，不再碰 API
        server.enqueue(
            MockResponse.Builder()
                .body(
                    """
                    <feed><entry>
                      <link rel="alternate" href="https://github.com/haiyutian25/Jasmine/releases/tag/v1.4.0"/>
                    </entry></feed>
                    """.trimIndent(),
                )
                .build(),
        )
        val api = api()

        api.latestRelease("1.0.0")
        val second = api.latestRelease("1.0.0")

        assertEquals("v1.4.0", (second as AppResult.Success).data?.tagName)
        // 请求顺序：API(403) → feed → feed，第二次没有再去撞 API
        assertEquals(3, server.requestCount)
        server.takeRequest()
        server.takeRequest()
        assertEquals("/releases.atom", server.takeRequest().target)
    }

    @Test
    fun feedCarriesADerivableApkUrl() = runTest {
        server.enqueue(MockResponse.Builder().code(403).build())
        server.enqueue(
            MockResponse.Builder()
                .body(
                    """
                    <feed><entry>
                      <link rel="alternate" href="https://github.com/haiyutian25/Jasmine/releases/tag/v1.5.0"/>
                    </entry></feed>
                    """.trimIndent(),
                )
                .build(),
        )

        val release = (api().latestRelease("1.0.0") as AppResult.Success).data

        // 走 feed 也拿得到安装包：按发布工作流的固定命名拼出来
        assertEquals(
            "https://github.com/haiyutian25/Jasmine/releases/download/v1.5.0/Jasmine-arm64-v1.5.0.apk",
            release?.apkUrl,
        )
    }
}
