package com.lhzkml.Jasmineai

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jasmine.core.designsystem.JasmineTheme

@Composable
internal fun AppRoot(viewModel: AppViewModel) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    JasmineTheme {
        AppNavigation(state = state, onEvent = viewModel::onEvent)
    }
}
