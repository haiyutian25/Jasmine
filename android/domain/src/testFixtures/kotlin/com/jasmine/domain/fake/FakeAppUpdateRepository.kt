package com.jasmine.domain.fake

import com.jasmine.core.common.AppResult
import com.jasmine.domain.model.AppUpdateInfo
import com.jasmine.domain.repository.AppUpdateRepository

class FakeAppUpdateRepository(
    var currentVersion: String = "1.0.0",
    var result: AppResult<AppUpdateInfo> = AppResult.Success(
        AppUpdateInfo(
            currentVersion = "1.0.0",
            latestVersion = "1.0.0",
            releaseTitle = "",
            releaseNotes = "",
            releaseUrl = "",
        ),
    ),
) : AppUpdateRepository {
    var checks = 0
        private set

    override fun currentVersionName(): String = currentVersion

    override suspend fun checkUpdate(currentVersionName: String): AppResult<AppUpdateInfo> {
        checks++
        return result
    }

    fun updateAvailable(latest: String) {
        result = AppResult.Success(
            AppUpdateInfo(
                currentVersion = currentVersion,
                latestVersion = latest,
                releaseTitle = latest,
                releaseNotes = "",
                releaseUrl = "https://github.com/haiyutian25/Jasmine/releases/tag/$latest",
            ),
        )
    }
}
