package com.jasmine.data.di

import com.jasmine.core.network.auth.TokenRefreshHandler
import com.jasmine.data.remote.DemoTokenRefreshHandler
import com.jasmine.data.remote.ItemApi
import com.jasmine.data.remote.JsonPlaceholderItemApi
import com.jasmine.data.repository.AppLanguageRepositoryImpl
import com.jasmine.data.repository.ChatRepositoryImpl
import com.jasmine.data.repository.ChatSettingsRepositoryImpl
import com.jasmine.data.repository.UiPreferencesRepositoryImpl
import com.jasmine.domain.repository.AppLanguageRepository
import com.jasmine.domain.repository.ChatRepository
import com.jasmine.domain.repository.ChatSettingsRepository
import com.jasmine.domain.repository.UiPreferencesRepository
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class RepositoryModule {
    @Binds
    abstract fun bindItemApi(implementation: JsonPlaceholderItemApi): ItemApi

    @Binds
    abstract fun bindTokenRefreshHandler(implementation: DemoTokenRefreshHandler): TokenRefreshHandler

    @Binds
    @Singleton
    abstract fun bindChatRepository(implementation: ChatRepositoryImpl): ChatRepository

    @Binds
    @Singleton
    abstract fun bindChatSettingsRepository(
        implementation: ChatSettingsRepositoryImpl,
    ): ChatSettingsRepository

    @Binds
    @Singleton
    abstract fun bindUiPreferencesRepository(
        implementation: UiPreferencesRepositoryImpl,
    ): UiPreferencesRepository

    @Binds
    @Singleton
    abstract fun bindAppLanguageRepository(
        implementation: AppLanguageRepositoryImpl,
    ): AppLanguageRepository
}
