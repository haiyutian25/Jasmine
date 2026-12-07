package com.jasmine.data.repository

import android.content.Context
import com.jasmine.core.common.AppResult
import com.jasmine.data.remote.GitHubReleaseApi
import com.jasmine.data.remote.RemoteRelease
import com.jasmine.domain.model.AppUpdateInfo
import com.jasmine.domain.repository.AppUpdateRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * 更新检查的数据层：版本号来自安装包，发布信息来自 GitHub Releases。
 */
@Singleton
class AppUpdateRepositoryImpl @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val releaseApi: GitHubReleaseApi,
) : AppUpdateRepository {

    /** 版本名读不到（极罕见的包信息异常）时返回空串，界面显示占位符。 */
    override fun currentVersionName(): String = try {
        context.packageManager.getPackageInfo(context.packageName, 0).versionName.orEmpty()
    } catch (error: Exception) {
        if (error is kotlinx.coroutines.CancellationException) throw error
        ""
    }

    override suspend fun checkUpdate(currentVersionName: String): AppResult<AppUpdateInfo> =
        when (val result = releaseApi.latestRelease(currentVersionName)) {
            is AppResult.Success -> AppResult.Success(result.data.toUpdateInfo(currentVersionName))
            is AppResult.Failure -> AppResult.Failure(result.error)
        }

    /** 没有发布记录时把最新版本记成当前版本，界面就显示「已是最新」。 */
    private fun RemoteRelease?.toUpdateInfo(currentVersion: String): AppUpdateInfo {
        if (this == null) {
            return AppUpdateInfo(
                currentVersion = currentVersion,
                latestVersion = currentVersion,
                releaseTitle = "",
                releaseNotes = "",
                releaseUrl = "",
            )
        }
        val version = tagName.removePrefix("v").trim().ifBlank { currentVersion }
        return AppUpdateInfo(
            currentVersion = currentVersion,
            latestVersion = version,
            releaseTitle = title.ifBlank { tagName },
            releaseNotes = notes,
            releaseUrl = pageUrl,
            publishedAt = publishedAt,
        )
    }
}
