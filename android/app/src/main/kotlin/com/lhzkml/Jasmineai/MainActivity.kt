package com.lhzkml.Jasmineai

import android.content.Intent
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jasmine.core.designsystem.JasmineTheme
import com.jasmine.core.designsystem.particle.ParticleLaunchReel
import dagger.hilt.android.AndroidEntryPoint

/**
 * 启动时是否先播粒子文字；想直接进聊天页把它改成 false 即可。
 */
private const val SHOW_LAUNCH_REEL = true

@AndroidEntryPoint
class MainActivity : AppCompatActivity() {
    private val appViewModel: AppViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent { JasmineLaunch(appViewModel) }
        dispatchDeepLink(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        dispatchDeepLink(intent)
    }

    private fun dispatchDeepLink(intent: Intent) {
        intent.dataString?.let { appViewModel.onEvent(AppUiEvent.DeepLinkReceived(it)) }
    }
}

/**
 * 启动页盖在应用之上：粒子聚成名字、落字后停留一瞬再交还应用，点按立即跳过。
 * 用 rememberSaveable 记住状态，旋屏不会重播。
 *
 * 粒子的明暗读的是**保存的主题偏好**（不是系统当前明暗）：强制深色时开场就是深色，
 * 和原仓库把启动页放进主题里的做法一致。
 */
@Composable
private fun JasmineLaunch(viewModel: AppViewModel) {
    var isLaunching by rememberSaveable { mutableStateOf(SHOW_LAUNCH_REEL) }
    val theme by viewModel.theme.collectAsStateWithLifecycle()
    Box(Modifier.fillMaxSize()) {
        AppRoot(viewModel)
        if (isLaunching) {
            JasmineTheme(darkTheme = theme.isDark(isSystemInDarkTheme())) {
                ParticleLaunchReel(onFinished = { isLaunching = false })
            }
        }
    }
}
