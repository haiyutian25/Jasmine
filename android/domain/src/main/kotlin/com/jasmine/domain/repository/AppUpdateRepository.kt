package com.jasmine.domain.repository

import com.jasmine.core.common.AppResult
import com.jasmine.domain.model.AppUpdateInfo

/**
 * 去 GitHub Releases 上看有没有比装的新版本。
 *
 * 接口放在领域层，界面只要「有没有更新」，不需要知道发布是从哪个接口读的。
 */
interface AppUpdateRepository {
    /** 安装包当前的版本名，例如 `1.0.0`；读不到时返回空串。 */
    fun currentVersionName(): String

    /**
     * 问发布页有没有比 [currentVersionName] 更新的版本。
     *
     * 仓库还没有任何发布时返回 [AppUpdateInfo]，其 `latestVersion` 等于当前版本，
     * 也就是「已是最新」，而不是一次失败。
     */
    suspend fun checkUpdate(currentVersionName: String): AppResult<AppUpdateInfo>
}
