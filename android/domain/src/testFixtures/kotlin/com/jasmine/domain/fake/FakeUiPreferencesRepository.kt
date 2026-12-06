package com.jasmine.domain.fake

import com.jasmine.core.common.AppResult
import com.jasmine.domain.model.NavigationStyle
import com.jasmine.domain.repository.UiPreferencesRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class FakeUiPreferencesRepository(
    initial: NavigationStyle = NavigationStyle.SPRING,
) : UiPreferencesRepository {
    private val state = MutableStateFlow(initial)
    override val navigationStyle: StateFlow<NavigationStyle> = state.asStateFlow()

    val saved = mutableListOf<NavigationStyle>()
    var saveResult: AppResult<Unit> = AppResult.Success(Unit)

    override suspend fun saveNavigationStyle(style: NavigationStyle): AppResult<Unit> {
        saved += style
        return when (val result = saveResult) {
            is AppResult.Success -> {
                state.value = style
                result
            }

            is AppResult.Failure -> result
        }
    }
}
