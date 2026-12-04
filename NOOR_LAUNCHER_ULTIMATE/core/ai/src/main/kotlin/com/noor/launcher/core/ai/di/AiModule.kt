package com.noor.launcher.core.ai.di

import com.noor.launcher.core.ai.cloud.ClaudeApi
import com.noor.launcher.core.ai.cloud.ClaudeClient
import com.noor.launcher.core.ai.key.AndroidKeystoreCipher
import com.noor.launcher.core.ai.key.KeyCipher
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object AiModule {
    @Provides
    @Singleton
    fun keyCipher(): KeyCipher = AndroidKeystoreCipher()

    @Provides
    @Singleton
    fun claudeClient(): ClaudeClient = ClaudeClient(ClaudeApi.BASE_URL)
}
