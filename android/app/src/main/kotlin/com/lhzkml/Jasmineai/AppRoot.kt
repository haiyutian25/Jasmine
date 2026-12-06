package com.lhzkml.Jasmineai

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jasmine.core.designsystem.JasmineTheme
import com.jasmine.core.designsystem.ThemeRevealHost

@Composable
internal fun AppRoot(viewModel: AppViewModel) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val theme by viewModel.theme.collectAsStateWithLifecycle()
    JasmineTheme(darkTheme = theme.isDark(isSystemInDarkTheme())) {
        // 圆形扩散的容器放在主题里：截图截的是旧配色，圆里透出的是新配色
        ThemeRevealHost {
            AppNavigation(state = state, onEvent = viewModel::onEvent)
        }
    }
}
