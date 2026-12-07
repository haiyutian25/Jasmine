package com.jasmine.feature.home

import android.content.Intent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.material3.SnackbarHostState
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.FileProvider
import androidx.core.net.toUri
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jasmine.core.ui.HandlePendingEffects
import com.jasmine.core.ui.asString
import java.io.File

@Composable
internal fun HomeScreen(
    viewModel: HomeViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current

    // 待安装的 APK：拿到路径就交给系统安装器，然后清空，避免重组时重复拉起
    val pendingInstall by viewModel.pendingInstall.collectAsStateWithLifecycle()
    LaunchedEffect(pendingInstall) {
        val path = pendingInstall ?: return@LaunchedEffect
        installApk(context = context, path = path)
        viewModel.onInstallHandled()
    }

    HandlePendingEffects(
        effects = state.pendingEffects,
        onConsumed = { id -> viewModel.onEvent(HomeUiEvent.EffectConsumed(id)) },
        onHandleFailure = { id, failure -> viewModel.onEvent(HomeUiEvent.EffectHandleFailed(id, failure)) },
    ) { effect ->
        when (effect) {
            is HomeUiEffect.ShowMessage -> snackbarHostState.showSnackbar(effect.text.asString(context))
        }
    }

    HomeScreenContent(
        state = state,
        onSend = { text -> viewModel.onEvent(HomeUiEvent.SendMessage(text)) },
        onSaveSettings = { baseUrl, model, apiKey ->
            viewModel.onEvent(HomeUiEvent.SaveSettings(baseUrl, model, apiKey))
        },
        onOpenSettings = { viewModel.onEvent(HomeUiEvent.OpenSettings) },
        onDismissSettings = { viewModel.onEvent(HomeUiEvent.DismissSettings) },
        onSelectNavigationStyle = { style -> viewModel.onEvent(HomeUiEvent.SetNavigationStyle(style)) },
        onSelectAppTheme = { theme -> viewModel.onEvent(HomeUiEvent.SetAppTheme(theme)) },
        onSelectAppLanguage = { language ->
            viewModel.onEvent(HomeUiEvent.SetAppLanguage(language))
        },
        onCheckForUpdate = { viewModel.onEvent(HomeUiEvent.CheckForUpdate) },
        onDownloadUpdate = { viewModel.onEvent(HomeUiEvent.DownloadUpdate) },
        onCancelUpdateDownload = { viewModel.onEvent(HomeUiEvent.CancelUpdateDownload) },
        onInstallUpdate = { path -> viewModel.onEvent(HomeUiEvent.InstallUpdate(path)) },
        onClearConversation = { viewModel.onEvent(HomeUiEvent.ClearConversation) },
        onDismissError = { viewModel.onEvent(HomeUiEvent.DismissError) },
        onRecoverBlockedActions = { viewModel.onEvent(HomeUiEvent.RecoverBlockedActions) },
    )
}

/**
 * 把下载好的 APK 交给系统安装器。
 *
 * 用 FileProvider 暴露缓存目录里的文件，Android 7 起不能再直接传 file:// 路径。
 */
private fun installApk(context: android.content.Context, path: String) {
    val file = File(path)
    if (!file.exists()) return
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    val intent = Intent(Intent.ACTION_VIEW).apply {
        setDataAndType(uri, "application/vnd.android.package-archive")
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    context.startActivity(intent)
}
