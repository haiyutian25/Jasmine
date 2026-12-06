package com.lhzkml.Jasmineai

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jasmine.core.designsystem.JasmineTheme

@Composable
internal fun AppRoot(viewModel: AppViewModel) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val theme by viewModel.theme.collectAsStateWithLifecycle()
    JasmineTheme(darkTheme = theme.isDark(isSystemInDarkTheme())) {
        AppNavigation(state = state, onEvent = viewModel::onEvent)
    }
}
