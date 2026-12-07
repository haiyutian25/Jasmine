package com.jasmine.data.remote

import com.jasmine.core.common.AppError
import com.jasmine.core.common.AppResult
import com.jasmine.core.common.NetworkKind
import com.jasmine.core.common.safeCall
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.security.MessageDigest

/**
 * 把发布附带的安装包下载到给定目录。
 *
 * 边下边写，不把整个 APK 读进内存；下完先核大小、再核 SHA-256，
 * 任一项对不上就删掉文件并报错——半截或被换过的包不能交给安装器。
 */
class ApkDownloader(
    private val client: OkHttpClient,
    private val directory: File,
    private val errorMapper: (Exception) -> AppError,
) {
    fun download(
        url: String,
        fileName: String,
        expectedSizeBytes: Long?,
        expectedSha256: String?,
        onProgress: (downloadedBytes: Long, totalBytes: Long?) -> Unit,
    ): AppResult<File> = safeCall(errorMapper) {
        directory.mkdirs()
        val target = File(directory, fileName)
        val partial = File(directory, "$fileName.part")
        if (partial.exists()) partial.delete()

        val request = Request.Builder().url(url).header("User-Agent", USER_AGENT).get().build()
        // 摘要跟着这一轮下载走，跨 over use 作用域，所以建在外面
        val digest = MessageDigest.getInstance(SHA_256)
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) throw HttpStatusException(response.code)
            val body = response.body
            val total = body.contentLength().takeIf { it > 0 } ?: expectedSizeBytes
            body.byteStream().use { input ->
                partial.outputStream().use { output ->
                    copyCounting(input = input, output = output, digest = digest) { read ->
                        onProgress(read, total)
                    }
                }
            }
        }

        val size = partial.length()
        if (expectedSizeBytes != null && size != expectedSizeBytes) {
            partial.delete()
            throw IOException("下载不完整：得到 $size 字节，期望 $expectedSizeBytes 字节")
        }
        val actualSha = digest.digest().toHex()
        if (!expectedSha256.isNullOrBlank() && !actualSha.equals(expectedSha256, ignoreCase = true)) {
            partial.delete()
            throw IOException("安装包校验失败：SHA-256 不匹配")
        }

        if (target.exists()) target.delete()
        if (!partial.renameTo(target)) {
            partial.delete()
            throw IOException("无法保存安装包到 ${target.absolutePath}")
        }
        target
    }

    /** 分块搬运，同时喂给摘要与进度回调。 */
    private fun copyCounting(
        input: InputStream,
        output: OutputStream,
        digest: MessageDigest,
        onProgress: (Long) -> Unit,
    ) {
        val buffer = ByteArray(BUFFER_BYTES)
        var read = 0L
        while (true) {
            val count = input.read(buffer)
            if (count < 0) break
            output.write(buffer, 0, count)
            digest.update(buffer, 0, count)
            read += count
            onProgress(read)
        }
        output.flush()
    }

    private fun ByteArray.toHex(): String = joinToString(separator = "") { byte -> "%02x".format(byte) }

    companion object {
        private const val BUFFER_BYTES = 64 * 1024
        private const val SHA_256 = "SHA-256"
        private const val USER_AGENT = "Jasmine/update"
    }
}

/** 下载时的网络错误映射，与列表接口保持同一套口径。 */
internal fun Throwable.toDownloadError(): AppError = when (this) {
    is HttpStatusException -> when (statusCode) {
        429 -> AppError.Network(NetworkKind.RATE_LIMITED, 429)
        in 500..599 -> AppError.Network(NetworkKind.SERVER_ERROR, statusCode)
        else -> AppError.Network(NetworkKind.CLIENT_ERROR, statusCode)
    }
    is IOException -> AppError.Network(NetworkKind.CONNECTION_FAILURE)
    else -> AppError.Unknown
}
