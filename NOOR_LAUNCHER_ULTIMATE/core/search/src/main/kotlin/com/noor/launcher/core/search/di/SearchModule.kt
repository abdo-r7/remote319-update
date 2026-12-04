package com.noor.launcher.core.search.di

import com.noor.launcher.core.search.SearchProvider
import com.noor.launcher.core.search.calculator.CalculatorProvider
import com.noor.launcher.core.search.contacts.AndroidContactsDirectory
import com.noor.launcher.core.search.contacts.ContactsDirectory
import com.noor.launcher.core.search.contacts.ContactsProvider
import com.noor.launcher.core.search.files.DocumentTreeIndex
import com.noor.launcher.core.search.files.FileIndex
import com.noor.launcher.core.search.files.FilesProvider
import com.noor.launcher.core.search.settings.SystemSettingsProvider
import com.noor.launcher.core.search.shortcuts.ShortcutsProvider
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet

@Module
@InstallIn(SingletonComponent::class)
interface SearchModule {
    @Binds @IntoSet
    fun calculator(impl: CalculatorProvider): SearchProvider

    @Binds @IntoSet
    fun systemSettings(impl: SystemSettingsProvider): SearchProvider

    @Binds @IntoSet
    fun shortcuts(impl: ShortcutsProvider): SearchProvider

    @Binds @IntoSet
    fun contacts(impl: ContactsProvider): SearchProvider

    @Binds @IntoSet
    fun files(impl: FilesProvider): SearchProvider

    @Binds
    fun contactsDirectory(impl: AndroidContactsDirectory): ContactsDirectory

    @Binds
    fun fileIndex(impl: DocumentTreeIndex): FileIndex
}
