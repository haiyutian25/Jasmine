package com.jasmine.feature.home

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.material3.SnackbarHostState
import androidx.compose.ui.platform.LocalContext
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jasmine.core.ui.HandlePendingEffects
import com.jasmine.core.ui.asString

@Composable
internal fun HomeScreen(
    viewModel: HomeViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current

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
        onClearConversation = { viewModel.onEvent(HomeUiEvent.ClearConversation) },
        onDismissError = { viewModel.onEvent(HomeUiEvent.DismissError) },
        onRecoverBlockedActions = { viewModel.onEvent(HomeUiEvent.RecoverBlockedActions) },
    )
}
