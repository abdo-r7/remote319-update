package com.noor.launcher.core.ai.di

import com.noor.launcher.core.ai.AssistantSearchProvider
import com.noor.launcher.core.search.SearchProvider
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet

@Module
@InstallIn(SingletonComponent::class)
interface AiBindings {
    /** NOOR AI's commands in search. */
    @Binds
    @IntoSet
    fun assistantSearch(impl: AssistantSearchProvider): SearchProvider
}
