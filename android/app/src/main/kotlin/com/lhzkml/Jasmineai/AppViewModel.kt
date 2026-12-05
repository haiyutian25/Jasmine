package com.lhzkml.Jasmineai

import androidx.annotation.MainThread
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import com.jasmine.core.logger.Logger
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import javax.inject.Inject

@HiltViewModel
internal class AppViewModel @Inject constructor(
    private val savedStateHandle: SavedStateHandle,
    private val logger: Logger,
) : ViewModel() {
    private val _uiState = MutableStateFlow(
        AppUiState(
            pendingDeepLink = savedStateHandle.get<String?>(PENDING_DEEP_LINK)?.let(DeepLinkRegistry::normalize),
        ),
    )
    val uiState: StateFlow<AppUiState> = _uiState.asStateFlow()

    @MainThread
    fun onEvent(event: AppUiEvent) {
        when (event) {
            is AppUiEvent.DeepLinkReceived -> receiveDeepLink(event.rawUri)
            is AppUiEvent.PendingDeepLinkConsumed -> consumeDeepLink(event.normalizedUri)
        }
    }

    private fun receiveDeepLink(rawUri: String) {
        val normalized = DeepLinkRegistry.normalize(rawUri)
        if (normalized == null) {
            logger.warn("Rejected deep link outside the public registry")
            return
        }
        savedStateHandle[PENDING_DEEP_LINK] = normalized
        writeState { it.copy(pendingDeepLink = normalized) }
    }

    private fun consumeDeepLink(normalizedUri: String) {
        if (_uiState.value.pendingDeepLink != normalizedUri) return
        savedStateHandle[PENDING_DEEP_LINK] = null
        writeState { it.copy(pendingDeepLink = null) }
    }

    private inline fun writeState(transform: (AppUiState) -> AppUiState) {
        _uiState.update(transform)
    }

    private companion object { const val PENDING_DEEP_LINK = "pending_deep_link" }
}
